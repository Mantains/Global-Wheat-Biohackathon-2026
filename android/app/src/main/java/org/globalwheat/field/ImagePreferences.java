package org.globalwheat.field;

import android.content.SharedPreferences;

/** Independent defaults for each intake workflow. Never change existing rows here. */
enum ImagePreferences {
    LOCAL("localImage.", ImageSettings.HIGH),
    SINGLE("standardImage.", ImageSettings.FAST),
    PROFILE("profileImage.", ImageSettings.HIGH);

    private final String prefix;
    private final ImageSettings fallback;

    ImagePreferences(String prefix, ImageSettings fallback) {
        this.prefix = prefix;
        this.fallback = fallback;
    }

    static ImagePreferences forRequest(Parameters request) {
        if (request == null) return LOCAL;
        return request.full || request.perSpike ? PROFILE : SINGLE;
    }

    ImageSettings read(SharedPreferences prefs) {
        return new ImageSettings(prefs.getInt(prefix + "edge", fallback.longEdge()),
                prefs.getInt(prefix + "quality", fallback.quality()));
    }

    void save(SharedPreferences prefs, ImageSettings value) {
        prefs.edit().putInt(prefix + "edge", value.longEdge())
                .putInt(prefix + "quality", value.quality()).apply();
    }
}
