package org.globalwheat.field;

import android.text.InputType;
import android.view.View;
import android.widget.*;
import java.util.function.Function;

/** An optional WGS84 point. Clearing both coordinates restores inheritance. */
final class SiteInputs {
    final EditText latitude, longitude;
    final LinearLayout fields;

    SiteInputs(FieldActivity a, LinearLayout parent, boolean zh, String lat, String lon, boolean expanded) {
        fields = a.column();
        TextView toggle = a.button(zh ? "地块坐标（可选）" : "Field coordinates (optional)",
                FieldActivity.GREEN, FieldActivity.MINT,
                () -> fields.setVisibility(fields.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        parent.addView(toggle);
        parent.addView(fields);
        Function<String,EditText> coordinate = label -> {
            fields.addView(a.text(label,14,FieldActivity.INK,true));
            EditText input = new EditText(a);
            input.setSingleLine();
            input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED
                    | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            input.setContentDescription(label);
            fields.addView(input);
            return input;
        };
        latitude = coordinate.apply(zh ? "纬度（−90 至 90）" : "Latitude (−90 to 90)");
        longitude = coordinate.apply(zh ? "经度（−180 至 180）" : "Longitude (−180 to 180)");
        latitude.setText(lat); longitude.setText(lon);
        fields.setVisibility(expanded || !lat.isEmpty() || !lon.isEmpty() ? View.VISIBLE : View.GONE);
    }

    FieldSite read(boolean zh) {
        try { return FieldSite.parse(latitude.getText().toString().trim(),longitude.getText().toString().trim()); }
        catch (IllegalArgumentException ex) {
            fields.setVisibility(View.VISIBLE);
            latitude.setError(zh ? "请输入有效的经纬度，或将两项都留空。" : "Enter both coordinates in range, or leave both empty.");
            latitude.requestFocus();
            throw ex;
        }
    }
}
