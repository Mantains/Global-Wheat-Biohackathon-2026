package org.globalwheat.field;

import org.json.*;
import java.util.Locale;

/** Non-instance answers have no object count. Their exact values remain in the original JSON. */
final class ResultSummary {
    static String describe(String model, JSONObject root, boolean zh) throws JSONException {
        return switch (ModelCatalog.get(model).output()) {
            case COUNT -> String.format(Locale.ROOT, zh ? "估计数量  %.2f" : "Estimated count  %.2f",
                    root.getDouble("count"));
            case FEATURES -> {
                JSONObject features = root.optJSONObject("features");
                JSONArray embedding = root.optJSONArray("embedding");
                if (features == null && embedding == null) throw new JSONException("Features missing");
                String description = "";
                if (features != null) {
                    JSONArray grid = features.getJSONArray("size");
                    description = (zh ? "网格  " : "Grid  ") + grid.getInt(0) + " × " + grid.getInt(1)
                            + " · " + features.getInt("dim") + "D";
                }
                if (embedding != null) description += (zh ? "  向量  " : "  Embedding  ") + embedding.length() + "D";
                yield description.trim();
            }
            case EDIT, ANSWER -> {
                JSONObject image = root.optJSONObject("image");
                String answer = root.isNull("answer") ? "" : root.getString("answer");
                if (image != null) {
                    if (image.getString("data").isEmpty()) throw new JSONException("Image missing");
                    answer += (answer.isEmpty() ? "" : "\n") + (zh ? "模型输出图片  " : "Model output  ")
                            + image.getInt("width") + " × " + image.getInt("height");
                }
                if (answer.isEmpty()) throw new JSONException("Answer missing");
                yield answer;
            }
            default -> "";
        };
    }
}
