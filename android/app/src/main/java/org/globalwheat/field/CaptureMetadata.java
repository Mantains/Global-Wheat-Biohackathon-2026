package org.globalwheat.field;

import org.json.JSONException;
import org.json.JSONObject;

/** Source image time and measured position. Missing measurements stay absent. */
record CaptureMetadata(long capturedAt, String timeSource, Double latitude, Double longitude,
                       Double accuracyMeters, String locationSource, Long locationTime, String sourceLocalTime) {
    CaptureMetadata(long capturedAt,String timeSource,Double latitude,Double longitude,Double accuracyMeters,
                    String locationSource,Long locationTime) {
        this(capturedAt,timeSource,latitude,longitude,accuracyMeters,locationSource,locationTime,"");
    }

    CaptureMetadata {
        if (sourceLocalTime == null) sourceLocalTime = "";
        if (timeSource == null) timeSource = "";
        if (locationSource == null) locationSource = "";
        if ((latitude == null) != (longitude == null)) throw new IllegalArgumentException("Incomplete image coordinates");
        if (latitude != null) new FieldSite(latitude,longitude);
        if (accuracyMeters != null && (!Double.isFinite(accuracyMeters) || accuracyMeters < 0))
            throw new IllegalArgumentException("Invalid location accuracy");
        if (capturedAt <= 0) { capturedAt = 0; timeSource = ""; }
        if (latitude == null) { locationSource = ""; locationTime = null; accuracyMeters = null; }
    }

    static CaptureMetadata unknown() {
        return new CaptureMetadata(0,"",null,null,null,"",null);
    }

    JSONObject json() throws JSONException {
        return new JSONObject().put("capturedAt",capturedAt).put("timeSource",timeSource)
                .put("latitude",latitude).put("longitude",longitude).put("accuracyMeters",accuracyMeters)
                .put("locationSource",locationSource).put("locationTime",locationTime).put("sourceLocalTime",sourceLocalTime);
    }

    static CaptureMetadata read(JSONObject obj) throws JSONException {
        return new CaptureMetadata(obj.getLong("capturedAt"),obj.optString("timeSource"),
                number(obj,"latitude"),number(obj,"longitude"),number(obj,"accuracyMeters"),
                obj.optString("locationSource"),obj.isNull("locationTime") ? null : obj.getLong("locationTime"),obj.optString("sourceLocalTime"));
    }

    private static Double number(JSONObject obj, String key) throws JSONException {
        return obj.isNull(key) ? null : obj.getDouble(key);
    }
}
