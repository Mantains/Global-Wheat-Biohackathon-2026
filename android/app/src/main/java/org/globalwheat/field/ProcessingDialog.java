package org.globalwheat.field;

import android.app.AlertDialog;
import android.view.View;
import android.widget.*;
import java.util.List;
import java.util.function.Consumer;
import static org.globalwheat.field.MainActivity.*;
import static org.globalwheat.field.Store.Photo;

/** Presentation and user choices only. Never decode bitmaps on the main thread. */
final class ProcessingDialog {
    private final MainActivity a;
    ProcessingDialog(MainActivity activity) { a = activity; }
    private String s(String en, String zh) { return a.s(en, zh); }

    String label(ImageSettings settings) {
        if (settings == null) return s("Saved JPEG", "现有 JPEG");
        String name = settings.fast() ? s("Fast", "快速") : s("High resolution", "高分辨率");
        return name + " · " + settings.longEdge() + " px · Q" + settings.quality();
    }

    void capture(ImagePreferences preset) {
        String scope = switch (preset) {
            case LOCAL -> s("New photos saved on this device", "仅保存在本机的新照片");
            case PROFILE -> s("New workflow photos", "新采集的复合分析照片");
            case SINGLE -> s("New single-model photos", "新采集的单模型照片");
        };
        show(preset.read(a.prefs), scope, false, s("Save", "保存"), value -> {
            preset.save(a.prefs, value);
            a.draw(true);
        });
    }

    void edit(List<Photo> photos) {
        String scope = photos.size() + s(" selected. Rebuild analysis copies from originals. Models and upload settings stay unchanged.",
                " 条所选记录。将从原图重新生成分析副本，保留模型和上传设置。");
        ImageSettings first = photos.get(0).processing();
        if (photos.stream().anyMatch(p -> !java.util.Objects.equals(p.processing(), first))) {
            scope += s(" Current settings differ.", " 当前设置不同。");
        }
        show(first, scope, false, s("Apply", "应用"), value -> {
            a.toast(s("Preparing images…", "正在处理图像…"));
            io.execute(() -> {
                String result;
                try {
                    result = a.db.reprocess(photos, value)
                            ? s("Image settings saved.", "已保存图像设置。")
                            : s("Records changed. Nothing saved.", "记录已变化，未保存。");
                } catch (Exception e) {
                    result = s("No changes. Check storage and original access, or import the original again.",
                            "未修改。请检查存储空间和原图权限，或重新导入原图。");
                }
                String message = result;
                a.runOnUiThread(() -> {
                    if (a.isDestroyed()) return;
                    for (Photo p : photos) cache.remove(p.file());
                    a.library.selected.clear();
                    a.draw(true);
                    a.toast(message);
                });
            });
        });
    }

    void profile(List<Photo> photos, Parameters recipe, Consumer<ImageSettings> apply) {
        boolean linked = photos.stream().allMatch(p -> p.original().available());
        String scope = photos.size() + s(" photos · "," 张照片 · ") + ProfileSettings.label(a,recipe) + s(" per photo. Creates separate records."," / 照片。将创建独立记录。");
        if (!a.automatic()) scope += s(" Start uploads in Queue.", " 请在队列中手动上传。");
        if (!linked) {
            new AlertDialog.Builder(a).setTitle(s("Use saved JPEGs?", "使用现有 JPEG？"))
                    .setMessage(scope + s(" Some originals are not linked. All selected photos will use the saved copies.",
                            " 部分记录未关联原图，本次全部使用现有副本。"))
                    .setNegativeButton(s("Cancel","取消"), null)
                    .setPositiveButton(s("Queue","加入队列"), (d,w) -> apply.accept(null)).show();
            return;
        }
        show(ImagePreferences.PROFILE.read(a.prefs), scope, true, s("Queue","加入队列"), apply);
    }

    private Spinner choices(LinearLayout panel, String title, int[] values, int initial) {
        panel.addView(a.text(title, 14, INK, true));
        Spinner spinner = new Spinner(a);
        spinner.setContentDescription(title);
        ArrayAdapter<Integer> adapter = new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item);
        for (int value : values) adapter.add(value);
        spinner.setAdapter(adapter);
        spinner.setSelection(adapter.getPosition(initial));
        panel.addView(spinner, -1, a.dp(48));
        return spinner;
    }

    private RadioButton option(RadioGroup group, String text) {
        RadioButton button = new RadioButton(a);
        button.setId(View.generateViewId());
        button.setText(text);
        button.setTextColor(INK);
        button.setMinHeight(a.dp(48));
        group.addView(button);
        return button;
    }

    void show(ImageSettings initial, String scope, boolean allowReuse, String action,
              Consumer<ImageSettings> apply) {
        LinearLayout panel = a.column();
        a.pad(panel, 22, 10);
        panel.addView(a.text(scope, 14, GRAY, false));
        RadioGroup group = new RadioGroup(a);
        panel.addView(group);
        RadioButton reuse = allowReuse ? option(group, s("Keep saved JPEG", "沿用现有 JPEG")) : null;
        RadioButton fast = option(group, label(ImageSettings.FAST));
        RadioButton high = option(group, s("High resolution", "高分辨率"));
        LinearLayout advanced = a.column();
        panel.addView(advanced);
        ImageSettings preset = initial == null || initial.fast() ? ImageSettings.HIGH : initial;
        Spinner edge = choices(advanced, s("Maximum long edge (px)", "最长边上限（像素）"),
                ImageSettings.EDGES, preset.longEdge());
        Spinner quality = choices(advanced, s("JPEG quality", "JPEG 质量"),
                ImageSettings.QUALITIES, preset.quality());
        advanced.addView(a.text(s("Up to 3.8 MP. Larger files use more storage.",
                "最多约 380 万像素。文件越大，占用空间越多。"), 14, GRAY, false));
        panel.addView(a.text(s("Aspect ratio is preserved. Smaller photos are never enlarged.",
                "保持原图比例，不放大小图。"), 14, GRAY, false));
        group.setOnCheckedChangeListener((g,id) -> advanced.setVisibility(high.isChecked() ? View.VISIBLE : View.GONE));
        if (initial == null && reuse != null) reuse.setChecked(true);
        else if (initial != null && !initial.fast()) high.setChecked(true);
        else fast.setChecked(true);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(panel);
        new AlertDialog.Builder(a).setTitle(s("Image processing", "图像处理")).setView(scroll)
                .setNegativeButton(s("Cancel","取消"), null)
                .setPositiveButton(action, (d,w) -> {
                    if (reuse != null && reuse.isChecked()) apply.accept(null);
                    else if (fast.isChecked()) apply.accept(ImageSettings.FAST);
                    else apply.accept(new ImageSettings((int) edge.getSelectedItem(), (int) quality.getSelectedItem()));
                }).show();
    }
}
