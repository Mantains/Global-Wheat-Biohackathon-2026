package org.globalwheat.field;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;
import static org.junit.Assert.*;

public class CaptureTraceTest {
    @Test public void readableFilenameFitsMultilingualFilesystems() {
        String project="示例试验".repeat(35);
        String stem=TraceIds.imageStem(project,"Trial / 01","../../ Plot?1",Long.MAX_VALUE);
        assertFalse(stem.contains("/"));
        assertTrue(stem.endsWith("_#"+Long.MAX_VALUE));
        assertTrue((stem+"_run-1234567890123456789.jpg").getBytes(StandardCharsets.UTF_8).length<=255);
        assertNotEquals(TraceIds.plotUid("p/a","b","c"),TraceIds.plotUid("p","a/b","c"));
        assertNotEquals(TraceIds.plotUid("%2F","b","c"),TraceIds.plotUid("/","b","c"));
    }

    @Test public void legacyStudyIdsAreShortenedOnlyInTheLabelAndFilename() {
        String uuid="26b41b36-9d8b-43d8-b1e7-aa260b298388";
        CaptureTrace trace=CaptureTrace.legacy(uuid,"First-project-ab12cd34-1","Session-1-ef56ab78-9","","").numbered(3);
        assertEquals("First-project-Session-1-#3",trace.displayLabel());
        assertEquals("WheatField_First-project_Session-1_unassigned_#3",trace.imageStem());
        assertEquals("First-project-ab12cd34-1",CaptureTrace.read(trace.pack()).projectId());
        assertEquals(uuid,trace.imageId());
        assertEquals("experiment-session-plot",TraceIds.displayLabel(uuid,uuid,uuid,0));
        assertEquals("EXP-20261210-Site-20240101-2-Plot-aabbccdd-#3",
                TraceIds.displayLabel("EXP-20261210","Site-20240101-2","Plot-aabbccdd",3));
        assertEquals("New-study",TraceIds.suggest("New study"));
        String privateName=TraceIds.pendingStem("First-project-ab12cd34-1","Session-1","P1",uuid)+".jpg";
        assertEquals("WheatField_First-project_Session-1_P1_uncatalogued.jpg",TraceIds.unfiledAlbumName(privateName));
        assertEquals("WheatField_uncatalogued.jpg",TraceIds.unfiledAlbumName("WheatField_old_"+uuid+".jpg"));
    }

    @Test public void albumNameCollisionsPreserveThePreviousPhoto() throws Exception {
        Path directory=Files.createTempDirectory("wheatfield-album");
        Path first=directory.resolve("WheatField_E_S_P_#1.jpg");
        Path next=directory.resolve("WheatField_E_S_P_#1-2.jpg");
        Path staged=directory.resolve("staged");
        try {
            Files.write(first,new byte[]{1,2});
            Files.write(staged,new byte[]{3,4});
            assertEquals(next.toFile(),OriginalAlbum.moveToAvailableName(staged.toFile(),directory.toFile(),first.getFileName().toString()));
            assertArrayEquals(new byte[]{1,2},Files.readAllBytes(first));
            assertArrayEquals(new byte[]{3,4},Files.readAllBytes(next));
        } finally {
            Files.deleteIfExists(staged);
            Files.deleteIfExists(next);
            Files.deleteIfExists(first);
            Files.deleteIfExists(directory);
        }
    }

    @Test public void aMissingFixStaysMissingAtAPlotWithAReferencePosition() {
        FieldSite known=new FieldSite(0,0);
        CaptureTrace trace=new CaptureTrace("image","project","session","plot",known,null,null,null,
                CaptureMetadata.unknown(),"at_capture","Curled leaf",1);
        assertEquals(trace,CaptureTrace.read(trace.pack()));
        assertEquals("project-session-plot-#1",trace.displayLabel());
        assertEquals("project-session-#1",TraceIds.displayLabel("project","session","",1));
        assertEquals(known,trace.site());
        assertEquals("project",trace.siteLevel());
        assertNull(trace.metadata().latitude());
        assertThrows(IllegalArgumentException.class,()->FieldSite.parse("35",""));
        assertThrows(IllegalArgumentException.class,()->FieldSite.parse("NaN","100"));
        assertNull(FieldSite.fromPlot("{\"latitude\":\"incomplete historical value\"}"));
    }
}
