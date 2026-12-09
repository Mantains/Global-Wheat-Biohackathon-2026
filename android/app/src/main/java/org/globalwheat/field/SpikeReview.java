package org.globalwheat.field;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import static org.globalwheat.field.MainActivity.*;

/** The photo, its numbered spikes and their spikelets share Review's navigation stack. */
final class SpikeReview {
    static void render(MainActivity a, Store.Photo photo) {
        LinearLayout panel = a.column();
        a.block(panel, 8);
        int generation = a.generation;
        boolean inReview = a.tab == 2;
        int selected = inReview ? a.highlight : -1;
        panel.addView(a.text(a.s("Loading results…","正在读取结果…"), 14, GRAY, false));
        io.execute(() -> {
            try {
                List<SpikeResults.Spike> spikes = SpikeResults.read(photo);
                Bitmap image = BitmapFactory.decodeFile(photo.file().getPath());
                if (image == null) throw new IOException("Missing saved photo");
                SpikeResults.Spike focus = selected > 0 ? spikes.get(selected - 1) : null;
                Bitmap preview = image;
                Prediction layer = null;
                if (focus != null) {
                    Rect box = focus.box();
                    preview = Bitmap.createBitmap(image, box.left, box.top, box.width(), box.height());
                    layer = focus.spikelets();
                } else if (inReview) {
                    layer = new Prediction(Profile.read(photo.result()), photo.w(), photo.h());
                    // The same one-based identifiers appear on the image, in the list and in the export.
                    for (SpikeResults.Spike spike : spikes) {
                        Prediction.Head h = spike.head();
                        layer.heads.set(spike.id() - 1, new Prediction.Head(spike.id(), h.x(), h.y(), h.w(), h.h(), h.score(), h.mask()));
                    }
                }
                Bitmap shown = preview;
                Prediction data = layer;
                Bitmap masks = data != null && data.heads.stream().anyMatch(h -> h.mask() != null)
                        ? Overlay.renderMasks(shown.getWidth(), shown.getHeight(), data, Collections.emptyMap()) : null;
                a.runOnUiThread(() -> {
                    if (a.generation != generation || a.isDestroyed()) {
                        if (masks != null) masks.recycle();
                        if (shown != image) shown.recycle();
                        image.recycle();
                        return;
                    }
                    panel.removeAllViews();
                    if (focus == null) summary(a, panel, spikes);
                    if (inReview) {
                        Overlay overlay = new Overlay(a, shown, masks, data, Collections.emptyMap());
                        overlay.showIds = true;
                        if (focus == null) overlay.onHit = id -> a.review.inspectSpike(id);
                        overlay.setContentDescription(focus == null ? a.s("Detected spikes","检测到的麦穗")
                                : a.s("Spikelet detections","小穗检测结果"));
                        a.round(overlay, DEEP, 12);
                        overlay.setClipToOutline(true);
                        panel.addView(overlay, -1, a.dp(Math.min(320, Math.max(200,
                                a.getResources().getConfiguration().screenHeightDp / 3))));
                        if (data != null) {
                            LinearLayout layers = a.row();
                            a.gap(panel, 8);
                            panel.addView(layers);
                            OverlayControls.bind(a, layers, overlay, true);
                        }
                    }
                    if (focus == null) spikes(a, panel, image, spikes);
                    else children(a, panel, image, focus);
                });
            } catch (Exception e) {
                a.runOnUiThread(() -> {
                    if (a.generation != generation || a.isDestroyed()) return;
                    panel.removeAllViews();
                    panel.addView(a.text(a.s("Cannot read saved spike results.","无法读取已保存的逐穗结果。"), 15, RED, false));
                });
            }
        });
    }

