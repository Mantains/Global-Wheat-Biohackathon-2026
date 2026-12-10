package org.globalwheat.field;

import android.graphics.Rect;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** A saved parent response fixes the identity and crop of each spike for the lifetime of a run. */
final class SpikeResults {
    record Spike(int id, Prediction.Head head, Rect box, Prediction spikelets) {}
    static List<Spike> read(Store.Photo photo) throws Exception {
        Prediction parent = new Prediction(Profile.read(photo.result()),photo.w(),photo.h());
        List<Spike> spikes = new ArrayList<>();
        for (Prediction.Head head : parent.heads) {
            int id = spikes.size()+1;
            Rect box = SpikeRun.bounds(head,photo.w(),photo.h());
            File child = SpikeRun.child(photo.result(),id);
            Prediction result = child.isFile() ? new Prediction(Profile.read(child),box.width(),box.height()) : null;
            spikes.add(new Spike(id,head,box,result));
        }
        return spikes;
    }
}
