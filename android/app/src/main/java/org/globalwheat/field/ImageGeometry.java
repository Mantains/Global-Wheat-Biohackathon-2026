package org.globalwheat.field;

import org.json.JSONArray;
import org.json.JSONException;

/** SAM example coordinates always refer to the current analysis JPEG, including on reruns. */
final class ImageGeometry {
    static Parameters remap(Parameters request, int oldWidth, int oldHeight, int width, int height) {
        if ((request.boxes.isEmpty() && request.points.isEmpty()) ||
                (oldWidth == width && oldHeight == height)) return request;
        double sx = (double) width / oldWidth;
        double sy = (double) height / oldHeight;
        if (request.spec().output() == ModelCatalog.Output.COUNT)
            return request.withBoxes(resize(request.boxes, true, sx, sy, width, height));
        return new Parameters(request.model, request.prompt, request.threshold, request.size, request.limit,
                resize(request.boxes, true, sx, sy, width, height),
                resize(request.points, false, sx, sy, width, height));
    }

    private static String resize(String json, boolean boxes, double sx, double sy, int w, int h) {
        if (json.isEmpty()) return "";
        try {
            JSONArray examples = new JSONArray(json);
            for (int i = 0; i < examples.length(); i++) {
                JSONArray item = examples.getJSONArray(i);
                double x = item.getDouble(0) * sx;
                double y = item.getDouble(1) * sy;
                item.put(0, x).put(1, y);
                if (boxes) {
                    item.put(2, Math.min(w - x, item.getDouble(2) * sx));
                    item.put(3, Math.min(h - y, item.getDouble(3) * sy));
                }
            }
            return Parameters.geometry(examples.toString(), boxes, w, h);
        } catch (JSONException e) {
            throw new IllegalArgumentException("Invalid SAM geometry", e);
        }
    }
}