    private static void summary(MainActivity a, LinearLayout panel, List<SpikeResults.Spike> spikes) {
        int done = 0, count = 0;
        for (SpikeResults.Spike spike : spikes) {
            if (spike.spikelets() == null) continue;
            done++;
            count += spike.spikelets().heads.size();
        }
        LinearLayout metrics = a.row();
        a.flex(metrics, metric(a, a.s("Spikes","麦穗数"), Integer.toString(spikes.size())));
        a.gap(metrics, 8);
        a.flex(metrics, metric(a, a.s("Spikelets counted","已计数小穗"), done == 0 && !spikes.isEmpty() ? "—" : Integer.toString(count)));
        panel.addView(metrics);
        if (done < spikes.size()) {
            a.gap(panel, 6);
            panel.addView(a.text(done + "/" + spikes.size() + a.s(" spikes analyzed"," 个麦穗已分析"), 14, GRAY, false));
        }
        a.gap(panel, 10);
    }

    private static LinearLayout metric(MainActivity a, String label, String value) {
        LinearLayout card = a.column();
        a.round(card, WHITE, 12);
        a.pad(card, 14, 8);
        card.addView(a.text(value, 24, GREEN, true));
        card.addView(a.text(label, 14, GRAY, false));
        return card;
    }

    private static void spikes(MainActivity a, LinearLayout panel, Bitmap image, List<SpikeResults.Spike> spikes) {
        a.gap(panel, 12);
        if (spikes.isEmpty()) {
            panel.addView(a.text(a.s("No spikes detected in this photo.","这张照片中未检测到麦穗。"), 16, INK, true));
            return;
        }
        panel.addView(a.text(a.s("Choose a spike","选择麦穗"), 18, INK, true));
        for (SpikeResults.Spike spike : spikes) {
            String title = a.s("Spike ","麦穗 ") + spike.id();
            String count = spike.spikelets() == null ? a.s("Pending analysis","等待分析") : count(a, spike.spikelets());
            LinearLayout row = detection(a, panel, image, spike.box(), title, count);
            row.addView(a.text("›", 24, GREEN, true));
            row.setContentDescription(title + ", " + count);
            a.feedback(row, 12);
            row.setOnClickListener(v -> a.review.inspectSpike(spike.id()));
        }
    }

    private static String count(MainActivity a, Prediction prediction) {
        int n = prediction.heads.size();
        return n + a.s(n == 1 ? " spikelet" : " spikelets"," 个小穗");
    }

    private static void children(MainActivity a, LinearLayout panel, Bitmap image, SpikeResults.Spike spike) {
        a.gap(panel, 12);
        if (spike.spikelets() == null) {
            panel.addView(a.text(a.s("Pending analysis","等待分析"), 17, GRAY, true));
            return;
        }
        panel.addView(a.text(count(a, spike.spikelets()), 18, INK, true));
        for (Prediction.Head child : spike.spikelets().heads) {
            Rect rect = SpikeRun.bounds(child, spike.box().width(), spike.box().height());
            rect.offset(spike.box().left, spike.box().top);
            String details = rect.width() + " × " + rect.height() + " px";
            if (child.score() != null) details += "   ·   " + a.s("Score ","评分 ")
                    + String.format(Locale.ROOT, "%.0f%%", child.score() * 100);
            detection(a, panel, image, rect, a.s("Spikelet #","小穗 #") + child.idx(), details);
        }
    }

    private static LinearLayout detection(MainActivity a, LinearLayout panel, Bitmap image, Rect box,
                                          String title, String detail) {
        a.gap(panel, 6);
        LinearLayout row = a.row();
        a.round(row, WHITE, 12);
        a.pad(row, 10, 8);
        CropView thumb = new CropView(a, image, box, null, false);
        a.round(thumb, PAPER, 8);
        thumb.setClipToOutline(true);
        row.addView(thumb, a.dp(60), a.dp(56));
        a.gap(row, 12);
        LinearLayout labels = a.column();
        labels.addView(a.text(title, 16, INK, true));
        labels.addView(a.text(detail, 14, GRAY, false));
        a.flex(row, labels);
        panel.addView(row);
        return row;
    }
}
