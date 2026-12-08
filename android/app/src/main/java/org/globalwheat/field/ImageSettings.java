package org.globalwheat.field;

import java.util.Arrays;

/** Image preparation is independent of the inference model and SAM's internal input size. */
record ImageSettings(int longEdge, int quality) {
    static final int[] EDGES = {1536, 2048, 2560, 3072};
    static final int[] QUALITIES = {80, 85, 90, 93, 95, 100};
    static final int PIXEL_BUDGET = 3_800_000;

    static final ImageSettings FAST = new ImageSettings(1008, 93);
    static final ImageSettings HIGH = new ImageSettings(3072, 93);

    ImageSettings {
        boolean fast = longEdge == 1008 && quality == 93;
        if (!fast && (Arrays.binarySearch(EDGES, longEdge) < 0 || Arrays.binarySearch(QUALITIES, quality) < 0)) {
            throw new IllegalArgumentException("Invalid JPEG preset");
        }
    }

    boolean fast() { return equals(FAST); }

    record Size(int width, int height) {}

    Size fit(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException("Invalid image dimensions");
        double scale = Math.min(1, (double) longEdge / Math.max(width, height));
        // Bound memory for the decoded image, mask overlays and profile analysis together.
        scale = Math.min(scale, Math.sqrt(PIXEL_BUDGET / ((double) width * height)));
        int w = Math.max(1, (int) Math.round(width * scale));
        int h = Math.max(1, (int) Math.round(height * scale));
        if ((long) w * h > PIXEL_BUDGET) {
            if (w >= h) w = PIXEL_BUDGET / h;
            else h = PIXEL_BUDGET / w;
        }
        return new Size(w, h);
    }
}
