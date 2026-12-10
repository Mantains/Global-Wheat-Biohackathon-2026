package org.globalwheat.field;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.function.Consumer;

/** Choose a recipe for a new run. Every queued photo stores its own copy. */
final class ProfileSettings {
    static Parameters preferred(SharedPreferences prefs) {
        if (prefs.getBoolean("sproutProfile", false)) return Parameters.legacyProfile();
        return Parameters.read(GwhsProfile.STRUCTURE, prefs.getString("gwhsProfile", Parameters.profile().json()));
    }

    static void save(SharedPreferences prefs, Parameters recipe) {
        SharedPreferences.Editor edit = prefs.edit().putBoolean("sproutProfile", !recipe.gwhs());
        if (recipe.gwhs()) edit.putString("gwhsProfile", recipe.json());
        edit.apply();
    }

    static String label(MainActivity a, Parameters recipe) {
        return recipe.gwhs() ? a.s("GWHS · 2 requests","GWHS · 2 次请求") : a.s("SPROUT 2 · 8 requests","SPROUT 2 · 8 次请求");
    }

    static void choose(MainActivity a, Parameters initial, Consumer<Parameters> apply) {
        LinearLayout panel = a.column();
        a.pad(panel, 20, 10);
        RadioGroup methods = new RadioGroup(a);
        RadioButton gwhs = option(a, methods, a.s("GWHS Mask2Former · 2 requests","GWHS Mask2Former · 2 次请求"));
        RadioButton sprout = option(a, methods, a.s("SPROUT 2 · 8 requests","SPROUT 2 · 8 次请求"));
        panel.addView(methods);
        LinearLayout thresholds = a.column();
        Parameters values = initial.gwhs() ? initial : Parameters.read(GwhsProfile.STRUCTURE,
                a.prefs.getString("gwhsProfile", Parameters.profile().json()));
        int type = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL;
        EditText structure = a.field(thresholds, a.s("Structure confidence · 0–1","结构置信度 · 0–1"), Double.toString(values.threshold), type);
        EditText symptom = a.field(thresholds, a.s("Symptom confidence · 0–1","症状置信度 · 0–1"), Double.toString(values.symptomThreshold), type);
        panel.addView(thresholds);
        TextView instructions = a.text("",14,MainActivity.GRAY,false);
        panel.addView(instructions);
        methods.setOnCheckedChangeListener((group,id) -> {
            boolean useGwhs = id == gwhs.getId();
            thresholds.setVisibility(useGwhs ? View.VISIBLE : View.GONE);
            instructions.setText(useGwhs ? a.s("Frame one ear. Match Structure and Symptom detections by mask overlap.",
                    "拍摄单穗。根据掩膜重合度关联结构与症状预测。") :
                    a.s("Eight fixed SPROUT prompts measure spikelets, development, health, symptoms, spots, peduncle, heads and tip overlap.",
                            "八组固定 SPROUT 提示词分析小穗、发育、健康、症状、斑点、穗下节、麦穗和顶端重合度。"));
        });
        methods.check(initial.gwhs() ? gwhs.getId() : sprout.getId());
        ScrollView scroll = new ScrollView(a); scroll.addView(panel);
        AlertDialog dialog = new AlertDialog.Builder(a).setTitle(a.s("Full profile parameters","综合分析参数"))
                .setView(scroll).setNegativeButton(a.s("Cancel","取消"),null)
                .setPositiveButton(a.s("Apply","应用"),null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Parameters recipe = Parameters.legacyProfile();
            if (gwhs.isChecked()) {
                Double first = confidence(a,structure), second = confidence(a,symptom);
                if (first == null || second == null) return;
                recipe = Parameters.gwhsProfile(first,second);
            }
            apply.accept(recipe); dialog.dismiss();
        });
    }

    private static RadioButton option(MainActivity a, RadioGroup group, String text) {
        RadioButton button = new RadioButton(a);
        button.setId(View.generateViewId()); button.setText(text); button.setMinHeight(a.dp(48));
        group.addView(button);
        return button;
    }

    private static Double confidence(MainActivity a, EditText field) {
        try {
            double n = Double.parseDouble(field.getText().toString().trim().replace(',','.'));
            if (n >= 0 && n <= 1) return n;
        } catch (NumberFormatException ignored) {}
        field.setError(a.s("Enter a number from 0 to 1.","请输入 0 到 1 之间的数字。"));
        return null;
    }
}
