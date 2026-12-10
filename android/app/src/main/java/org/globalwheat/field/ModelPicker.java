package org.globalwheat.field;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.*;
import java.util.function.Consumer;
import static org.globalwheat.field.MainActivity.*;

final class ModelPicker {
    private static final String VISIBLE = "captureModels";
    private final MainActivity a;
    ModelPicker(MainActivity activity) { a = activity; }

    static Set<String> visible(SharedPreferences prefs) {
        Set<String> saved = prefs.getStringSet(VISIBLE, null);
        Set<String> ids = new LinkedHashSet<>();
        for (ModelCatalog.Spec spec : ModelCatalog.all()) {
            if (saved == null ? spec.visibleByDefault() : saved.contains(spec.id())) ids.add(spec.id());
        }
        if (ids.isEmpty()) ids.add(GwhsProfile.STRUCTURE);
        return ids;
    }

    static String selected(SharedPreferences prefs, Set<String> ids) {
        String current = prefs.getString("model", GwhsProfile.STRUCTURE);
        if (ids.contains(current)) return current;
        return ids.contains(GwhsProfile.STRUCTURE) ? GwhsProfile.STRUCTURE : ids.iterator().next();
    }

    static void save(SharedPreferences prefs, SharedPreferences.Editor edit, Set<String> ids) {
        if (ids.isEmpty()) throw new IllegalArgumentException("Select at least one model");
        edit.putStringSet(VISIBLE, new LinkedHashSet<>(ids)).putString("model", selected(prefs, ids));
    }

    /** All checkboxes edit the Settings draft. Only the dialog's Save writes preferences. */
    TextView settings(LinearLayout panel, Set<String> draft) {
        LinearLayout options = a.column();
        options.setVisibility(View.GONE);
        TextView header = a.button("", GREEN, MINT, () -> {});
        panel.addView(header);
        panel.addView(options);
        Runnable refresh = () -> {
            boolean open = options.getVisibility() == View.VISIBLE;
            String label = String.format(Locale.ROOT, a.s("Models on Capture  ·  %d / %d",
                    "采集页模型  ·  %d / %d"), draft.size(), ModelCatalog.all().size());
            header.setText(String.format(Locale.ROOT,"%s  %s",label,open ? "▴" : "▾"));
            header.setContentDescription(label + a.s(open ? ", collapse" : ", expand", open ? "，收起" : "，展开"));
            if (!draft.isEmpty()) header.setError(null);
        };
        header.setOnClickListener(v -> {
            options.setVisibility(options.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            refresh.run();
        });
        Map<ModelCatalog.Spec,CheckBox> choices = new LinkedHashMap<>();
        for (ModelCatalog.Spec spec : ModelCatalog.all()) {
            CheckBox check = new CheckBox(a);
            check.setText(spec.external() ? String.format(Locale.ROOT,"%s · Vertex AI",spec.title()) : spec.title());
            check.setMinHeight(a.dp(48));
            check.setChecked(draft.contains(spec.id()));
            check.setOnCheckedChangeListener((button, on) -> {
                if (on) draft.add(spec.id());
                else draft.remove(spec.id());
                refresh.run();
            });
            choices.put(spec, check);
            options.addView(check);
        }
        options.addView(a.button(a.s("Restore default models", "恢复默认模型"), GREEN, WHITE,
                () -> choices.forEach((spec, check) -> check.setChecked(spec.visibleByDefault()))));
        refresh.run();
        return header;
    }

    void choose(String title, boolean profile, Consumer<String> callback) {
        List<String> ids = new ArrayList<>(visible(a.prefs));
        List<String> labels = new ArrayList<>();
        for (String id : ids) {
            ModelCatalog.Spec spec = ModelCatalog.get(id);
            labels.add(spec.title() + "\n" + spec.description(a.chinese));
        }
        if (profile) labels.add(a.s("Full profile · single ear","综合分析 · 单穗"));
        new AlertDialog.Builder(a).setTitle(title).setItems(labels.toArray(new String[0]),
                (dialog,index) -> callback.accept(index == ids.size() ? null : ids.get(index)))
                .setNegativeButton(a.s("Cancel","取消"), null).show();
    }
}
