package org.globalwheat.field;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A photo stays outside the queue until the operator confirms the region and upload dimensions. */
public final class PreflightActivity extends Activity {
    private final ExecutorService codec = Executors.newSingleThreadExecutor();
    private ImageSettings settings;
    private SourceCrop crop;
    private SourceRegionPicker picker;
    private TextView dimensions;
    private boolean zh;
    private CheckBox advance;

    private String s(String en, String cn) { return zh ? cn : en; }
    private int dp(int value) { return Math.round(getResources().getDisplayMetrics().density * value); }
    private TextView label(String value, int sp) {
        TextView text = new TextView(this);
        text.setText(value); text.setTextColor(MainActivity.INK); text.setTextSize(sp);
        return text;
    }
    private Button button(String text, Runnable click) {
        Button b = new Button(this); b.setAllCaps(false); b.setText(text); b.setOnClickListener(v -> click.run()); return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent args = getIntent();
        zh = args.getBooleanExtra("zh", false);
        settings = new ImageSettings(state == null ? args.getIntExtra("edge",1008) : state.getInt("edge"),
                state == null ? args.getIntExtra("quality",93) : state.getInt("quality"));
        if (state != null) crop = SourceCrop.unpack(state.getString("crop"));
        setContentView(new ProgressBar(this));
        codec.execute(() -> {
            int[] size = new int[2];
            try {
                Bitmap preview = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), args.getData()),
                        (d,info,source) -> {
                            size[0] = info.getSize().getWidth(); size[1] = info.getSize().getHeight();
                            double scale = Math.min(1, 1200d / Math.max(size[0],size[1]));
                            d.setTargetSize(Math.max(1,(int)Math.round(size[0]*scale)), Math.max(1,(int)Math.round(size[1]*scale)));
                            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        });
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) { preview.recycle(); return; }
                    render(preview, size[0], size[1], state == null || state.getBoolean("advance",true));
                });
            } catch (Exception e) {
                runOnUiThread(() -> { if (!isDestroyed()) { Toast.makeText(this,s("Cannot read this photo.","无法读取此照片。"),Toast.LENGTH_LONG).show(); finish(); } });
            }
        });
    }

    private void render(Bitmap preview, int w, int h, boolean step) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL); body.setBackgroundColor(Color.WHITE);
        body.setPadding(dp(12), dp(12), dp(12), dp(12));
        // Insets are applied for target SDK 35 and gesture navigation.
        body.setOnApplyWindowInsetsListener((v,insets) -> {
            v.setPadding(dp(12)+insets.getSystemWindowInsetLeft(), dp(12)+insets.getSystemWindowInsetTop(),
                    dp(12)+insets.getSystemWindowInsetRight(), dp(12)+insets.getSystemWindowInsetBottom());
            return insets;
        });
        String plot = getIntent().getStringExtra("plot");
        body.addView(label(s("Prepare photo","照片预检") + (plot == null || plot.isEmpty() ? "" : " · "+s("Plot ","小区 ")+plot), 22));
        body.addView(label(s("Original ","原图 ")+w+" × "+h+" px",16));
        body.addView(label(s("Drag the handles to frame the target.","拖动边框选取目标区域。"),14));
        SourceCrop initial = crop == null ? SourceCrop.full(w,h) : crop;
        crop = initial;
        picker = new SourceRegionPicker(this,preview,w,h,rect -> {
            crop = new SourceCrop(w,h,rect.left,rect.top,rect.right,rect.bottom);
            updateDimensions();
        });
        picker.setContentDescription(s("Target crop","目标选区"));
        boolean shortScreen=getResources().getConfiguration().screenHeightDp < 520 ||
                getResources().getConfiguration().fontScale > 1.4f;
        body.addView(picker,shortScreen ? new LinearLayout.LayoutParams(-1,dp(230)) :
                new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout controls = new LinearLayout(this);
        controls.addView(button(s("Full image","全图"),() -> picker.select(new Rect(0,0,w,h))));
        controls.addView(button(s("Crop coordinates","选区坐标"),this::coordinates));
        body.addView(controls);
        dimensions = label("",15);
        body.addView(dimensions); updateDimensions();
        String[] names = {s("Fast","快速"),s("High resolution","高分辨率")};
        ImageSettings high = settings.fast() ? ImageSettings.HIGH : settings;
        Spinner mode = new Spinner(this);
        mode.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
        mode.setSelection(settings.fast() ? 0 : 1);
        mode.setContentDescription(s("Upload resolution","上传分辨率"));
        mode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> v) {}
            public void onItemSelected(AdapterView<?> v,android.view.View item,int pos,long id) {
                settings = pos == 0 ? ImageSettings.FAST : high; updateDimensions();
            }
        });
        body.addView(mode,-1,dp(48));
        if (plot != null && !plot.isEmpty()) {
            advance = new CheckBox(this); advance.setText(s("Move to next plot after saving","保存后前往下一小区")); advance.setChecked(step); body.addView(advance);
        }
        LinearLayout actions = new LinearLayout(this); actions.setGravity(Gravity.END);
        actions.addView(button(s("Skip","跳过"),() -> { setResult(RESULT_FIRST_USER); finish(); }));
        actions.addView(button(s("Save photo","保存照片"),() -> {
            setResult(RESULT_OK,new Intent().putExtra("crop",crop.pack()).putExtra("edge",settings.longEdge())
                    .putExtra("quality",settings.quality()).putExtra("advance",advance == null || advance.isChecked()));
            finish();
        }));
        body.addView(actions);
        if(shortScreen) {
            ScrollView scroll=new ScrollView(this); scroll.addView(body); setContentView(scroll);
        } else setContentView(body);
        picker.post(() -> picker.select(initial.rect()));
    }

    private void coordinates() {
        EditText input = new EditText(this);
        input.setSingleLine(); input.setText(crop.left()+","+crop.top()+","+crop.right()+","+crop.bottom());
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setTitle(s("Left, top, right, bottom (px)","左、上、右、下（像素）")).setView(input)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,null).create();
        dialog.show();
        dialog.getButton(-1).setOnClickListener(v -> {
            try {
                String[] parts = input.getText().toString().trim().split("[,，\\s]+");
                if (parts.length != 4) throw new IllegalArgumentException();
                SourceCrop next = new SourceCrop(crop.width(),crop.height(),Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));
                picker.select(next.rect()); dialog.dismiss();
            } catch (IllegalArgumentException ex) { input.setError(s("Enter a rectangle inside the original.","请输入原图范围内的矩形。")); }
        });
    }
    private void updateDimensions() {
        if (dimensions == null || crop == null) return;
        ImageSettings.Size out = crop.output(settings);
        dimensions.setText(s("Region ","选区 ")+(crop.right()-crop.left())+" × "+(crop.bottom()-crop.top())
                +" px   →   "+s("Upload ","上传 ")+out.width()+" × "+out.height()+" px · Q"+settings.quality());
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("crop",crop == null ? "" : crop.pack()); out.putInt("edge",settings.longEdge());
        out.putInt("quality",settings.quality()); out.putBoolean("advance",advance == null || advance.isChecked());
    }
    @Override protected void onDestroy() { codec.shutdownNow(); super.onDestroy(); }
}
