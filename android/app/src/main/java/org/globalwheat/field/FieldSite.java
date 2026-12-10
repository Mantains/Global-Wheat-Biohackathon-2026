package org.globalwheat.field;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.Iterator;

/** A user-defined WGS84 plot or site position, separate from a camera location fix. */
record FieldSite(double latitude, double longitude) {
    FieldSite {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude) || Math.abs(latitude) > 90 || Math.abs(longitude) > 180)
            throw new IllegalArgumentException("Invalid WGS84 latitude or longitude");
    }

    static FieldSite parse(String latitude, String longitude) {
        String lat = latitude == null ? "" : latitude.trim();
        String lon = longitude == null ? "" : longitude.trim();
        if (lat.isEmpty() && lon.isEmpty()) return null;
        return new FieldSite(Double.parseDouble(lat), Double.parseDouble(lon));
    }

    static FieldSite fromPlot(String metadata) {
        if (metadata == null || metadata.isEmpty()) return null;
        try {
            JSONObject fields = new JSONObject(metadata);
            String lat = "", lon = "";
            for (Iterator<String> it = fields.keys(); it.hasNext();) {
                String key = it.next();
                if (key.equalsIgnoreCase("latitude")) lat = fields.optString(key);
                if (key.equalsIgnoreCase("longitude")) lon = fields.optString(key);
            }
            return parse(lat,lon);
        } catch (JSONException | IllegalArgumentException ignored) {
            // v5 designs accepted arbitrary columns, including unvalidated legacy coordinates.
            return null;
        }
    }

    JSONObject json() throws JSONException {
        return new JSONObject().put("latitude",latitude).put("longitude",longitude);
    }

    static FieldSite read(JSONObject obj) throws JSONException {
        return obj == null ? null : new FieldSite(obj.getDouble("latitude"),obj.getDouble("longitude"));
    }
}
