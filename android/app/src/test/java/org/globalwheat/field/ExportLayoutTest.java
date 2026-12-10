package org.globalwheat.field;

import static org.junit.Assert.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.csv.*;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** Reviewers need to distinguish interrupted analyses from successful zero detections. */
public class ExportLayoutTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void mixedStatesRetainEmptyTablesAndPartialResults() throws Exception {
        Store.Photo incomplete=photo(11,"failed",Parameters.profile());
        Store.Photo waiting=photo(12,"waiting",Parameters.legacyProfile());
        Store.Photo perSpike=photo(13,"waiting",Parameters.spikeWorkflow());
        Store.Photo zero=photo(14,"done",Parameters.defaults(Gateway.SPROUT));
        String structure="{\"model\":\"gwhs-mask2former-structure\",\"objects\":[]}";
        String noSpikes="{\"model\":\"sprout2-instance\",\"objects\":[]}";
        Profile.write(incomplete.result(),structure);
        Profile.write(zero.result(),noSpikes);

        Map<String,String> files=export(Arrays.asList(incomplete,waiting,perSpike,zero));
        assertEquals(structure,files.get("profiles/11/structure.json"));
        assertFalse(files.containsKey("profiles/11/summary.json"));
        assertFalse(files.containsKey("photos/11.json"));
        assertEquals(noSpikes,files.get("photos/14.json"));
        for(String table : Arrays.asList("objects.csv","gwhs_spikelets.csv","spikelets.csv","spikes.csv","spikelet_instances.csv"))
            assertTrue(table,rows(files.get(table)).isEmpty());

        List<CSVRecord> records=rows(files.get("records.csv"));
        assertEquals(4,records.size());
        for(CSVRecord row:records) {
            assertTrue(row.isConsistent());
            assertTrue(files.containsKey(row.get("image_path")));
        }
        assertEquals("",records.get(0).get("instances"));
        assertEquals("",records.get(0).get("raw_result_path"));
        assertEquals("0",records.get(3).get("instances"));
        assertEquals("photos/14.json",records.get(3).get("raw_result_path"));
    }

    @Test public void emptyProjectStillContainsThePlanAndCoreHeaders() throws Exception {
        Map<String,String> files=export(Collections.emptyList());
        assertEquals(new HashSet<>(Arrays.asList("records.csv","objects.csv","field_design.csv")),files.keySet());
        assertTrue(rows(files.get("records.csv")).isEmpty());
        assertTrue(rows(files.get("objects.csv")).isEmpty());
        assertEquals("plot-001",rows(files.get("field_design.csv")).get(0).get("plot_id"));
    }

    private Store.Photo photo(long id,String state,Parameters options) throws IOException {
        return new Store.Photo(id,1,1,temp.newFile(id+".jpg"),12,12,state,"","",0,options.model,options.json(),
                2,"North",0,OriginalLink.NONE,null);
    }

    private static Map<String,String> export(List<Store.Photo> photos) throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        Export.write(data,"Trial",photos,"plot_id,target_images,captured_images\r\nplot-001,2,0\r\n");
        Map<String,String> entries=new HashMap<>();
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(data.toByteArray()))) {
            for(ZipEntry e;(e=zip.getNextEntry())!=null;)
                entries.put(e.getName(),new String(zip.readAllBytes(),StandardCharsets.UTF_8));
        }
        return entries;
    }

    private static List<CSVRecord> rows(String csv) throws IOException {
        if(csv.startsWith("\ufeff")) csv=csv.substring(1);
        CSVFormat format=CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
        try(CSVParser parser=CSVParser.parse(csv,format)) { return parser.getRecords(); }
    }
}
