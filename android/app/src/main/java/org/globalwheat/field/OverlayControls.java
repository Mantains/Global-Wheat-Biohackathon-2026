package org.globalwheat.field;

import android.widget.CheckBox;
import android.widget.LinearLayout;
import java.util.function.Consumer;

/** Binds the available layers of one saved prediction to its preview. */
final class OverlayControls {
    static void bind(MainActivity a, LinearLayout row, Overlay overlay, boolean applyDensitySetting) {
        Prediction data = overlay.data;
        boolean dense = applyDensitySetting && data.heads.size() > 5 && !a.prefs.getBoolean("denseLabels", false);
        boolean hasBoxes = !data.heads.isEmpty();
        boolean hasScores = data.heads.stream().anyMatch(head -> head.score() != null);

        add(a, row, overlay, a.s("Mask","掩膜"), overlay.masks != null, true, on -> overlay.mask = on);
        add(a, row, overlay, a.s("Boxes","边框"), hasBoxes, !dense, on -> overlay.box = on);
        add(a, row, overlay, a.s("Score","分数"), hasScores, !dense, on -> overlay.score = on);
    }

    private static void add(MainActivity a, LinearLayout row, Overlay overlay, String label,
                            boolean available, boolean visible, Consumer<Boolean> setVisible) {
        CheckBox check = new CheckBox(a);
        check.setText(label);
        check.setMinHeight(a.dp(48));
        check.setEnabled(available);
        if (!available) check.setAlpha(0.5f);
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
