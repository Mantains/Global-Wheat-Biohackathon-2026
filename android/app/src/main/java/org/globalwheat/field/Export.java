package org.globalwheat.field;

import android.database.Cursor;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.*;
import org.json.*;

final class Export {
    static String csv(String text) {
        if (text.trim().matches("(?s)^[=+@-].*") || text.startsWith("\t") || text.startsWith("\r"))
            text = "'" + text;
        return "\"" + text.replace("\"","\"\"") + "\"";
    }
    static void write(OutputStream stream, String project, List<Store.Photo> photos) throws Exception {
        write(stream,project,photos,null);
    }

    static void write(OutputStream stream, String project, List<Store.Photo> photos, String fieldDesign) throws Exception {
        write(stream,project,photos,fieldDesign,null);
    }

    static void write(OutputStream stream, String project, List<Store.Photo> photos, String fieldDesign,File cacheDirectory) throws Exception {
        StringBuilder rows = new StringBuilder("\ufeffproject,id,added_utc,note,model,state,width,height,instances,error,target,parameters_json,session_id,session,analyzed_utc,processing_mode,max_long_edge,jpeg_quality,estimated_count,capture_id,plot_id,plot_number,plot_metadata_json,source_width,source_height,crop_left,crop_top,crop_right,crop_bottom," +
                "experiment_id,session_code,capture_experiment_id,capture_session_code,plot_uid,image_id,image_path,raw_result_path,context_origin,capture_note,captured_utc,capture_time_source,image_latitude,image_longitude,image_location_source,image_location_accuracy_m,image_location_utc,project_latitude,project_longitude,session_latitude,session_longitude,plot_latitude,plot_longitude,image_site_latitude,image_site_longitude,field_latitude,field_longitude,field_location_level,source_local_time,original_sha256,normalized_sha256,exported_jpeg_sha256,capture_sequence,capture_label,block,record_id\r\n");
        StringBuilder items = new StringBuilder("photo_id,idx,x,y,width,height,score,area_px,category,record_id\r\n");
        StringBuilder traits=new StringBuilder(Profile.csvHeader());
        StringBuilder spikes = new StringBuilder("capture_id,record_id,spike_id,detector_idx,x,y,width,height,score,crop_left,crop_top,crop_width,crop_height,state,spikelets\r\n");
        StringBuilder children = new StringBuilder("capture_id,record_id,spike_id,spikelet_idx,x_in_spike,y_in_spike,x_in_photo,y_in_photo,width,height,score\r\n");
        boolean workflows=false;
        boolean profiles=false, gwhsProfiles=false;
        StringBuilder gwhs = new StringBuilder("photo_id,structure_idx,structure,structure_score,symptom_idx,symptom,symptom_score,match_status,mask_iou,area_px,record_id\r\n");
        Map<String,Integer> preferredNames=new HashMap<>();
        for(Store.Photo photo : photos)
            preferredNames.merge(filenameKey(photo.exportImageName()),1,Integer::sum);
        ExportManifest manifest=new ExportManifest(project);
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(stream))) {
            if (fieldDesign != null) table(zip,manifest,"field_design.csv",fieldDesign);
            for (Store.Photo p : photos) {
                CaptureTrace trace = p.trace();
                String preferredName = p.exportImageName();
                String fileName = preferredNames.get(filenameKey(preferredName)) > 1
                        ? trace.imageStem() + "_photo-" + p.id() + ".jpg" : preferredName;
                String image = "photos/" + fileName;
                String rawResult = "photos/" + p.id() + ".json";
                boolean single=!p.local() && !p.full() && !p.options().perSpike;
                boolean hasMain=p.done() || (single && p.result().isFile());
                JSONObject record=manifest.record(p,image,hasMain?rawResult:"");
                rows.append(csv(project)).append(',').append(p.id()).append(',').append(Instant.ofEpochMilli(p.stamp()))
                    .append(',').append(csv(p.note())).append(',').append(p.local()?"":p.model()).append(',').append(p.state())
                    .append(',').append(p.w()).append(',').append(p.h()).append(',').append(p.done() && p.options().spec().instances()?String.valueOf(p.heads()):"")
                    .append(',').append(csv(p.error())).append(',').append(csv(p.local()?"":p.options().group()))
                    .append(',').append(csv(p.local()?"":p.options().json()))
                    .append(',').append(p.session()).append(',').append(csv(p.sessionName())).append(',')
                    .append(p.analyzed()>0?Instant.ofEpochMilli(p.analyzed()).toString():"");
                ImageSettings settings = p.processing();
                if (settings == null) rows.append(",legacy,,");
                else rows.append(settings.fast() ? ",fast," : ",high,")
                        .append(settings.longEdge()).append(',').append(settings.quality());
                rows.append(',');
                if (p.done() && p.options().spec().output() == ModelCatalog.Output.COUNT)
                    rows.append(new JSONObject(Profile.read(p.result())).getDouble("count"));
                rows.append(',').append(p.captureId()).append(',').append(csv(p.plot())).append(',').append(csv(p.plotNumber())).append(',').append(csv(p.plotMetadata())).append(',');
                if (p.crop() != null) rows.append(p.crop().pack());
                else rows.append(",,,,,");
                zip.putNextEntry(new ZipEntry(image));
                ExportJpeg.Hashes hashes=ExportJpeg.write(p.file(),trace.metadata(),cacheDirectory,zip);
                zip.closeEntry();
                appendTrace(rows,p,image,hasMain ? rawResult : "");
                rows.append(',').append(csv(trace.metadata().sourceLocalTime()))
                        .append(',').append(ExportJpeg.originalDigest(p.original().digest()))
                        .append(',').append(hashes.normalized()).append(',').append(hashes.exported())
                        .append(',').append(trace.captureNumber()>0 ? Long.toString(trace.captureNumber()) : "")
                        .append(',').append(csv(trace.displayLabel())).append(',').append(csv(FieldPlan.block(p.plotMetadata())))
                        .append(',').append(p.id()).append("\r\n");
                if(p.local()) continue;
                if(p.options().perSpike) {
                    workflows=true;
                    String detector="spike-runs/"+p.id()+"/detector.json";
                    if (pass(zip,record,"detector",p.model(),p.result(),detector)) writeSpikes(zip,p,spikes,children,record);
                }
                if(p.options().gwhs()) {
                    gwhsProfiles=true;
                    String path="profiles/"+p.id()+"/";
                    File symptom=GwhsProfile.symptomFile(p.result());
                    pass(zip,record,"structure",GwhsProfile.STRUCTURE,p.result(),path+"structure.json");
                    pass(zip,record,"symptom",GwhsProfile.SYMPTOM,symptom,path+"symptom.json");
                    if(p.done()) {
                        String summary=Profile.read(Profile.summary(p.result()));
                        entry(zip,path+"summary.json",summary.getBytes(StandardCharsets.UTF_8));
                        record.put("summary_path",path+"summary.json");
                        JSONArray spikelets=new JSONObject(summary).getJSONArray("spikelets");
                        for(int i=0;i<spikelets.length();i++) {
                            JSONObject item=spikelets.getJSONObject(i);
                            gwhs.append(p.id()).append(',').append(item.getInt("idx")).append(',').append(csv(item.getString("structure")));
                            for(String key:new String[]{"score","symptom_idx","symptom","symptom_score","match_status","mask_iou","area_px"}) {
                                gwhs.append(',');
                                if(!item.isNull(key)) {
                                    Object value=item.get(key);
                                    gwhs.append(value instanceof String ? csv((String)value) : value.toString());
                                }
                            }
                            gwhs.append(',').append(p.id()).append("\r\n");
                        }
                    }
                } else if(p.full()) {
                    profiles=true;
                    String path="profiles/"+p.id()+"/";
                    for(Profile.Pass pass:Profile.Pass.values()) {
                        File f=pass.file(p.result());
                        pass(zip,record,pass.id(),pass.model(),f,path+pass.id()+".json");
                    }
                    if(p.done()) {
                        String summary=Profile.read(Profile.summary(p.result()));
                        entry(zip,path+"summary.json",summary.getBytes(StandardCharsets.UTF_8));
                        record.put("summary_path",path+"summary.json");
                        Profile.csv(traits,p.id(),new JSONObject(summary));
                    }
                }
                if(single) ExportManifest.step(record,"prediction",p.model(),hasMain?rawResult:"",null);
                if(!hasMain) continue;
                byte[] raw = Files.readAllBytes(p.result().toPath());
                entry(zip,rawResult,raw);
                if(!p.done()) continue;
                JSONArray objects = new JSONObject(new String(raw,StandardCharsets.UTF_8)).getJSONArray("objects");
                for(int i=0;i<objects.length();i++) {
                    JSONObject obj = objects.getJSONObject(i);
                    JSONArray b = obj.getJSONArray("bbox");
                    items.append(p.id()).append(',').append(obj.getInt("idx"));
                    for(int j=0;j<4;j++) items.append(',').append(b.getDouble(j));
                    items.append(',').append(obj.isNull("score")?"":String.valueOf(obj.getDouble("score")))
                        .append(',').append(obj.isNull("area")?"":String.valueOf(obj.getDouble("area")))
                        .append(',').append(obj.isNull("category") ? "" : csv(obj.getString("category"))).append(',').append(p.id()).append("\r\n");
                }
            }
            if(workflows) {
                table(zip,manifest,"spikes.csv",spikes.toString());
                table(zip,manifest,"spikelet_instances.csv",children.toString());
            }
            if(gwhsProfiles)table(zip,manifest,"gwhs_spikelets.csv",gwhs.toString());
            if(profiles)table(zip,manifest,"spikelets.csv",traits.toString());
            table(zip,manifest,"records.csv",rows.toString());
            table(zip,manifest,"objects.csv",items.toString());
            entry(zip,"manifest.json",manifest.json().getBytes(StandardCharsets.UTF_8));
        }
    }
    private static String filenameKey(String name) {
        return Normalizer.normalize(name.toLowerCase(Locale.ROOT),Normalizer.Form.NFC);
    }

    private static void appendTrace(StringBuilder rows, Store.Photo p, String image, String raw) {
        CaptureTrace trace=p.trace();
        CaptureMetadata capture=trace.metadata();
        rows.append(',').append(csv(p.currentProjectId())).append(',').append(csv(p.currentSessionId()))
                .append(',').append(csv(trace.projectId())).append(',').append(csv(trace.sessionId()))
                .append(',').append(csv(trace.plotUid())).append(',').append(csv(trace.imageId()))
                .append(',').append(csv(image)).append(',').append(csv(raw)).append(',').append(trace.origin()).append(',').append(csv(trace.note()))
                .append(',').append(utc(capture.capturedAt())).append(',').append(csv(capture.timeSource()))
                .append(',').append(value(capture.latitude())).append(',').append(value(capture.longitude()))
                .append(',').append(csv(capture.locationSource())).append(',').append(value(capture.accuracyMeters()))
                .append(',').append(capture.locationTime()==null ? "" : utc(capture.locationTime()));
        appendSite(rows,trace.projectSite());
        appendSite(rows,trace.sessionSite());
        appendSite(rows,trace.plotSite());
        appendSite(rows,trace.imageSite());
        appendSite(rows,trace.site());
        rows.append(',').append(trace.siteLevel());
    }

    private static String utc(long timestamp) {
        return timestamp > 0 ? Instant.ofEpochMilli(timestamp).toString() : "";
    }

    private static String value(Double n) { return n == null ? "" : n.toString(); }

    private static void appendSite(StringBuilder rows, FieldSite site) {
        rows.append(',').append(site == null ? "" : site.latitude())
                .append(',').append(site == null ? "" : site.longitude());
    }

    /** Includes every session and every planned plot, even before the first photo has been taken. */
    static String fieldDesign(Cursor rows) {
        StringBuilder csvRows = new StringBuilder("experiment_id,project,project_latitude,project_longitude," +
                "session_code,session,session_latitude,session_longitude,walking_order,plot_id,plot_number," +
                "plot_uid,target_images,captured_images,plot_metadata_json,plot_latitude,plot_longitude," +
                "field_latitude,field_longitude,field_location_level,block\r\n");
        while (rows.moveToNext()) {
            String project=rows.getString(0), session=rows.getString(4);
            FieldSite projectSite=readSite(rows,2), sessionSite=readSite(rows,6);
            csvRows.append(csv(project)).append(',').append(csv(rows.getString(1)));
            appendSite(csvRows,projectSite);
            csvRows.append(',').append(csv(session)).append(',').append(csv(rows.getString(5)));
            appendSite(csvRows,sessionSite);
            String plotSiteMetadata = rows.isNull(10) ? "" : rows.getString(10);
            if (rows.isNull(8)) csvRows.append(",,,,,,,");
            else {
                String plot=rows.getString(9);
                csvRows.append(',').append(rows.getInt(8)+1).append(',').append(csv(plot))
                        .append(',').append(csv(FieldPlan.number(plot,plotSiteMetadata)))
                        .append(',').append(csv(TraceIds.plotUid(project,session,plot)))
                        .append(',').append(FieldPlan.target(plotSiteMetadata)).append(',').append(rows.getInt(11))
                        .append(',').append(csv(plotSiteMetadata));
            }
            FieldSite plotSite=FieldSite.fromPlot(plotSiteMetadata);
            appendSite(csvRows,plotSite);
            FieldSite effective=plotSite!=null ? plotSite : sessionSite!=null ? sessionSite : projectSite;
            appendSite(csvRows,effective);
            csvRows.append(',').append(plotSite!=null ? "plot" : sessionSite!=null ? "session" : projectSite!=null ? "project" : "")
                    .append(',').append(csv(FieldPlan.block(plotSiteMetadata))).append("\r\n");
        }
        return csvRows.toString();
    }

    private static FieldSite readSite(Cursor row,int column) {
        return row.isNull(column) ? null : new FieldSite(row.getDouble(column),row.getDouble(column+1));
    }

    private static void writeSpikes(ZipOutputStream zip,Store.Photo p,StringBuilder spikes,StringBuilder children,JSONObject record) throws Exception {
        String folder="spike-runs/"+p.id()+"/";
        for(SpikeResults.Spike spike : SpikeResults.read(p)) {
            Prediction.Head h=spike.head();
            android.graphics.Rect box=spike.box();
            String key=p.captureId()+","+p.id()+","+spike.id()+",";
            spikes.append(key).append(h.idx()).append(',').append(h.x()).append(',').append(h.y()).append(',')
                    .append(h.w()).append(',').append(h.h()).append(',').append(h.score()==null?"":h.score()).append(',')
                    .append(box.left).append(',').append(box.top).append(',').append(box.width()).append(',').append(box.height());
            String childPath=folder+"spike-"+spike.id()+".json";
            ExportManifest.step(record,"spikelets",Gateway.SPROUT,spike.spikelets()==null?"":childPath,spike.id());
            if(spike.spikelets()==null) { spikes.append(",pending,\r\n"); continue; }
            spikes.append(",done,").append(spike.spikelets().heads.size()).append("\r\n");
            entry(zip,childPath,Files.readAllBytes(SpikeRun.child(p.result(),spike.id()).toPath()));
            for(Prediction.Head child : spike.spikelets().heads)
                children.append(key).append(child.idx()).append(',').append(child.x()).append(',').append(child.y())
                        .append(',').append(box.left+child.x()).append(',').append(box.top+child.y())
                        .append(',').append(child.w()).append(',').append(child.h()).append(',')
                        .append(child.score()==null?"":child.score()).append("\r\n");
        }
    }
    private static boolean pass(ZipOutputStream zip,JSONObject record,String step,String model,File source,String path) throws Exception {
        boolean saved=source.isFile();
        if(saved) entry(zip,path,Files.readAllBytes(source.toPath()));
        ExportManifest.step(record,step,model,saved?path:"",null);
        return saved;
    }

    private static void table(ZipOutputStream zip,ExportManifest manifest,String name,String csv) throws IOException {
        entry(zip,name,csv.getBytes(StandardCharsets.UTF_8));
        manifest.table(name);
    }

    private static void entry(ZipOutputStream zip,String path,byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(content);
        zip.closeEntry();
    }
}
