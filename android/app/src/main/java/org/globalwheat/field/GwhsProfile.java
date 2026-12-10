package org.globalwheat.field;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Conservative local pairing of structure spikelets with symptom detections.
 *
 * <p>Detections are never paired by index, order, centroid or bounding box alone. A pair is
 * accepted only when both detections select each other as their unique best mask overlap and that
 * overlap is at least {@link #MATCH_IOU}. Ties are reported as ambiguous and a symptom can be used
 * by at most one spikelet.</p>
 */
final class GwhsProfile {
    static final String STRUCTURE = "gwhs-mask2former-structure";
    static final String SYMPTOM = "gwhs-mask2former-symptom";
    static final String RECIPE = "gwhs-single-ear-v1";
    static final String UNASSIGNED = "Unassigned";
    static final double MATCH_IOU = 0.3;

    private static final String PEDUNCLE = "peduncle";
    private static final double EPSILON = 1e-12;
    private static final int[] NO_RANGES = new int[0];
    private static final Set<String> SPIKE_LABELS = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(
                    "spikelet_-_side1",
                    "spikelet_-_side2",
                    "spikelet_-_terminal",
                    "spikelet_-_terminal_underdeveloped",
                    "spikelet _-_underdeveloped_side1",
                    "spikelet _-_underdeveloped_side2")));

    private GwhsProfile() {
    }

    static JSONObject savedStructure(File base,int id) throws IOException,JSONException {
        JSONArray objects=new JSONObject(Profile.read(base)).getJSONArray("objects");
        return CropData.byId(objects).get(id);
    }

    static File symptomFile(File base) {
        return new File(base + ".gwhs-symptom.json");
    }

    static JSONObject analyze(File base, int w, int h) throws IOException, JSONException {
        if (w <= 0 || h <= 0) throw new JSONException("Invalid image dimensions");

        String structureRaw = Profile.read(base);
        JSONObject structureRoot = new JSONObject(structureRaw);
        Prediction structure = new Prediction(structureRaw, w, h);
        if (!STRUCTURE.equals(structure.model)) {
            throw new JSONException("Unexpected structure model: " + structure.model);
        }
        JSONArray structureObjects = structureRoot.getJSONArray("objects");

        String symptomRaw = Profile.read(symptomFile(base));
        JSONObject symptomRoot = new JSONObject(symptomRaw);
        Prediction symptoms = new Prediction(symptomRaw, w, h);
        if (!SYMPTOM.equals(symptoms.model)) {
            throw new JSONException("Unexpected symptom model: " + symptoms.model);
        }
        JSONArray symptomObjects = symptomRoot.getJSONArray("objects");

        List<Anchor> anchors = new ArrayList<>();
        int peduncles = 0;
        int otherStructure = 0;
        for (int i = 0; i < structure.heads.size(); i++) {
            Prediction.Head head = structure.heads.get(i);
            String category = structureObjects.getJSONObject(i).getString("category");
            if (SPIKE_LABELS.contains(category)) {
                int[] ranges = ranges(head.mask(), w, h);
                anchors.add(new Anchor(head, category, ranges, area(ranges)));
            } else if (PEDUNCLE.equals(category)) {
                peduncles++;
            } else {
                otherStructure++;
            }
        }

        List<Symptom> symptomData = new ArrayList<>(symptoms.heads.size());
        for (int i = 0; i < symptoms.heads.size(); i++) {
            Prediction.Head head = symptoms.heads.get(i);
            String category = symptomObjects.getJSONObject(i).getString("category");
            Symptom symptom = new Symptom(head, category);
            symptomData.add(symptom);

            if (anchors.isEmpty()) continue;
            int[] ranges = ranges(head.mask(), w, h);
            long symptomArea = area(ranges);
            for (int a = 0; a < anchors.size(); a++) {
                Anchor anchor = anchors.get(a);
                double iou = iou(ranges, symptomArea, anchor.ranges, anchor.area);
                if (iou > symptom.bestIou + EPSILON) {
                    symptom.bestIou = iou;
                    symptom.bestAnchors.clear();
                    symptom.bestAnchors.add(a);
                } else if (Math.abs(iou - symptom.bestIou) <= EPSILON) {
                    symptom.bestAnchors.add(a);
                }

                if (iou > anchor.bestIou + EPSILON) {
                    anchor.bestIou = iou;
                    anchor.bestSymptoms.clear();
                    anchor.bestSymptoms.add(i);
                } else if (Math.abs(iou - anchor.bestIou) <= EPSILON) {
                    anchor.bestSymptoms.add(i);
                }
            }
        }

        int paired = 0;
        for (int a = 0; a < anchors.size(); a++) {
            Anchor anchor = anchors.get(a);
            if (anchor.bestIou + EPSILON < MATCH_IOU) {
                anchor.status = "unmatched";
                continue;
            }
            if (anchor.bestSymptoms.size() != 1) {
                anchor.status = "ambiguous";
                continue;
            }
            int symptomIndex = anchor.bestSymptoms.get(0);
            Symptom symptom = symptomData.get(symptomIndex);
            if (symptom.bestAnchors.size() == 1
                    && symptom.bestAnchors.get(0) == a
                    && symptom.bestIou + EPSILON >= MATCH_IOU) {
                anchor.status = "matched";
                anchor.symptom = symptom;
                paired++;
            } else {
                anchor.status = "ambiguous";
            }
        }

        JSONArray spikelets = new JSONArray();
        for (Anchor anchor : anchors) spikelets.put(anchor.toJson());

        JSONObject thresholds = new JSONObject().put("mask_iou", MATCH_IOU);
        return new JSONObject()
                .put("width", w).put("height", h)
                .put("version", 2)
                .put("recipe", RECIPE)
                .put("structure_model", STRUCTURE).put("symptom_model", SYMPTOM)
                .put("spikelets", spikelets)
                .put("peduncles", peduncles)
                .put("other_structure", otherStructure)
                .put("unmatched_symptoms", symptomData.size() - paired)
                .put("thresholds", thresholds)
                .put("rule", "conservative reciprocal unique best mask IoU >= 0.3; "
                        + "ties are ambiguous and each symptom is used at most once");
    }

    private static int[] ranges(String counts, int w, int h) {
        if (counts == null) return NO_RANGES;
        BitSet bits = Prediction.maskBits(counts, w, h);
        if (bits.isEmpty()) return NO_RANGES;
        int[] ranges = new int[16];
        int size = 0;
        int start = bits.nextSetBit(0);
        while (start >= 0) {
            int end = bits.nextClearBit(start);
            if (size + 2 > ranges.length) {
                ranges = Arrays.copyOf(ranges, ranges.length * 2);
            }
            ranges[size++] = start;
            ranges[size++] = end;
            start = bits.nextSetBit(end);
        }
        return size == ranges.length ? ranges : Arrays.copyOf(ranges, size);
    }

    private static long area(int[] ranges) {
        long area = 0;
        for (int i = 0; i < ranges.length; i += 2) area += ranges[i + 1] - ranges[i];
        return area;
    }

    private static double iou(int[] left, long leftArea, int[] right, long rightArea) {
        if (leftArea == 0 || rightArea == 0) return 0;
        long intersection = intersection(left, right);
        long union = leftArea + rightArea - intersection;
        return union == 0 ? 0 : (double) intersection / union;
    }

    private static long intersection(int[] left, int[] right) {
        int i = 0;
        int j = 0;
        long total = 0;
        while (i < left.length && j < right.length) {
            int start = Math.max(left[i], right[j]);
            int end = Math.min(left[i + 1], right[j + 1]);
            if (end > start) total += end - start;
            if (left[i + 1] < right[j + 1]) {
                i += 2;
            } else if (right[j + 1] < left[i + 1]) {
                j += 2;
            } else {
                i += 2;
                j += 2;
            }
        }
        return total;
    }

    private static final class Anchor {
        final Prediction.Head head;
        final String structure;
        final int[] ranges;
        final long area;
        final List<Integer> bestSymptoms = new ArrayList<>();
        double bestIou = -1;
        String status;
        Symptom symptom;

        Anchor(Prediction.Head head, String structure, int[] ranges, long area) {
            this.head = head;
            this.structure = structure;
            this.ranges = ranges;
            this.area = area;
        }

        JSONObject toJson() throws JSONException {
            JSONObject json = new JSONObject()
                    .put("idx", head.idx())
                    .put("bbox", new JSONArray().put(head.x()).put(head.y())
                            .put(head.w()).put(head.h()))
                    .put("area_px", area)
                    .put("score", head.score() == null ? JSONObject.NULL : head.score())
                    .put("structure", structure)
                    .put("symptom", symptom == null ? UNASSIGNED : symptom.category)
                    .put("match_status", status)
                    .put("symptom_idx", symptom == null ? JSONObject.NULL : symptom.head.idx())
                    .put("symptom_score", symptom == null || symptom.head.score() == null
                            ? JSONObject.NULL : symptom.head.score())
                    .put("mask_iou", symptom == null ? JSONObject.NULL : bestIou);
            if (head.h() > 0) json.put("bbox_ratio", head.w() / head.h());
            return json;
        }
    }

    private static final class Symptom {
        final Prediction.Head head;
        final String category;
        final List<Integer> bestAnchors = new ArrayList<>();
        double bestIou = -1;

        Symptom(Prediction.Head head, String category) {
            this.head = head;
            this.category = category;
        }
    }
}
