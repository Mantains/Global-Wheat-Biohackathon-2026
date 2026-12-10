package org.globalwheat.field;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import static org.globalwheat.field.Profile.Pass;

public class ProfileTest {
    File photo,base;
    @Before public void init()throws IOException {
        photo=File.createTempFile("ear",".jpg");base=new File(photo+".json");
    }
    @After public void cleanup(){Profile.remove(base);photo.delete();}
    private String response(Pass pass)throws JSONException {
        JSONArray objects=new JSONArray();
        // One four-pixel spikelet, covered by 3 stressed and 2 underdeveloped pixels.
        if(pass==Pass.SPIKELETS || pass==Pass.HEALTH || pass==Pass.DEVELOPMENT) {
            String counts=pass==Pass.SPIKELETS?"04":pass==Pass.HEALTH?"031":"022";
            JSONObject obj=new JSONObject().put("idx",5).put("bbox",new JSONArray("[0,0,2,2]"))
                .put("category",pass.classes[pass==Pass.HEALTH?1:0])
                .put("rle",new JSONObject().put("size",new JSONArray("[2,2]")).put("counts",counts));
            objects.put(obj);
        }
        return new JSONObject().put("model",pass.model()).put("objects",objects).toString();
    }
    private JSONObject simulate()throws Exception {
        for(Pass p:Pass.values())Profile.write(p.file(base),response(p));
        return Profile.analyze(base,2,2);
    }
    @Test public void strictMajorityAndMissingLabels()throws Exception {
        JSONObject row=simulate().getJSONArray("spikelets").getJSONObject(0);
        assertEquals(5,row.getInt("idx"));
        assertEquals(4,row.getInt("area_px"));
        assertEquals("stressed wheat spikelet",row.getString("health"));
        assertEquals(.75,row.getJSONObject("health_coverage").getDouble("stressed wheat spikelet"),0);
        assertEquals(Profile.UNKNOWN,row.getString("development"));
        assertEquals(Profile.UNKNOWN,row.getString("symptoms"));
        assertFalse(row.has("terminal"));
    }
    @Test public void aggregateIncludesZeroAndUnknown()throws Exception {
        Distribution group=new Distribution();
        group.add(simulate());group.add(simulate());
        group.add(new JSONObject().put("spikelets",new JSONArray()));
        assertEquals(3,group.perPhoto.size());
        assertEquals(2,group.stressed);
        assertEquals(2,group.unassigned);
        assertEquals(Integer.valueOf(2),group.counts.get(Pass.DEVELOPMENT).get(Profile.UNKNOWN));
        assertEquals(Integer.valueOf(1),Distribution.histogram(group.perPhoto).get("0"));
        assertEquals(Integer.valueOf(2),Distribution.histogram(group.areas).get("4"));
    }
    @Test public void failedPassResumesWithoutRepeatingCompletedRequests()throws Exception {
        AtomicInteger calls=new AtomicInteger();
        String success=response(Pass.SPIKELETS);
        Profile.Request request=pass->{calls.incrementAndGet();return success;};
        Profile.completePass(Pass.SPIKELETS,base,2,2,request);
        assertThrows(IOException.class,()->Profile.completePass(Pass.HEALTH,base,2,2,p->{throw new IOException();}));
        assertFalse(Pass.HEALTH.file(base).exists());
        Profile.completePass(Pass.SPIKELETS,base,2,2,request);
        assertEquals(1,calls.get());
        String next=response(Pass.HEALTH);
        Profile.completePass(Pass.HEALTH,base,2,2,p->next);
        assertEquals(next,Profile.read(Pass.HEALTH.file(base)));
    }
    @Test public void profileExportContainsEachRawMaskAndCoverage()throws Exception {
        Profile.write(Profile.summary(base),simulate().toString());
        Parameters options=Parameters.legacyProfile();
        Store.Photo p=new Store.Photo(4,1,1,photo,2,2,"done","","",1,options.model,options.json(),1,"Session 1",0,OriginalLink.NONE,null);
        assertTrue(p.full());
        assertFalse(options.query().contains("full_profile"));
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        Export.write(out,"example",Collections.singletonList(p));
        Map<String,String> contents=new HashMap<>();
        try(ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            for(ZipEntry e;(e=zip.getNextEntry())!=null;)contents.put(e.getName(),new String(zip.readAllBytes()));
        }
        for(Pass pass:Pass.values())assertEquals(response(pass),contents.get("profiles/4/"+pass.id()+".json"));
        assertTrue(contents.containsKey("profiles/4/summary.json"));
        String[] csv=contents.get("spikelets.csv").split("\r\n");
        String[] values=csv[1].split(",",-1);
        assertEquals(csv[0].split(",").length,values.length);
        assertEquals("stressed wheat spikelet",values[9]);
        assertEquals(0,Double.parseDouble(values[10]),0);
        assertEquals(.75,Double.parseDouble(values[11]),0);
    }
}
