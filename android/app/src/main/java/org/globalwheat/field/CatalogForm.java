package org.globalwheat.field;

import android.text.InputType;
import android.widget.*;
import java.util.*;
import org.json.*;
import static org.globalwheat.field.MainActivity.*;
import static org.globalwheat.field.Store.Photo;

/** Renders reviewed control descriptors without allowing arbitrary API routes or query keys. */
final class CatalogForm {
    final LinearLayout panel;
    private final ModelCatalog.Spec spec;
    private final Photo photo;
    private final Map<ModelCatalog.Control, EditText> text = new LinkedHashMap<>();
    private final Map<ModelCatalog.Control, Spinner> choices = new LinkedHashMap<>();

    CatalogForm(MainActivity a, ModelCatalog.Spec spec, Parameters initial, Photo photo) {
        this.spec = spec;
        this.photo = photo;
        panel = a.column();
        a.gap(panel, 12);
        panel.addView(a.text(spec.description(a.chinese), 15, GREEN, true));
        if (spec.external()) panel.addView(a.text(a.s("Images are forwarded through the gateway to Google Vertex AI. Use approved images only.",
                "图片将由网关转发至 Google Vertex AI。仅可使用获准分享的图片。"),14, RED, false));
        JSONObject values;
        try { values = new JSONObject(initial.json()); }
        catch (JSONException e) { throw new IllegalArgumentException(e); }
        for (ModelCatalog.Control field : spec.controls()) {
            String label = label(a, field.key());
            String value = values.optString(field.key(), field.initial());
            switch (field.type()) {
                case CHOICE -> {
                    a.gap(panel, 8);
                    panel.addView(a.text(label, 14, INK, true));
                    Spinner spinner = new Spinner(a);
                    spinner.setContentDescription(label);
                    spinner.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, field.choices()));
                    spinner.setSelection(Math.max(0, field.choices().indexOf(value)));
                    choices.put(field, spinner);
                    panel.addView(spinner, -1, a.dp(48));
                }
                case BOXES -> {
                    if (photo == null) {
                        panel.addView(a.text(a.s("After capture, open Edit parameters on each photo to add boxes. Upload waits for examples.",
                                "采集后请在每张照片的编辑参数中填写示例框，补充前不会上传。"),14,GRAY,false));
                    } else {
                        String size = photo.w() + " × " + photo.h();
                        panel.addView(a.text(size + a.s(" px · Use one box per example, usually three.",
                                " 像素 · 每个示例一个框，建议三个。"),14,GRAY,false));
                        text.put(field, a.field(panel, label + " [[x,y,w,h,1]]", value, InputType.TYPE_CLASS_TEXT));
                    }
                }
                case TEXT -> text.put(field, a.field(panel, label + " · " + field.max(), value, InputType.TYPE_CLASS_TEXT));
                case INTEGER, DECIMAL -> {
                    int type = InputType.TYPE_CLASS_NUMBER;
                    if (field.type() == ModelCatalog.Field.DECIMAL) type |= InputType.TYPE_NUMBER_FLAG_DECIMAL;
                    text.put(field, a.field(panel, label + " · " + field.min() + "–" + field.max(), value, type));
                }
            }
        }
        if (spec.controls().isEmpty()) panel.addView(a.text(a.s("This model has fixed settings.",
                "此模型使用固定参数。"),14,GRAY,false));
    }
    private static String label(MainActivity a, String key) {
        return switch (key) {
            case "prompt" -> a.s("Prompt", "提示词");
            case "boxes" -> a.s("Examples", "示例框");
            case "mode" -> a.s("Output mode", "输出模式");
            case "aspect_ratio" -> a.s("Aspect ratio", "宽高比");
            case "image_size" -> a.s("Output size", "输出尺寸");
            case "size" -> a.s("Image output size (ignored for text)", "输出图片尺寸（文本模式忽略）");
            case "side" -> a.s("Long edge (px)", "长边（像素）");
            case "imgsz" -> a.s("Model size (px)", "模型尺寸（像素）");
            case "confidence_threshold" -> a.s("Confidence", "置信度");
            default -> key;
        };
    }
    void reset() {
        text.forEach((field, input) -> input.setText(field.initial()));
        choices.forEach((field, spinner) -> spinner.setSelection(field.choices().indexOf(field.initial())));
    }
    Parameters read() {
        Map<String,Object> fields = new LinkedHashMap<>();
        choices.forEach((field, spinner) -> fields.put(field.key(), spinner.getSelectedItem()));
        text.forEach((field, input) -> {
            String value = input.getText().toString();
            if (field.type() == ModelCatalog.Field.BOXES)
                value = Parameters.geometry(value, true, photo.w(), photo.h());
            fields.put(field.key(), value);
        });
        Parameters params = Parameters.read(spec.id(), new JSONObject(fields).toString());
        if (params.needsInput() && !(photo == null && spec.output() == ModelCatalog.Output.COUNT))
            throw new IllegalArgumentException(spec.output() == ModelCatalog.Output.COUNT ?
                    "Add example boxes for this photo." : "Enter a prompt.");
        return params;
    }
}
