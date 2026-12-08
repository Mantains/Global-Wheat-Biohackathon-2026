package org.globalwheat.field;

import android.content.SharedPreferences;

/** Separate defaults for single-model and full-profile intake. Never change existing rows here. */
final class ImagePreferences {
    private static String key(boolean full) {
        return full ? "profileImage." : "standardImage.";
    }

    static ImageSettings read(SharedPreferences prefs, boolean full) {
        String prefix = key(full);
        ImageSettings fallback = full ? ImageSettings.HIGH : ImageSettings.FAST;
        return new ImageSettings(prefs.getInt(prefix + "edge", fallback.longEdge()),
                prefs.getInt(prefix + "quality", fallback.quality()));
    }

    static void save(SharedPreferences prefs, boolean full, ImageSettings value) {
        String prefix = key(full);
        prefs.edit().putInt(prefix + "edge", value.longEdge())
                .putInt(prefix + "quality", value.quality()).apply();
    }
}
