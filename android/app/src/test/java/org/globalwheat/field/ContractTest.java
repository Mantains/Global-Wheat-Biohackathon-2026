package org.globalwheat.field;

import static org.junit.Assert.*;
import org.junit.*;
import org.json.JSONException;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.util.zip.*;

public class ContractTest {
    @Test public void columnMajorWithNegativeDelta() {
        // Runs [1, 3, 2, 1, 5] on a 4 by 3 grid. 1 - 3 = -2 is encoded as 'N'.
        int[] pixels=new int[12];
        Prediction.decode("132N3",4,3,pixels,1);
        assertArrayEquals(new int[]{0,1,1,0,1,0,0,0,1,0,0,0},pixels);
    }
    @Test public void multibyteAndInvalidMasks() {
        Prediction.decode("P2",8,8,null,0);
        for(String bad:new String[]{"","1","P","O","Z9","P2X"}) {
            assertThrows(IllegalArgumentException.class,()->Prediction.decode(bad,8,8,null,0));
        }
    }
    @Test public void emptyAndMissingLayers() throws Exception {
        assertEquals(0,new Prediction("{\"model\":\"m\",\"objects\":[]}",2,3).heads.size());
        Prediction.Head head=new Prediction("{\"model\":\"m\",\"objects\":[{\"idx\":1,\"bbox\":[1,2,3,4]}]}",10,10).heads.get(0);
        assertEquals(3f,head.w(),0);
        assertNull(head.score());
        assertNull(head.mask());
    }
    static final String JSON="{\"model\":\"sprout2-instance\",\"objects\":[{\"idx\":0,\"bbox\":[1,0,2,3],"+
            "\"category\":\"spikelet _-_underdeveloped_side1\",\"score\":0.97,\"area\":4,\"rle\":{\"size\":[3,4],\"counts\":\"132N3\"}}]}";
    @Test public void shapeAndScore() throws Exception {
        assertThrows(JSONException.class,()->new Prediction(JSON,3,4));
        assertEquals(0.97,new Prediction(JSON,4,3).heads.get(0).score(),0);
    }
    @Test public void fixedDestinations() throws Exception {
        assertEquals("https://api.global-wheat.com/models/sprout2-instance/predict/upload?prompt=wheat%20head",
                     Gateway.endpoint(Gateway.SPROUT).toString());
        assertThrows(IllegalArgumentException.class,()->Gateway.endpoint("../"));
        assertTrue(new Gateway.Failure(429).transientError());
        assertFalse(new Gateway.Failure(401).transientError());
    }
    @Test public void zipPreservesRawAndEscapesCsv() throws Exception {
        File jpg=File.createTempFile("wheat",".jpg");
        Store.Photo p=new Store.Photo(21,8,0,jpg,4,3,"done","","=a,\"b\"",1,Gateway.SPROUT,"{}",3,"Plot A",1000,
                new OriginalLink("content://private/example", "private-fingerprint"), ImageSettings.HIGH);
        Files.write(p.result().toPath(),JSON.getBytes());
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try {
            Export.write(out,"test",List.of(p));
            Map<String,String> entries=new HashMap<>();
            ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(out.toByteArray()));
            for(ZipEntry e;(e=in.getNextEntry())!=null;)entries.put(e.getName(),new String(in.readAllBytes()));
            assertEquals(5,entries.size());
            assertTrue(entries.containsKey("manifest.json"));
            assertTrue(entries.get("records.csv").split("\r\n", 2)[0].contains("capture_id"));
            assertTrue(entries.get("records.csv").contains(",high,3072,93"));
            assertFalse(entries.get("records.csv").contains("content://private"));
            assertFalse(entries.get("records.csv").contains("private-fingerprint"));
            assertEquals(JSON,entries.get("photos/21.json"));
            assertTrue(entries.get("records.csv").contains("\"'=a,\"\"b\"\"\""));
            assertTrue(entries.get("records.csv").contains(",3,\"Plot A\",1970-01-01T00:00:01Z"));
            assertTrue(entries.get("objects.csv").contains("21,0,1.0,0.0,2.0,3.0,0.97,4.0,\"spikelet _-_underdeveloped_side1\""));
        } finally { jpg.delete();p.result().delete(); }
    }
}
