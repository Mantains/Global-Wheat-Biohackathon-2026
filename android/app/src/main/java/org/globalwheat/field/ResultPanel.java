package org.globalwheat.field;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.widget.*;
import org.json.*;
import static org.globalwheat.field.MainActivity.*;

/** Decode a bounded preview off the UI thread. Never fetch a remote image or write a crop. */
record ResultPanel(String text, Bitmap image) {
    static ResultPanel read(String model, String raw, boolean zh) throws JSONException {
        JSONObject root = new JSONObject(raw);
        String description = ResultSummary.describe(model, root, zh);
        JSONObject image = root.optJSONObject("image");
        Bitmap preview = null;
        if (image != null) {
            byte[] data = Base64.decode(image.getString("data"), Base64.DEFAULT);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1536)
                options.inSampleSize *= 2;
            preview = BitmapFactory.decodeByteArray(data, 0, data.length, options);
        }
        return new ResultPanel(description, preview);
    }
    void render(MainActivity a, LinearLayout panel) {
        TextView answer = a.text(text, 16, INK, true);
        answer.setTextIsSelectable(true);
        panel.addView(answer);
        panel.addView(a.text(a.s("This result has no detection layers.", "此结果未提供目标检测图层。"),
                14, GRAY, false));
        if (image != null) {
            ImageView view = new ImageView(a);
            view.setAdjustViewBounds(true);
            view.setImageBitmap(image);
            view.setContentDescription(a.s("Model output", "模型输出图片"));
            panel.addView(view, -1, -2);
        }
    }
}
