package org.globalwheat.field;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;
import org.json.JSONException;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Runs SPROUT on each wheat head of a saved photo.
 *
 * <p>The parent response is kept at {@link Store.Photo#result()}. Each child request uses a
 * memory-backed JPEG cropped to one parent head, and its untouched response is stored beside the
 * parent under {@code result + ".spikes"}. Child boxes and masks therefore use crop pixels, not
 * full-photo pixels. Sidecars are named by stable ordinal IDs 1..n so an interrupted run can
 * resume without moving data between heads.</p>
 */
final class SpikeRun {
    private static final String HEAD_PROMPT = "wheat head";
    private static final String SPIKE_PROMPT = "wheat spikelet";
    private static final int JPEG_QUALITY = 95;

    interface Predict {
        String fetch(String prompt, Gateway.Jpeg jpeg) throws IOException;
    }

    /** The caller withdrew permission before a network request. No request was made. */
    static final class Paused extends Exception {
        Paused() { super("Spike run paused"); }
    }

    static File child(File result, int spikeId) {
        return new File(new File(result + ".spikes"), spikeId + ".json");
    }

    static Rect bounds(Prediction.Head head, int width, int height) {
        if (head == null || width <= 0 || height <= 0) return new Rect();
        double x = head.x(), y = head.y();
        int left = Math.max(0, (int)Math.floor(x));
        int top = Math.max(0, (int)Math.floor(y));
        int right = Math.min(width, (int)Math.ceil(x + head.w()));
        int bottom = Math.min(height, (int)Math.ceil(y + head.h()));
        return new Rect(left, top, Math.max(left, right), Math.max(top, bottom));
    }

    static void remove(File result) {
        if (result != null) deleteTree(new File(result + ".spikes"));
    }

    static int run(Store.Photo photo, Predict gateway, BooleanSupplier allowed,
                   Consumer<String> progress) throws Exception {
        if (photo == null || gateway == null) throw new IllegalArgumentException("Missing spike run input");
        File parent = photo.result();
        Prediction heads;
        if(parent.isFile()) heads = validate(Profile.read(parent),photo.w(),photo.h());
        else {
            check(allowed);
            report(progress,"Detecting spikes");
            String raw = gateway.fetch(HEAD_PROMPT,Gateway.Jpeg.file(photo.file()));
            heads = validate(raw,photo.w(),photo.h());
            Profile.write(parent,raw);
        }

        int total = heads.heads.size();
        for (int i = 0; i < total; i++) {
            int spikeId = i + 1;
            File target = child(parent, spikeId);
            if (target.isFile()) continue;

            check(allowed);
            report(progress, "Spike " + spikeId + " of " + total);
            Rect crop = bounds(heads.heads.get(i), photo.w(), photo.h());
            if (crop.width() <= 0 || crop.height() <= 0)
                throw new IOException("Invalid wheat head bounds");

            Gateway.Jpeg jpeg = crop(photo.file(),crop,spikeId);
            check(allowed);
            String childRaw = gateway.fetch(SPIKE_PROMPT,jpeg);
            validate(childRaw,crop.width(),crop.height());
            File dir=target.getParentFile();
            if(!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cannot save spike result");
            Profile.write(target,childRaw);
        }
        return total;
    }

    private static void check(BooleanSupplier allowed) throws Paused {
        if (allowed != null && !allowed.getAsBoolean()) throw new Paused();
    }

    private static void report(Consumer<String> progress, String message) {
        if (progress != null) progress.accept(message);
    }

    private static Prediction validate(String raw,int width,int height) throws JSONException {
        Prediction result = new Prediction(raw,width,height);
        if (!Gateway.SPROUT.equals(result.model)) throw new JSONException("Unexpected model");
        java.util.Set<Integer> ids=new java.util.HashSet<>();
        for(Prediction.Head h:result.heads) {
            if(!ids.add(h.idx()) || !Float.isFinite(h.x()) || !Float.isFinite(h.y()) ||
                    !Float.isFinite(h.w()) || !Float.isFinite(h.h()) || bounds(h,width,height).isEmpty())
                throw new JSONException("Invalid or duplicate detection");
        }
        return result;
    }

    private static Gateway.Jpeg crop(File source, Rect bounds, int spikeId) throws IOException {
        BitmapRegionDecoder decoder = null;
        Bitmap bitmap = null;
        try {
            decoder = BitmapRegionDecoder.newInstance(source.getAbsolutePath(), false);
            bitmap = decoder.decodeRegion(bounds, new BitmapFactory.Options());
            if (bitmap == null) throw new IOException("Could not crop wheat head " + spikeId);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG,JPEG_QUALITY,out))
                throw new IOException("Could not encode spike "+spikeId);
            return Gateway.Jpeg.memory(out);
        } finally {
            if (bitmap != null) bitmap.recycle();
            if (decoder != null) decoder.recycle();
        }
    }

    private static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteTree(child);
        file.delete();
    }

    private SpikeRun() {}
}
