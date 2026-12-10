package org.globalwheat.field;

import java.util.*;
import org.json.*;

/** Reviewed gateway IDs and upload controls. The URL and credentials never come from the catalog. */
final class ModelCatalog {
    enum Output { INSTANCES, CLASSES, COUNT, FEATURES, ANSWER, EDIT }
    enum Field { TEXT, BOXES, INTEGER, DECIMAL, CHOICE }

    record Control(String key, Field type, String initial, int min, int max, List<String> choices) {
        Object validate(String value) {
            String input = value.trim();
            return switch (type) {
                case TEXT -> {
                    if (input.codePointCount(0, input.length()) > max)
                        throw new IllegalArgumentException("Prompt exceeds " + max + " characters.");
                    yield input;
                }
                case BOXES -> {
                    if (input.isEmpty()) yield "";
                    try {
                        JSONArray boxes = new JSONArray(input);
                        for (int i = 0; i < boxes.length(); i++) {
                            JSONArray box = boxes.getJSONArray(i);
                            if (box.length() != 5 || box.getDouble(4) != 1)
                                throw new IllegalArgumentException("Use [x,y,width,height,1] for each example.");
                        }
                        yield boxes.length() == 0 ? "" : boxes.toString();
                    } catch (JSONException e) {
                        throw new IllegalArgumentException("Invalid example boxes.");
                    }
                }
                case CHOICE -> {
                    if (!choices.contains(input)) throw new IllegalArgumentException("Invalid " + key);
                    yield input;
                }
                case INTEGER, DECIMAL -> {
                    double n = Double.parseDouble(input.replace(',', '.'));
                    if (!(n >= min && n <= max) || (type == Field.INTEGER && n != Math.rint(n)))
                        throw new IllegalArgumentException(key + " must be between " + min + " and " + max + ".");
                    if (type == Field.INTEGER) yield (int) n;
                    yield n;
                }
            };
        }
    }

    record Spec(String id, String title, Output output, String en, String zh, List<Control> controls) {
        boolean standard() { return id.equals(Gateway.SPROUT) || id.equals(Gateway.SAM) || id.equals(Gateway.WEVIS); }
        boolean visibleByDefault() { return standard() || id.equals(GwhsProfile.STRUCTURE) || id.equals(GwhsProfile.SYMPTOM); }
        boolean external() { return id.startsWith("nano-banana-"); }
        boolean instances() { return output == Output.INSTANCES; }
        String description(boolean chinese) { return chinese ? zh : en; }
        Map<String,Object> parse(JSONObject json) {
            Map<String,Object> result = new LinkedHashMap<>();
            for (Control c : controls) {
                String raw = json.optString(c.key(), c.initial());
                if (c.type() == Field.CHOICE && raw.endsWith(".0")) raw = raw.substring(0, raw.length()-2);
                Object value = c.validate(raw);
                if (c.key().equals("size") && "text".equals(result.get("mode"))) continue;
                result.put(c.key(), value);
            }
            if (id.equals("sprout2-semantic")) {
                String prompt = (String) result.get("prompt");
                String[] parts = prompt.split(",", -1);
                if (parts.length > 9 || Arrays.stream(parts).anyMatch(p -> p.trim().isEmpty()))
                    throw new IllegalArgumentException("Enter 1 to 9 comma-separated classes.");
            }
            return Collections.unmodifiableMap(result);
        }
    }

