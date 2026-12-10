package org.globalwheat.field;

import android.widget.LinearLayout;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.json.*;
import static org.globalwheat.field.MainActivity.*;

/** The GWHS denominator is the number of structure spikelet detections, excluding peduncles. */
final class GwhsTraits {
    private final Map<String,Integer> structures = new LinkedHashMap<>();
    private final Map<String,Integer> symptoms = new LinkedHashMap<>();
    int profiles, spikelets, matched, ambiguous, peduncles, unusedSymptoms, otherStructure, capped;

    void add(JSONObject summary) throws JSONException {
        JSONArray rows = summary.getJSONArray("spikelets");
        profiles++;
        spikelets += rows.length();
        peduncles += summary.getInt("peduncles");
        unusedSymptoms += summary.getInt("unmatched_symptoms");
        otherStructure += summary.getInt("other_structure");
        int paired = 0;
        for (int i=0; i<rows.length(); i++) {
            JSONObject item = rows.getJSONObject(i);
            String status = item.getString("match_status");
            if (status.equals("matched")) paired++;
            if (status.equals("ambiguous")) ambiguous++;
            structures.merge(item.getString("structure"),1,Integer::sum);
            symptoms.merge(status.equals("matched") ? item.getString("symptom") : status,1,Integer::sum);
        }
        matched += paired;
        if (rows.length() + summary.getInt("peduncles") + summary.getInt("other_structure") >= 100
                || paired + summary.getInt("unmatched_symptoms") >= 100) capped++;
    }

    static String label(String key, boolean zh) {
        if (key == null) return null;
        return switch (key) {
            case "spikelet_-_side1" -> zh ? "第一侧小穗" : "Side 1";
            case "spikelet_-_side2" -> zh ? "第二侧小穗" : "Side 2";
            case "spikelet_-_terminal" -> zh ? "顶端小穗" : "Terminal";
            case "spikelet_-_terminal_underdeveloped" -> zh ? "发育不全的顶端小穗" : "Underdeveloped terminal";
            case "spikelet _-_underdeveloped_side1" -> zh ? "第一侧发育不全小穗" : "Underdeveloped side 1";
            case "spikelet _-_underdeveloped_side2" -> zh ? "第二侧发育不全小穗" : "Underdeveloped side 2";
            case "peduncle" -> zh ? "穗下节" : "Peduncle";
            case "rachis" -> zh ? "穗轴" : "Rachis";
            case "Green-Spikelet" -> zh ? "绿色" : "Green";
            case "Bleached-Spikelet" -> zh ? "白化" : "Bleached";
            case "Bleached-spikelet-black-spots" -> zh ? "白化并有黑斑" : "Bleached with black spots";
            case "Brown-Spikelet" -> zh ? "褐色" : "Brown";
            case "Blackened-Spikelet" -> zh ? "发黑" : "Blackened";
            case "ambiguous" -> zh ? "匹配有歧义" : "Ambiguous match";
            case "unmatched" -> zh ? "未匹配症状" : "No symptom match";
            default -> key;
        };
    }

    static void details(MainActivity a, LinearLayout panel, JSONObject item, boolean expanded) {
        String status = item.optString("match_status");
        boolean matched = status.equals("matched");
        panel.addView(a.text(a.s("Structure · ","结构 · ") + label(item.optString("structure"),a.chinese)
                + confidence(item,"score"),14,INK,true));
        panel.addView(a.text(a.s("Symptom · ","症状 · ") + label(matched ? item.optString("symptom") : status,a.chinese)
                + confidence(item,"symptom_score"),14,matched ? GREEN : GRAY,true));
        if (expanded && matched) panel.addView(a.text(String.format(Locale.ROOT,
                a.s("Symptom #%d · mask IoU %.2f","症状实例 #%d · 掩膜 IoU %.2f"),
                item.optInt("symptom_idx"),item.optDouble("mask_iou")),14,GRAY,false));
    }

    private static String confidence(JSONObject item,String key) {
        return item.isNull(key) ? "" : String.format(Locale.ROOT," · %.1f%%",100*item.optDouble(key));
    }

    void render(Review review, LinearLayout panel) {
        MainActivity a = review.a;
        review.heading(panel,"GWHS Mask2Former");
        panel.addView(a.text(String.format(Locale.ROOT,a.s("Spikelets %d · Profiles %d","%d 个小穗 · %d 份综合分析"),
                spikelets,profiles),20,INK,true));
        panel.addView(a.text(String.format(Locale.ROOT,a.s("Symptom matches %d / %d · %d ambiguous",
                "症状匹配 %d / %d · %d 个匹配有歧义"),matched,spikelets,ambiguous),15,GREEN,true));
        panel.addView(a.text(String.format(Locale.ROOT,a.s("Peduncles %d · Unpaired symptom detections %d",
                "穗下节 %d · 未关联症状实例 %d"),peduncles,unusedSymptoms),14,GRAY,false));
        if (otherStructure>0) panel.addView(a.text(a.s("Other structure detections · ","其他结构实例 · ")+otherStructure,14,GRAY,false));
        if (capped>0) panel.addView(a.text(a.s("Profiles reaching the 100-instance limit · ","达到 100 个实例上限的综合分析 · ")+capped,14,RED,true));
        if (spikelets==0) return;
        panel.addView(a.text(a.s("Percentages use all structure spikelets. A symptom match requires a unique best mask overlap in both directions (IoU ≥ 0.30).",
                "百分比以全部结构小穗为分母。两份预测须互为唯一最佳掩膜匹配，且 IoU ≥ 0.30。"),14,GRAY,false));
        review.bars(panel,a.s("Structure","结构"),structures,spikelets);
        review.bars(panel,a.s("Symptom appearance","症状外观"),symptoms,spikelets);
    }
}
