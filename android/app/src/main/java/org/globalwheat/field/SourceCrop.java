package org.globalwheat.field;

import android.graphics.Rect;

/** All coordinates refer to the upright original; right and bottom are exclusive. */
record SourceCrop(int width, int height, int left, int top, int right, int bottom) {
    SourceCrop {
        if (width <= 0 || height <= 0 || left < 0 || top < 0 || right > width || bottom > height
                || right <= left || bottom <= top) throw new IllegalArgumentException("Invalid source region");
    }
    static SourceCrop full(int w, int h) { return new SourceCrop(w, h, 0, 0, w, h); }
    Rect rect() { return new Rect(left, top, right, bottom); }
    ImageSettings.Size output(ImageSettings settings) { return settings.fit(right-left, bottom-top); }
    String pack() { return width+","+height+","+left+","+top+","+right+","+bottom; }
    static SourceCrop unpack(String value) {
        if (value == null || value.isEmpty()) return null;
        String[] parts = value.split(",", -1);
        if (parts.length != 6) throw new IllegalArgumentException("Invalid stored source region");
        return new SourceCrop(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), Integer.parseInt(parts[5]));
    }
}
