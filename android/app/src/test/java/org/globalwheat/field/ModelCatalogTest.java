package org.globalwheat.field;

import org.json.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ModelCatalogTest {
    @Test public void reviewedIdsRoundTripAndCannotChangeTheDestination() throws Exception {
        assertEquals(17, ModelCatalog.all().size());
        int standard = 0;
        for (ModelCatalog.Spec spec : ModelCatalog.all()) {
            if (spec.standard()) standard++;
            Parameters request = Parameters.defaults(spec.id());
            if (request.needsInput()) request = Parameters.read(spec.id(),
                    "{\"prompt\":\"describe the image\",\"boxes\":[[1,2,3,4,1]]}");
            String address = Gateway.endpoint(request).toString();
            assertTrue(address.startsWith("https://api.global-wheat.com/models/" + spec.id() + "/predict/upload"));
            assertEquals(request.query(), Parameters.read(spec.id(), request.json()).query());
        }
        assertEquals(3, standard);
        assertThrows(IllegalArgumentException.class, () -> Parameters.defaults("https://example.com"));
        assertEquals("", Parameters.read("gwfss-segformer-b4","{\"prompt\":\"ignored\"}").query());
    }

    @Test public void gwhsHeadsUseOnlyTheirConfidenceThreshold() throws Exception {
        for (String id : List.of("gwhs-mask2former-structure", "gwhs-mask2former-symptom")) {
            Parameters defaults = Parameters.defaults(id);
            assertTrue(defaults.spec().instances());
            assertFalse(defaults.needsInput());
            assertEquals("https://api.global-wheat.com/models/" + id + "/predict/upload?confidence_threshold=0.5",
                    Gateway.endpoint(defaults).toString());
            assertEquals("confidence_threshold=0.7", Parameters.read(id,
                    "{\"prompt\":\"ignored\",\"confidence_threshold\":0.7}").query());
            assertThrows(IllegalArgumentException.class, () -> Parameters.read(id,"{\"confidence_threshold\":1.1}"));
        }
    }

    @Test public void limitsAndScopedParameters() {
        assertEquals("confidence_threshold=0.25&imgsz=1280", Parameters.defaults("yolo26-ultralytics").query());
        assertEquals("side=384", Parameters.defaults("dinov3-vith16plus").query());
        assertThrows(IllegalArgumentException.class, () -> Parameters.read("dinov3-vith16plus","{\"side\":768}"));
        assertThrows(IllegalArgumentException.class, () -> Parameters.read("nano-banana-pro","{\"image_size\":\"2K\"}"));
        assertThrows(IllegalArgumentException.class, () -> Parameters.read("sprout2-semantic","{\"prompt\":\"a,,b\"}"));
        assertThrows(IllegalArgumentException.class, () -> Parameters.defaults("nano-banana-2").query());
        assertEquals("prompt=what%3F&mode=text", Parameters.read("internvl-u","{\"prompt\":\"what?\"}").query());
    }

    @Test public void exemplarsAreRequiredAndScalePerPhoto() {
        Parameters draft = Parameters.defaults("tasselnetv4");
        assertTrue(draft.needsInput());
        assertThrows(IllegalArgumentException.class, draft::query);
        assertThrows(IllegalArgumentException.class, () -> draft.withBoxes("[[1,2,3,4,0]]"));
        Parameters ready = draft.withBoxes("[[1,2,3,4,1]]");
        assertEquals("[[2,4,6,8,1]]", ImageGeometry.remap(ready, 10, 10, 20, 20).boxes);
    }

    @Test public void answersAreNotZeroDetections() throws Exception {
        assertTrue(ResultSummary.describe("tasselnetv4", new JSONObject("{\"count\":2.75}"), false).contains("2.75"));
        assertTrue(ResultSummary.describe("dinov3-vitl16", new JSONObject("{\"features\":{\"size\":[6,8],\"dim\":1024}}"), false).contains("1024D"));
        assertEquals("example", ResultSummary.describe("internvl-u", new JSONObject("{\"answer\":\"example\"}"), false));
        assertThrows(JSONException.class, () -> ResultSummary.describe("tasselnetv4", new JSONObject(), false));
    }
}
