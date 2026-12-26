package org.globalwheat.field;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.apache.commons.csv.*;
import org.json.JSONObject;
import static org.globalwheat.field.LibraryChecks.check;

/** Capture-only photos contribute to field progress but can never be claimed as analysis work. */
final class CaptureOnlyChecks {
    static void verify(Context context) throws Exception {
        File source = FieldSamplingChecks.rotatedOriginal(context);
        Uri uri = Uri.fromFile(source);
        try (Store db = new Store(context.getApplicationContext(),null)) {
            long session = db.sessions(1).keySet().iterator().next();
            FieldRoute.install(db.getWritableDatabase(),session,FieldPlan.parse(new StringReader(
                    "plot_id,block,target_images\nP1,B1,1\nP2,B1,2\n")));
            FieldRoute.Ticket first = FieldRoute.current(db.getReadableDatabase(),session);
            OriginalLink link = OriginalLink.retain(context,uri,false);
            try {
                SourceCrop crop = new SourceCrop(800,1200,420,20,780,560);
                db.add(1,session,uri,null,ImageSettings.HIGH,link,crop,first,true,"local-1",
                        "green, tall",CaptureMetadata.unknown());
                Store.Photo photo = db.photos(1).get(0);
                check(photo.local() && !photo.done() && !photo.editable() && photo.model().isEmpty());
                check(photo.kind().equals("local") && photo.w()==360 && photo.h()==540 && photo.file().isFile());
                check(FieldRoute.count(db.getReadableDatabase(),session,"P1")==1);
                check(FieldRoute.current(db.getReadableDatabase(),session).plot().equals("P2"));
                db.state(photo.id(),"waiting","",0);
                check(!db.updateParameters(Collections.singletonList(photo),Parameters.profile()));
                check(!db.reprocess(Collections.singletonList(photo),ImageSettings.FAST));
                try {
                    db.rerun(photo,Parameters.profile(),null);
                    throw new AssertionError("Capture-only photo was queued for a rerun");
                } catch (IOException expected) { check(db.find(photo.id()).equals(photo)); }
                check(db.claim(0,null)==null && db.claim(1,new long[]{photo.id()})==null);
                verifyExport(Collections.singletonList(photo));

                db.add(1,session,uri,Parameters.defaults(Gateway.SPROUT),ImageSettings.FAST,link);
                Store.Photo online = db.claim(0,null);
                check(online!=null && online.id()!=photo.id());
                db.recoverInterruptedUploads();
                check(db.find(online.id()).state().equals("waiting") && db.find(photo.id()).equals(photo));
                check(db.claim(1,new long[]{photo.id(),online.id()}).id()==online.id());
                db.state(online.id(),"done","",0);
                check(db.claim(0,null)==null);
                verifyExport(Arrays.asList(photo,online));
                long destination = db.session(1,0,"Second visit");
                check(db.move(Collections.singletonList(photo),1,destination));
                check(db.find(photo.id()).local() && db.claim(0,null)==null);
            } finally { db.delete(db.photos(1)); }
        } finally { source.delete(); }
    }

    private static void verifyExport(List<Store.Photo> photos) throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        Export.write(data,"Synthetic",photos);
        Map<String,byte[]> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data.toByteArray()))) {
            for (ZipEntry entry; (entry=zip.getNextEntry())!=null;) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int n; (n=zip.read(buffer))!=-1;) out.write(buffer,0,n);
                entries.put(entry.getName(),out.toByteArray());
            }
        }
        JSONObject index = new JSONObject(new String(entries.get("manifest.json"),"UTF-8"));
        check(index.getInt("photo_count")==photos.size() && index.getInt("analysis_count")==photos.size()-1);
        JSONObject first = index.getJSONArray("records").getJSONObject(0);
        check(first.getString("workflow").equals("capture_only") && first.getJSONArray("steps").length()==0);
        check(first.getString("raw_result_path").isEmpty() && entries.get(first.getString("image_path")).length>0);
        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
        try (CSVParser csv = CSVParser.parse(new String(entries.get("records.csv"),"UTF-8"),format)) {
            List<CSVRecord> rows = csv.getRecords();
            check(rows.size()==photos.size());
            CSVRecord row = rows.get(0);
            check(row.get("state").equals("local") && row.get("plot_id").equals("P1"));
            check(row.get("note").equals("green, tall") && row.get("image_path").equals(first.getString("image_path")));
            for (String column : new String[]{"model","target","parameters_json","instances","estimated_count",
                    "raw_result_path","analyzed_utc"}) check(row.get(column).isEmpty());
            if (rows.size()>1) check(rows.get(1).get("model").equals(Gateway.SPROUT));
        }
    }
}
