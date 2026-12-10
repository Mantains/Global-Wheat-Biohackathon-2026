package org.globalwheat.field;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class GwhsProfileTest {
    private static final int W = 10;
    private static final int H = 10;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void pairsByMaskAndPreservesUnmatchedAnchors() throws Exception {
        File base = folder.newFile("ear.jpg");
        int[] a = {0, 1, 10, 11};
        int[] b = {50, 51, 60, 61};
        int[] far = {80, 81, 90, 91};
        write(base, objects(
                head(7, 0, 0, 3, 3, "spikelet_-_side1", 0.9, a),
                head(3, 5, 0, 2, 2, "spikelet_-_terminal", null, b),
                head(4, 1, 2, 2, 2, "peduncle", null, null)),
                objects(
                        head(91, 0, 0, 2, 2, "Bleached-Spikelet", 0.7, a),
                        head(12, 8, 0, 2, 2, "Green-Spikelet", 0.6, far)));

        JSONObject result = GwhsProfile.analyze(base, W, H);
        Assert.assertEquals(2, result.getInt("version"));
        Assert.assertEquals("gwhs-single-ear-v1", result.getString("recipe"));
        Assert.assertEquals(1, result.getInt("peduncles"));
        Assert.assertEquals(0, result.getInt("other_structure"));
        Assert.assertEquals(1, result.getInt("unmatched_symptoms"));

        JSONArray spikelets = result.getJSONArray("spikelets");
        Assert.assertEquals(2, spikelets.length());

        JSONObject first = spikelets.getJSONObject(0);
        Assert.assertEquals(7, first.getInt("idx"));
        Assert.assertEquals("spikelet_-_side1", first.getString("structure"));
        Assert.assertEquals("Bleached-Spikelet", first.getString("symptom"));
        Assert.assertEquals("matched", first.getString("match_status"));
        Assert.assertEquals(91, first.getInt("symptom_idx"));
        Assert.assertEquals(1.0, first.getDouble("mask_iou"), 1e-9);
        Assert.assertEquals(4, first.getInt("area_px"));
        Assert.assertEquals(1.0, first.getDouble("bbox_ratio"), 1e-9);

        JSONObject second = spikelets.getJSONObject(1);
        Assert.assertEquals("unmatched", second.getString("match_status"));
        Assert.assertEquals("Unassigned", second.getString("symptom"));
        Assert.assertTrue(second.isNull("symptom_idx"));
        Assert.assertTrue(second.isNull("symptom_score"));
        Assert.assertTrue(second.isNull("mask_iou"));
        Assert.assertTrue(second.isNull("score"));
    }

    @Test
    public void reciprocalTieIsAmbiguous() throws Exception {
        File base = folder.newFile("tie.jpg");
        int[] mask = {20, 21, 30, 31};
        write(base, objects(head(1, 0, 0, 4, 4, "spikelet_-_side2", 0.9, mask)),
                objects(
                        head(50, 0, 0, 4, 4, "Brown-Spikelet", 0.5, mask),
                        head(60, 2, 2, 4, 4, "Blackened-Spikelet", 0.4, mask)));

        JSONArray spikelets = GwhsProfile.analyze(base, W, H).getJSONArray("spikelets");
        JSONObject only = spikelets.getJSONObject(0);
        Assert.assertEquals("ambiguous", only.getString("match_status"));
        Assert.assertEquals("Unassigned", only.getString("symptom"));
        Assert.assertTrue(only.isNull("mask_iou"));
        Assert.assertEquals(2, GwhsProfile.analyze(base, W, H).getInt("unmatched_symptoms"));
    }

    @Test
    public void twoAnchorsTiedForOneSymptomAreAmbiguous() throws Exception {
        File base = folder.newFile("anchor-tie.jpg");
        int[] mask = {0, 1, 2, 10, 11, 12};
        write(base, objects(
                head(10, 0, 0, 3, 2, "spikelet_-_terminal", 0.9, mask),
                head(11, 0, 0, 3, 2, "spikelet_-_terminal_underdeveloped", 0.8, mask)),
                objects(head(20, 0, 0, 3, 2, "Green-Spikelet", 0.7, mask)));

        JSONArray spikelets = GwhsProfile.analyze(base, W, H).getJSONArray("spikelets");
        for (int i = 0; i < spikelets.length(); i++) {
            Assert.assertEquals("ambiguous", spikelets.getJSONObject(i).getString("match_status"));
            Assert.assertTrue(spikelets.getJSONObject(i).isNull("symptom_idx"));
        }
        Assert.assertEquals(1, GwhsProfile.analyze(base, W, H).getInt("unmatched_symptoms"));
    }

    @Test
    public void matchThresholdIncludesThirtyPercentAndRejectsLowerOverlap() throws Exception {
        File base = folder.newFile("threshold.jpg");
        int[] first = {0,1,2,3,4,5,6,7,8,9};
        int[] second = {10,11,12,13,14,15,16,17,18,19};
        write(base, objects(
                head(1,0,0,1,10,"spikelet_-_side1",0.9,first),
                head(2,1,0,1,10,"spikelet_-_side2",0.9,second)),
                objects(head(10,0,0,1,3,"Green-Spikelet",0.8,new int[]{0,1,2}),
                        head(11,1,0,1,2,"Brown-Spikelet",0.8,new int[]{10,11})));
        JSONArray rows = GwhsProfile.analyze(base,W,H).getJSONArray("spikelets");
        Assert.assertEquals("matched",rows.getJSONObject(0).getString("match_status"));
        Assert.assertEquals(0.30,rows.getJSONObject(0).getDouble("mask_iou"),1e-9);
        Assert.assertEquals("unmatched",rows.getJSONObject(1).getString("match_status"));
    }

    @Test
    public void peduncleIsExcludedFromSpikeletsAndSymptomPairing() throws Exception {
        File base = folder.newFile("peduncle.jpg");
        int[] peduncleMask = {0, 1, 2, 10, 11, 12};
        write(base, objects(
                head(1, 0, 0, 3, 2, "peduncle", 0.9, peduncleMask),
                head(2, 0, 0, 3, 2, "other", 0.5, peduncleMask)),
                objects(head(3, 0, 0, 3, 2, "Green-Spikelet", 0.8, peduncleMask)));

        JSONObject result = GwhsProfile.analyze(base, W, H);
        Assert.assertEquals(1, result.getInt("peduncles"));
        Assert.assertEquals(1, result.getInt("other_structure"));
        Assert.assertEquals(0, result.getJSONArray("spikelets").length());
        Assert.assertEquals(1, result.getInt("unmatched_symptoms"));
        JSONObject raw=GwhsProfile.savedStructure(base,1);
        Assert.assertEquals("peduncle",raw.getString("category"));
        Assert.assertEquals(0.9,raw.getDouble("score"),1e-9);
        Assert.assertEquals(6,CropData.mask(raw,W,H).cardinality());
        Assert.assertNull(GwhsProfile.savedStructure(base,3)); // Symptom IDs belong to a different layer.

    }

    @Test
    public void zeroDetections() throws Exception {
        File base = folder.newFile("empty.jpg");
        write(base, objects(), objects());

        JSONObject result = GwhsProfile.analyze(base, W, H);
        Assert.assertEquals(0, result.getJSONArray("spikelets").length());
        Assert.assertEquals(0, result.getInt("peduncles"));
        Assert.assertEquals(0, result.getInt("other_structure"));
        Assert.assertEquals(0, result.getInt("unmatched_symptoms"));
        Assert.assertEquals("gwhs-single-ear-v1", result.getString("recipe"));
    }

    @Test
    public void symptomFileUsesFixedSuffix() {
        Assert.assertEquals(new File("/tmp/photo.jpg.gwhs-symptom.json"),
                GwhsProfile.symptomFile(new File("/tmp/photo.jpg")));
    }

    @Test
    public void savedRecipesResumeAndExportTheirOwnData() throws Exception {
        Parameters recipe=Parameters.gwhsProfile(0.65,0.42);
        Parameters restored=Parameters.read(recipe.model,recipe.json());
        Assert.assertTrue(restored.full && restored.gwhs());
        Assert.assertEquals("confidence_threshold=0.65",restored.gwhsPass(GwhsProfile.STRUCTURE).query());
        Assert.assertEquals("confidence_threshold=0.42",restored.gwhsPass(GwhsProfile.SYMPTOM).query());
        Assert.assertFalse(Parameters.defaults(GwhsProfile.STRUCTURE).full);
        Assert.assertFalse(Parameters.read(Gateway.SPROUT,"{\"full_profile\":true}").gwhs());
        Assert.assertTrue(Parameters.read(Gateway.SPROUT,"{\"full_profile\":true}").full);
        Assert.assertThrows(IllegalArgumentException.class,()->Parameters.gwhsProfile(0.5,1.1));

        File image=folder.newFile("example.jpg");
        Store.Photo p=new Store.Photo(8,1,0,image,W,H,"done","","",1,restored.model,restored.json(),
                1,"Synthetic",0,OriginalLink.NONE,null);
        File first=p.result(), second=GwhsProfile.symptomFile(first);
        int[] pixels={0,1,10,11};
        String structure=root(GwhsProfile.STRUCTURE,objects(head(7,0,0,2,2,"spikelet_-_terminal",0.9,pixels)));
        String symptom=root(GwhsProfile.SYMPTOM,objects(head(81,0,0,2,2,"Brown-Spikelet",0.7,pixels)));
        Profile.completePass(GwhsProfile.STRUCTURE,first,W,H,()->structure);
        Assert.assertThrows(IOException.class, ()->Profile.completePass(GwhsProfile.SYMPTOM,second,W,H,
                ()->{throw new IOException("interrupted");}));
        Profile.completePass(GwhsProfile.STRUCTURE,first,W,H,()->{throw new AssertionError("repeated structure");});
        Profile.completePass(GwhsProfile.SYMPTOM,second,W,H,()->symptom);
        Profile.write(Profile.summary(first),GwhsProfile.analyze(first,W,H).toString());
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        Export.write(bytes,"Synthetic",java.util.Collections.singletonList(p));
        java.util.Map<String,String> files=new java.util.HashMap<>();
        try(java.util.zip.ZipInputStream in=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
            for(java.util.zip.ZipEntry e;(e=in.getNextEntry())!=null;)files.put(e.getName(),new String(in.readAllBytes(),StandardCharsets.UTF_8));
        }
        Assert.assertEquals(structure,files.get("profiles/8/structure.json"));
        Assert.assertEquals(symptom,files.get("profiles/8/symptom.json"));
        Assert.assertTrue(files.get("gwhs_spikelets.csv").contains("8,7,\"spikelet_-_terminal\",0.9,81,\"Brown-Spikelet\",0.7,\"matched\",1,4"));
        Assert.assertFalse(files.containsKey("spikelets.csv"));
    }

    private static File write(File base, JSONArray structure, JSONArray symptom) throws Exception {
        Files.write(base.toPath(), root(GwhsProfile.STRUCTURE, structure)
                .getBytes(StandardCharsets.UTF_8));
        Files.write(GwhsProfile.symptomFile(base).toPath(),
                root(GwhsProfile.SYMPTOM, symptom).getBytes(StandardCharsets.UTF_8));
        return base;
    }

    private static String root(String model, JSONArray objects) throws Exception {
        return new JSONObject().put("model", model).put("objects", objects).toString();
    }

    private static JSONArray objects(JSONObject... objects) {
        JSONArray array = new JSONArray();
        for (JSONObject object : objects) array.put(object);
        return array;
    }

    private static JSONObject head(int idx, double x, double y, double w, double h,
            String category, Double score, int[] foreground) throws Exception {
        JSONObject head = new JSONObject()
                .put("idx", idx)
                .put("bbox", new JSONArray().put(x).put(y).put(w).put(h))
                .put("category", category)
                .put("score", score == null ? JSONObject.NULL : score);
        if (foreground != null) {
            head.put("rle", new JSONObject()
                    .put("size", new JSONArray().put(H).put(W))
                    .put("counts", encode(foreground)));
        }
        return head;
    }

    /** Canonical COCO compressed RLE counts for a flat column-major mask. */
    private static String encode(int[] foreground) {
        Arrays.sort(foreground);
        List<Integer> runs = new ArrayList<>();
        int position = 0;
        int next = 0;
        boolean foregroundRun = false;
        while (position < W * H) {
            int start = position;
            if (foregroundRun) {
                while (next < foreground.length && foreground[next] == position) {
                    position++;
                    next++;
                }
            } else {
                position = next < foreground.length ? foreground[next] : W * H;
            }
            runs.add(position - start);
            foregroundRun = !foregroundRun;
        }

        StringBuilder encoded = new StringBuilder();
        for (int i = 0; i < runs.size(); i++) {
            int value = runs.get(i);
            if (i > 2) value -= runs.get(i - 2);
            boolean more = true;
            while (more) {
                int c = value & 0x1f;
                value >>= 5;
                if (value == 0 && (c & 0x10) == 0) {
                    more = false;
                } else if (value == -1 && (c & 0x10) != 0) {
                    more = false;
                } else {
                    c |= 0x20;
                }
                encoded.append((char) (c + 48));
            }
        }
        return encoded.toString();
    }
}
