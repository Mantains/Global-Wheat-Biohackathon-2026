package org.globalwheat.field;

import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class CaptureTraceTest {
    @Test public void stableFilenameFitsMultilingualFilesystemsAndPreservesTheImageId() {
        String project="示例试验".repeat(35);
        String id="26b41b36-9d8b-43d8-b1e7-aa260b298388";
        String stem=TraceIds.imageStem(project,"Trial / 01","../../ Plot?1",id,Long.MAX_VALUE);
        assertFalse(stem.contains("/"));
        assertTrue(stem.endsWith(id));
        assertTrue((stem+"_run-1234567890123456789.jpg").getBytes(StandardCharsets.UTF_8).length<=255);
        assertNotEquals(TraceIds.plotUid("p/a","b","c"),TraceIds.plotUid("p","a/b","c"));
        assertNotEquals(TraceIds.plotUid("%2F","b","c"),TraceIds.plotUid("/","b","c"));
    }

    @Test public void aMissingFixStaysMissingAtAPlotWithAReferencePosition() {
        FieldSite known=new FieldSite(0,0);
        CaptureTrace trace=new CaptureTrace("image","project","session","plot",known,null,null,null,
                CaptureMetadata.unknown(),"at_capture","Curled leaf",1);
        assertEquals(trace,CaptureTrace.read(trace.pack()));
        assertEquals("project-session-plot-#1",trace.displayLabel());
        assertEquals("project-session-#1",TraceIds.displayLabel("project","session","",1,"image"));
        assertEquals(known,trace.site());
        assertEquals("project",trace.siteLevel());
        assertNull(trace.metadata().latitude());
        assertThrows(IllegalArgumentException.class,()->FieldSite.parse("35",""));
        assertThrows(IllegalArgumentException.class,()->FieldSite.parse("NaN","100"));
        assertNull(FieldSite.fromPlot("{\"latitude\":\"incomplete historical value\"}"));
    }
}