    private static Control choice(String key, String initial, String... values) {
        return new Control(key, Field.CHOICE, initial, 0, 0, Arrays.asList(values));
    }
    private static Control prompt(String initial) {
        return new Control("prompt", Field.TEXT, initial, 0, 300, Collections.emptyList());
    }
    private static final Map<String,Spec> ALL = new LinkedHashMap<>();
    private static void add(String id, String title, Output output, String en, String zh, Control... controls) {
        ALL.put(id, new Spec(id, title, output, en, zh, Arrays.asList(controls)));
    }
    private static void edit(String id, String suffix, String... sizes) {
        add(id, "Nano Banana " + suffix, Output.EDIT, "Image editing · Google Vertex AI", "图像编辑 · Google Vertex AI",
                prompt(""), choice("aspect_ratio", "auto", "auto","1:1","2:3","3:2","3:4","4:3","4:5","5:4","9:16","16:9","21:9"),
                choice("image_size", "1K", sizes));
    }
    static {
        add(Gateway.SPROUT, "SPROUT 2", Output.INSTANCES, "Instance masks · up to 31", "实例掩膜 · 最多 31 个");
        add(Gateway.SAM, "SAM 3.1", Output.INSTANCES, "Masks, scores and examples", "掩膜、分数和示例");
        add(Gateway.WEVIS, "WeVisOne", Output.INSTANCES, "Masks · up to 100, no scores", "掩膜 · 最多 100 个，无分数");
        Control gwhsThreshold = new Control("confidence_threshold", Field.DECIMAL, "0.5", 0, 1, Collections.emptyList());
        add(GwhsProfile.STRUCTURE, "GWHS Mask2Former · Structure", Output.INSTANCES,
                "Single ear · spikelet position, development and peduncle", "单穗 · 小穗位置、发育和穗下节", gwhsThreshold);
        add(GwhsProfile.SYMPTOM, "GWHS Mask2Former · Symptom", Output.INSTANCES,
                "Single ear · spikelet colour and spotting", "单穗 · 小穗颜色和斑点", gwhsThreshold);
        add("sprout2-semantic", "SPROUT 2 Semantic", Output.CLASSES, "1–9 comma-separated classes", "1–9 个类别，英文逗号分隔",
                prompt("wheat head, wheat leaf, wheat stem"));
        add("gwfss-segformer-b4", "SegFormer B4", Output.CLASSES, "Wheat organ masks", "小麦器官掩膜");
        add("sprout-l-gwfss", "SPROUT-L GWFSS", Output.CLASSES, "Wheat organ masks", "小麦器官掩膜");
        add("tasselnetv4", "TasselNetV4", Output.COUNT, "Estimated count · example boxes required", "估计数量 · 需要示例框",
                new Control("boxes", Field.BOXES, "", 0, 0, Collections.emptyList()));
        Control threshold = new Control("confidence_threshold", Field.DECIMAL, "0.25", 0, 1, Collections.emptyList());
        Control size = choice("imgsz", "1280", "640", "1024", "1280");
        add("yolo26-ultralytics", "YOLO26", Output.INSTANCES, "COCO object boxes", "COCO 目标框", threshold, size);
        add("yolo26-seg-ultralytics", "YOLO26 Seg", Output.INSTANCES, "COCO instance masks", "COCO 实例掩膜", threshold, size);
        add("dinov3-vitl16", "DINOv3 ViT-L/16", Output.FEATURES, "Feature grid and embedding", "特征网格与向量",
                new Control("side", Field.INTEGER, "512", 224, 768, Collections.emptyList()));
        add("dinov3-vith16plus", "DINOv3 ViT-H+/16", Output.FEATURES, "Feature grid and embedding", "特征网格与向量",
                new Control("side", Field.INTEGER, "384", 224, 640, Collections.emptyList()));
        add("internvl-u", "InternVL-U", Output.ANSWER, "Question or image edit", "图像问答或编辑",
                prompt(""), choice("mode", "text", "text","image","text_image"), choice("size", "1024","512","768","1024"));
        edit("nano-banana-2.1", "2.1", "1K", "2K");
        edit("nano-banana-2", "2", "512", "1K", "2K");
        edit("nano-banana-pro", "Pro", "1K");
    }
    static Collection<Spec> all() { return Collections.unmodifiableCollection(ALL.values()); }
    static Spec get(String id) {
        Spec spec = ALL.get(id);
        if (spec == null) throw new IllegalArgumentException("Unknown model");
        return spec;
    }
}
