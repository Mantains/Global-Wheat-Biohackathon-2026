package org.globalwheat.field;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.zip.*;
import org.json.*;

final class Export {
    static String csv(String text) {
        if (text.trim().matches("(?s)^[=+@-].*") || text.startsWith("\t") || text.startsWith("\r"))
            text = "'" + text;
        return "\"" + text.replace("\"","\"\"") + "\"";
    }
    static void write(OutputStream stream, String project, List<Store.Photo> photos) throws Exception {
        StringBuilder rows = new StringBuilder("\ufeffproject,id,added_utc,note,model,state,width,height,instances,error,target,parameters_json,session_id,session,analyzed_utc,processing_mode,max_long_edge,jpeg_quality,estimated_count\r\n");
        StringBuilder items = new StringBuilder("photo_id,idx,x,y,width,height,score,area_px\r\n");
        StringBuilder traits=new StringBuilder(Profile.csvHeader());
        boolean profiles=false;
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(stream))) {
            for (Store.Photo p : photos) {
                String name = "photos/" + p.id();
                rows.append(csv(project)).append(',').append(p.id()).append(',').append(Instant.ofEpochMilli(p.stamp()))
                    .append(',').append(csv(p.note())).append(',').append(p.model()).append(',').append(p.state())
                    .append(',').append(p.w()).append(',').append(p.h()).append(',').append(p.done() && p.options().spec().instances()?String.valueOf(p.heads()):"")
                    .append(',').append(csv(p.error())).append(',').append(csv(p.options().group())).append(',').append(csv(p.options().json()))
                    .append(',').append(p.session()).append(',').append(csv(p.sessionName())).append(',')
                    .append(p.analyzed()>0?Instant.ofEpochMilli(p.analyzed()).toString():"");
            ImageSettings settings = p.processing();
            if (settings == null) rows.append(",legacy,,");
            else rows.append(settings.fast() ? ",fast," : ",high,")
                    .append(settings.longEdge()).append(',').append(settings.quality());
            rows.append(',');
            if (p.done() && p.options().spec().output() == ModelCatalog.Output.COUNT)
                rows.append(new JSONObject(Profile.read(p.result())).getDouble("count"));
            rows.append("\r\n");
                zip.putNextEntry(new ZipEntry(name+".jpg"));
                Files.copy(p.file().toPath(),zip);
                zip.closeEntry();
                if(p.full()) {
                    profiles=true;
                    String path="profiles/"+p.id()+"/";
                    for(Profile.Pass pass:Profile.Pass.values()) {
                        File f=pass.file(p.result());
                        if(f.isFile())entry(zip,path+pass.id()+".json",Files.readAllBytes(f.toPath()));
                    }
                    if(p.done()) {
                        String summary=Profile.read(Profile.summary(p.result()));
                        entry(zip,path+"summary.json",summary.getBytes(StandardCharsets.UTF_8));
                        Profile.csv(traits,p.id(),new JSONObject(summary));
                    }
                }
                if(!p.done()) continue;
                byte[] raw = Files.readAllBytes(p.result().toPath());
                entry(zip,name+".json",raw);
                JSONArray objects = new JSONObject(new String(raw,StandardCharsets.UTF_8)).getJSONArray("objects");
                for(int i=0;i<objects.length();i++) {
                    JSONObject obj = objects.getJSONObject(i);
                    JSONArray b = obj.getJSONArray("bbox");
                    items.append(p.id()).append(',').append(obj.getInt("idx"));
                    for(int j=0;j<4;j++) items.append(',').append(b.getDouble(j));
                    items.append(',').append(obj.isNull("score")?"":String.valueOf(obj.getDouble("score")))
                        .append(',').append(obj.isNull("area")?"":String.valueOf(obj.getDouble("area"))).append("\r\n");
                }
            }
            if(profiles)entry(zip,"spikelets.csv",traits.toString().getBytes(StandardCharsets.UTF_8));
            entry(zip,"records.csv",rows.toString().getBytes(StandardCharsets.UTF_8));
            entry(zip,"objects.csv",items.toString().getBytes(StandardCharsets.UTF_8));
        }
    }
    private static void entry(ZipOutputStream zip,String path,byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(content);
        zip.closeEntry();
    }
}
