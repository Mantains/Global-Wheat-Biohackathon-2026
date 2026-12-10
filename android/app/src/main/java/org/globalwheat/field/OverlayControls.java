package org.globalwheat.field;

import android.widget.CheckBox;
import android.widget.LinearLayout;
import java.util.function.Consumer;

/** Binds the available layers of one saved prediction to its preview. */
final class OverlayControls {
    static void bind(MainActivity a, LinearLayout panel, Overlay overlay, boolean applyDensitySetting) {
        panel.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = a.row();
        panel.addView(row);
        Prediction data = overlay.data;
        boolean dense = applyDensitySetting && data.heads.size() > 5 && !a.prefs.getBoolean("denseLabels", false);
        boolean hasBoxes = !data.heads.isEmpty();
        boolean hasMasks = overlay.masks != null;
        boolean hasScores = data.heads.stream().anyMatch(head -> head.score() != null);

        add(a, row, overlay, a.s("Mask","掩膜"), hasMasks, true, on -> overlay.mask = on);
        add(a, row, overlay, a.s("Boxes","边框"), hasBoxes, !dense, on -> overlay.box = on);
        add(a, row, overlay, a.s("Score","分数"), hasScores, !dense, on -> overlay.score = on);

        String note;
        if (!hasBoxes) {
            note = a.s("No detections in this result. No layers to display.", "此结果没有检测到目标，无可显示的图层。");
        } else if (!hasMasks && !hasScores) {
            note = a.s("This result contains boxes only.", "此结果仅包含边框。");
        } else if (!hasMasks) {
            note = a.s("This result has no masks.", "此结果未提供掩膜。");
        } else if (!hasScores) {
            note = a.s("This result has no scores.", "此结果未提供分数。");
        } else {
            note = "";
        }
        if (!note.isEmpty()) panel.addView(a.text(note, 14, MainActivity.GRAY, false));
    }

    private static void add(MainActivity a, LinearLayout row, Overlay overlay, String label,
                            boolean available, boolean visible, Consumer<Boolean> setVisible) {
        CheckBox check = new CheckBox(a);
        check.setText(label);
        check.setMinHeight(a.dp(48));
        check.setEnabled(available);
        if (!available) check.setTextColor(MainActivity.GRAY);
        boolean checked = available && visible;
        setVisible.accept(checked);
        check.setChecked(checked);
        check.setOnCheckedChangeListener((button, on) -> {
            setVisible.accept(on);
            overlay.invalidate();
        });
        a.flex(row, check);
    }
}
