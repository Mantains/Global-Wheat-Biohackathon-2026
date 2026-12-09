package org.globalwheat.field;

import android.app.AlertDialog;
import android.content.SharedPreferences;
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

    TextView settings(Set<String> draft) {
        TextView button = a.button("", GREEN, MINT, () -> {});
        refresh(button, draft);
        button.setOnClickListener(v -> {
            List<ModelCatalog.Spec> entries = new ArrayList<>(ModelCatalog.all());
            boolean[] checked = new boolean[entries.size()];
            String[] labels = new String[entries.size()];
            for (int i = 0; i < entries.size(); i++) {
                ModelCatalog.Spec spec = entries.get(i);
                checked[i] = draft.contains(spec.id());
                labels[i] = spec.title() + (spec.external() ? " · Vertex AI" : "");
            }
            AlertDialog dialog = new AlertDialog.Builder(a)
                    .setTitle(a.s("Models on Capture", "采集页模型"))
                    .setMultiChoiceItems(labels, checked, (d,i,on) -> checked[i] = on)
                    .setNegativeButton(a.s("Cancel","取消"), null)
                    .setNeutralButton(a.s("Defaults","恢复默认"), null)
                    .setPositiveButton(a.s("Apply","应用"), null).show();
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
                for (int i = 0; i < entries.size(); i++) {
                    checked[i] = entries.get(i).visibleByDefault();
                    dialog.getListView().setItemChecked(i, checked[i]);
                }
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                Set<String> chosen = new LinkedHashSet<>();
                for (int i = 0; i < checked.length; i++) if (checked[i]) chosen.add(entries.get(i).id());
                if (chosen.isEmpty()) {
                    a.toast(a.s("Keep at least one model.", "请至少保留一个模型。"));
                    return;
                }
                draft.clear();
                draft.addAll(chosen);
                refresh(button, draft);
                dialog.dismiss();
            });
        });
        return button;
    }

    private void refresh(TextView button, Set<String> ids) {
        button.setText(String.format(Locale.ROOT, a.s("Models on Capture  ·  %d / %d  ›",
                "采集页模型  ·  %d / %d  ›"), ids.size(), ModelCatalog.all().size()));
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
