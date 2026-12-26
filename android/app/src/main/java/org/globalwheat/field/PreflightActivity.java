package org.globalwheat.field;

import android.view.View;
import android.content.Intent;
import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.os.Bundle;
import java.util.Locale;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Confirm the crop and saved JPEG dimensions before creating a record. */
public final class PreflightActivity extends FieldActivity {
    private final ExecutorService codec = Executors.newSingleThreadExecutor();
    private ImageSettings settings;
    private SourceCrop crop;
    private SourceRegionPicker picker;
    private TextView regionSize, uploadSize, fastButton, highButton;
    private ImageSettings highSettings;
    private boolean zh;
    private CheckBox advance;
    private EditText note;
    private SiteInputs coordinates;
    private String draftNote="", draftLat="", draftLon="";
    private boolean coordinatesOpen;

    private String s(String en, String cn) { return zh ? cn : en; }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        Intent args = getIntent();
        zh = args.getBooleanExtra("zh", false);
        settings = new ImageSettings(state == null ? args.getIntExtra("edge",1008) : state.getInt("edge"),
                state == null ? args.getIntExtra("quality",93) : state.getInt("quality"));
        highSettings = settings.fast() ? ImageSettings.HIGH : settings;
        if (state != null) highSettings = new ImageSettings(state.getInt("highEdge", highSettings.longEdge()),
                state.getInt("highQuality", highSettings.quality()));
        if (state != null) crop = SourceCrop.unpack(state.getString("crop"));
        if (state != null) {
            draftNote=state.getString("note",""); draftLat=state.getString("fieldLat","");
            draftLon=state.getString("fieldLon",""); coordinatesOpen=state.getBoolean("coordinatesOpen");
        }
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
                String gps=captureGps(args);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) { preview.recycle(); return; }
                    render(preview, size[0], size[1], state == null || state.getBoolean("advance",true),gps);
                });
            } catch (Exception e) {
                runOnUiThread(() -> { if (!isDestroyed()) { Toast.makeText(this,s("Cannot read this photo.","无法读取此照片。"),Toast.LENGTH_LONG).show(); finish(); } });
            }
        });
    }

    /** Use the shutter-time fix or original camera EXIF. Gallery imports have no app capture fix. */
    private String captureGps(Intent args) {
        boolean camera=args.getBooleanExtra("cameraPhoto",false);
        boolean granted=checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        boolean enabled=args.getBooleanExtra("locationEnabled",false);
        CaptureMetadata metadata=CaptureMetadata.unknown();
        if (camera && granted) {
            Location fix=enabled ? args.getParcelableExtra("captureFix") : null;
            metadata=PhotoMetadataReader.read(this,args.getData(),true,args.getLongExtra("captureTime",0),fix);
        }
        return gpsLabel(camera,granted,enabled,metadata,zh);
    }

    static String gpsLabel(boolean camera,boolean granted,boolean enabled,CaptureMetadata metadata,boolean chinese) {
        String label=chinese ? "拍摄 GPS · " : "Capture GPS · ";
        if(!camera) return label+(chinese ? "缺失（相册导入）" : "Missing (gallery import)");
        if(!granted) return label+(chinese ? "缺失（无定位权限）" : "Missing (no permission)");
        if(metadata.latitude()!=null) {
            String point=String.format(Locale.ROOT,"%.6f°, %.6f°",metadata.latitude(),metadata.longitude());
            String accuracy=metadata.accuracyMeters()==null ? "" : String.format(Locale.ROOT," ± %.1f m",metadata.accuracyMeters());
            return label+point+accuracy;
        }
        if(!enabled) return label+(chinese ? "缺失（拍摄定位已关闭）" : "Missing (location off)");
        return label+(chinese ? "缺失（未取得定位）" : "Missing (no fix)");
    }

    private void render(Bitmap preview, int w, int h, boolean step, String gps) {
        LinearLayout root = column();
        root.setBackgroundColor(PAPER);
        fitSystemBars(root);
        LinearLayout header = row();
        header.setBackgroundColor(WHITE);
        pad(header, 16, 8);
        View accent = new View(this);
        round(accent, BRAND, 2);
        header.addView(accent, dp(5), dp(26));
        gap(header, 9);
        flex(header, text(s("Prepare photo","照片预检"), 22, INK, true));
        String plot = getIntent().getStringExtra("plot");
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        pad(body, 16, 12);
        scroll.addView(body);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        String position=getIntent().getStringExtra("position");
        if (position==null && plot!=null) position=FieldPlan.position(plot,"",zh);
        if (position==null || position.isEmpty()) position=s("Plot unassigned","未分配小区");
        if(getIntent().hasExtra("plotTarget")) {
            int saved=getIntent().getIntExtra("plotSaved",0), target=getIntent().getIntExtra("plotTarget",1);
            position+=" · "+saved+"/"+target+s(" photos saved"," 张已保存");
        }
        body.addView(text(position,16,GREEN,true));
        body.addView(text(gps,14,GRAY,false));
        gap(body,8);
        body.addView(text(s("Crop region","裁剪区域"), 20, INK, true));
        body.addView(text(s("Original ","原图 ") + w + " × " + h + " px", 14, GRAY, false));
        gap(body, 8);
        SourceCrop initial = crop == null ? SourceCrop.full(w,h) : crop;
        crop = initial;
        picker = new SourceRegionPicker(this,preview,w,h,rect -> {
            crop = new SourceCrop(w,h,rect.left,rect.top,rect.right,rect.bottom);
            updateDimensions();
        });
        picker.setContentDescription(s("Target crop","目标选区"));
        round(picker, DEEP, 12);
        picker.setClipToOutline(true);
        int height = getResources().getConfiguration().screenHeightDp;
        body.addView(picker, -1, dp(Math.max(208, Math.min(380, height * 40 / 100))));
        gap(body, 6);
        body.addView(text(s("Drag the corners to frame the target.","拖动边角选取目标。"), 14, GRAY, false));
        LinearLayout controls = row();
        flex(controls, button(s("Full image","全图"), GREEN, WHITE, () -> picker.select(new Rect(0,0,w,h))));
        gap(controls, 8);
        flex(controls, button(s("Crop coordinates","选区坐标"), GREEN, WHITE, this::coordinates));
        gap(body, 6);
        body.addView(controls);

        gap(body, 12);
        LinearLayout upload = column();
        round(upload, WHITE, 12);
        pad(upload, 12, 12);
        body.addView(upload);
        upload.addView(text(getIntent().getBooleanExtra("captureOnly",false)
                ? s("Saved resolution","保存分辨率") : s("Upload resolution","上传分辨率"), 17, INK, true));
        gap(upload, 8);
        LinearLayout modes = row();
        round(modes, PAPER, 12);
        pad(modes, 3, 3);
        fastButton = button(s("Fast","快速"), INK, PAPER, () -> chooseResolution(ImageSettings.FAST));
        highButton = button(s("High resolution","高分辨率"), INK, PAPER, () -> chooseResolution(highSettings));
        flex(modes, fastButton);
        gap(modes, 3);
        flex(modes, highButton);
        upload.addView(modes);
        gap(upload, 8);
        regionSize = text("", 14, GRAY, false);
        uploadSize = text("", 14, INK, true);
        upload.addView(regionSize);
        upload.addView(uploadSize);
        chooseResolution(settings);

        gap(body,12);
        String noteLabel=s("Photo note","照片备注");
        body.addView(text(noteLabel,17,INK,true));
        note=new EditText(this);
        note.setContentDescription(noteLabel);
        note.setHint(s("e.g. yellow leaves, leaf rolling","例如黄叶、卷叶"));
        note.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        note.setMaxLines(5);
        note.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2000)});
        note.setText(draftNote);
        body.addView(note);
        gap(body,8);
        coordinates = new SiteInputs(this,body,zh,draftLat,draftLon,coordinatesOpen);
        String inherited=getIntent().getStringExtra("inheritedSite");
        body.addView(text(inherited==null ? s("Field coordinates can be added here.","可在此填写地块坐标。")
                : s("Assigned field location · ","关联地块位置 · ")+inherited,14,GRAY,false));
        if (plot != null && !plot.isEmpty()) {
            advance = new CheckBox(this);
            advance.setText(s("Move to next plot when target is reached","达到目标数量后前往下一小区"));
            advance.setTextColor(INK);
            advance.setMinHeight(dp(48));
            advance.setChecked(step);
            body.addView(advance);
        }
        LinearLayout actions = row();
        actions.setBackgroundColor(WHITE);
        pad(actions, 16, 8);
        actions.addView(button(s("Skip","跳过"), GREEN, MINT, () -> { setResult(RESULT_FIRST_USER); finish(); }));
        gap(actions, 8);
        flex(actions, button(s("Save photo","保存照片"), WHITE, GREEN, () -> {
            FieldSite site;
            try { site=coordinates.read(zh); } catch (IllegalArgumentException invalid) { return; }
            Intent result=new Intent().putExtra("crop",crop.pack()).putExtra("edge",settings.longEdge())
                    .putExtra("quality",settings.quality()).putExtra("advance",advance == null || advance.isChecked())
                    .putExtra("note",note.getText().toString().trim());
            if(site!=null) result.putExtra("fieldLat",site.latitude()).putExtra("fieldLon",site.longitude());
            setResult(RESULT_OK,result);
            finish();
        }));
        root.addView(actions);
        root.setFocusableInTouchMode(true);
        setContentView(root);
        root.requestFocus();
        picker.post(() -> picker.select(initial.rect()));
    }

    private void chooseResolution(ImageSettings value) {
        settings = value;
        for (TextView choice : new TextView[]{fastButton, highButton}) {
            boolean active = (choice == fastButton) == settings.fast();
            round(choice, PAPER, 10);
            choice.setTextColor(active ? GREEN : INK);
            mark(choice, active);
        }
        updateDimensions();
    }

    private void coordinates() {
        EditText input = new EditText(this);
        input.setSingleLine(); input.setText(String.format(Locale.ROOT,"%d,%d,%d,%d",crop.left(),crop.top(),crop.right(),crop.bottom()));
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
        if (uploadSize == null || crop == null) return;
        ImageSettings.Size out = crop.output(settings);
        regionSize.setText(String.format(Locale.ROOT, s("Region %d × %d px","选区 %d × %d px"),
                crop.right()-crop.left(), crop.bottom()-crop.top()));
        String format = getIntent().getBooleanExtra("captureOnly",false)
                ? s("Save %d × %d px · JPEG quality %d","保存 %d × %d px · JPEG 质量 %d")
                : s("Upload %d × %d px · JPEG quality %d","上传 %d × %d px · JPEG 质量 %d");
        uploadSize.setText(String.format(Locale.ROOT, format,
                out.width(), out.height(), settings.quality()));
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("note",note==null?draftNote:note.getText().toString());
        out.putString("fieldLat",coordinates==null?draftLat:coordinates.latitude.getText().toString());
        out.putString("fieldLon",coordinates==null?draftLon:coordinates.longitude.getText().toString());
        out.putBoolean("coordinatesOpen",coordinates==null?coordinatesOpen:coordinates.fields.getVisibility()==View.VISIBLE);
        out.putInt("highEdge", highSettings.longEdge());
        out.putInt("highQuality", highSettings.quality());
        out.putString("crop",crop == null ? "" : crop.pack()); out.putInt("edge",settings.longEdge());
        out.putInt("quality",settings.quality()); out.putBoolean("advance",advance == null || advance.isChecked());
    }
    @Override protected void onDestroy() { codec.shutdownNow(); super.onDestroy(); }
}
