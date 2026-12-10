package org.globalwheat.field;

import android.content.Context;
import android.net.Uri;
import androidx.exifinterface.media.ExifInterface;
import java.nio.file.Files;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.csv.*;

/** Empty plots, capture snapshots, a moved rerun and ZIP joins survive a realistic collection sequence. */
final class TraceChecks {
    static void verify(Context context) throws Exception {
        File original=FieldSamplingChecks.rotatedOriginal(context);
        Uri uri=Uri.fromFile(original);
        try (Store db=new Store(context.getApplicationContext(),null)) {
            long project=db.project(0,"Northern trial","EXP/26",new FieldSite(-12,140),"First-Round");
            LibraryChecks.check(db.sessionCode(db.sessions(project).keySet().iterator().next()).equals("First-Round"));
            long session=db.session(project,0,"Round one","S1",new FieldSite(-11,141));
            String metadata="{\"Block_ID\":\"001\",\"latitude\":-10.5,\"longitude\":142.5}";
            FieldRoute.install(db.getWritableDatabase(),session,Arrays.asList(
                    new FieldPlan.Plot("P/01",metadata),new FieldPlan.Plot("P-02","{}")));
            FieldRoute.Ticket plot=FieldRoute.current(db.getReadableDatabase(),session);
            String token=UUID.randomUUID().toString();
            long time=java.time.Instant.parse("2025-03-05T06:07:08.123Z").toEpochMilli();
            CaptureMetadata source=new CaptureMetadata(time,"exif",-8.0,12.0,3.0,"device",time-1000,"2025:03:05 15:07:08");
            FieldSite imageSite=new FieldSite(-9.0,139.0);
            OriginalLink link=OriginalLink.retain(context,uri,false);
            db.add(project,session,uri,Parameters.profile(),ImageSettings.FAST,link,null,plot,true,token,
                    "Yellow, rolled leaves",source,imageSite);
            Store.Photo photo=db.photos(project).get(0);
            try {
                CaptureTrace trace=photo.trace();
                LibraryChecks.check(trace.imageId().equals(token) && trace.plotUid().equals("EXP%2F26/S1/P%2F01"));
                LibraryChecks.check(trace.site().equals(imageSite) && trace.siteLevel().equals("image"));
                LibraryChecks.check(trace.metadata().equals(source) && trace.projectSite().latitude()==-12);
                try { db.project(project,"Renamed","New-ID"); throw new AssertionError("Replaced a used experiment ID"); }
                catch (android.database.sqlite.SQLiteConstraintException expected) { /* source ID is already in use */ }
                try { db.session(project,session,"Later","New-session"); throw new AssertionError("Replaced a used session ID"); }
                catch (android.database.sqlite.SQLiteConstraintException expected) { /* likewise for the session */ }
                String stem=trace.imageStem();
                LibraryChecks.check(trace.captureNumber()==1 && stem.endsWith("_#1") && !stem.contains("/"));
                db.note(photo.id(),"Reviewed");
                photo=db.find(photo.id());
                long rerun=db.rerun(photo,Parameters.legacyProfile(),null);
                Store.Photo repeat=db.find(rerun);
                LibraryChecks.check(repeat.note().equals(photo.note()) && repeat.trace().equals(trace));
                long moved=db.moveToNewProject(Collections.singletonList(repeat),"New trial","EXP-NEW");
                repeat=db.find(rerun);
                LibraryChecks.check(moved!=0 && repeat.trace().equals(trace) && !repeat.currentProjectId().equals(trace.projectId()));
                String design=db.exportDesign(project);
                boolean sampled=false,empty=false;
                for (CSVRecord row : records(design)) {
                    LibraryChecks.check(row.isConsistent());
                    if (row.get("plot_id").equals("P/01")) sampled=row.get("block").equals("001") && row.get("captured_images").equals("1") && row.get("field_location_level").equals("plot");
                    if (row.get("plot_id").equals("P-02")) empty=row.get("block").isEmpty() && row.get("captured_images").equals("0") && row.get("field_location_level").equals("session");
                }
                LibraryChecks.check(sampled && empty);
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                Store.ProjectExport snapshot=db.exportSnapshot(moved);
                byte[] originalUpload=Files.readAllBytes(repeat.file().toPath());
                File scratch=Files.createTempDirectory(context.getCacheDir().toPath(),"trace-export-").toFile();
                try {
                    Export.write(bytes,snapshot.name(),snapshot.photos(),snapshot.fieldDesign(),scratch);
                    LibraryChecks.check(Arrays.equals(originalUpload,Files.readAllBytes(repeat.file().toPath())));
                    CaptureMetadata localOnly=new CaptureMetadata(0,"",null,null,null,"",null,"2026:05:15 10:11:12");
                    ByteArrayOutputStream localImage=new ByteArrayOutputStream();
                    ExportJpeg.write(repeat.file(),localOnly,scratch,localImage);
                    ExifInterface local=new ExifInterface(new ByteArrayInputStream(localImage.toByteArray()));
                    LibraryChecks.check("2026:05:15 10:11:12".equals(local.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)));
                    LibraryChecks.check(local.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)==null && local.getLatLong()==null);
                    try {
                        ExportJpeg.write(repeat.file(),source,scratch,new OutputStream() {
                            @Override public void write(int value) throws IOException { throw new IOException("Synthetic failure"); }
                        });
                        throw new AssertionError("Expected failed JPEG export");
                    } catch(IOException expected) { LibraryChecks.check("Synthetic failure".equals(expected.getMessage())); }
                    LibraryChecks.check(scratch.list().length==0);
                } finally { Files.delete(scratch.toPath()); }
                Map<String,byte[]> entries=new HashMap<>();
                try (ZipInputStream zip=new ZipInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
                    for (ZipEntry e; (e=zip.getNextEntry())!=null;) {
                        ByteArrayOutputStream out=new ByteArrayOutputStream();
                        byte[] buf=new byte[2048];
                        for(int n;(n=zip.read(buf))!=-1;) out.write(buf,0,n);
                        entries.put(e.getName(),out.toByteArray());
                    }
                }
                CSVRecord row=records(new String(entries.get("records.csv"),java.nio.charset.StandardCharsets.UTF_8)).get(0);
                LibraryChecks.check(row.isConsistent() && row.get("capture_experiment_id").equals("EXP/26"));
                LibraryChecks.check(row.get("image_id").equals(token) && row.get("image_latitude").equals("-8.0"));
                LibraryChecks.check(row.get("captured_utc").equals("2025-03-05T06:07:08.123Z") && row.get("field_latitude").equals("-9.0"));
                LibraryChecks.check(row.get("capture_note").equals("Yellow, rolled leaves") && row.get("note").equals(photo.note()));
                LibraryChecks.check(row.get("capture_sequence").equals("1"));
                LibraryChecks.check(row.get("capture_label").equals(photo.trace().displayLabel()));
                byte[] download=entries.get(row.get("image_path"));
                LibraryChecks.check(row.get("source_local_time").equals("2025:03:05 15:07:08"));
                LibraryChecks.check(row.get("original_sha256").equals(digest(Files.readAllBytes(original.toPath()))));
                LibraryChecks.check(row.get("normalized_sha256").equals(digest(originalUpload)));
                LibraryChecks.check(row.get("exported_jpeg_sha256").equals(digest(download)));
                ExifInterface embedded=new ExifInterface(new ByteArrayInputStream(download));
                LibraryChecks.check("2025:03:05 06:07:08".equals(embedded.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)));
                LibraryChecks.check("+00:00".equals(embedded.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)));
                LibraryChecks.check("123".equals(embedded.getAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL)));
                double[] point=embedded.getLatLong();
                LibraryChecks.check(point!=null && Math.abs(point[0]+8)<0.00001 && Math.abs(point[1]-12)<0.00001);
                LibraryChecks.check("2025:03:05".equals(embedded.getAttribute(ExifInterface.TAG_GPS_DATESTAMP)));
                LibraryChecks.check("06:07:07".equals(embedded.getAttribute(ExifInterface.TAG_GPS_TIMESTAMP)));
                LibraryChecks.check(entries.containsKey("field_design.csv"));
                CSVRecord movedRow=records(new String(entries.get("records.csv"),java.nio.charset.StandardCharsets.UTF_8)).get(0);
                LibraryChecks.check(movedRow.get("block").equals("001") && movedRow.get("record_id").equals(movedRow.get("id")));
                db.delete(Collections.singletonList(photo));
                LibraryChecks.check(db.find(rerun).trace().equals(trace));
                db.delete(Collections.singletonList(db.find(rerun)));
            } finally {
                for (long id : db.projects().keySet()) db.delete(db.photos(id));
            }
        } finally { original.delete(); }
    }

    private static String digest(byte[] bytes) throws java.security.NoSuchAlgorithmException {
        byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
        return String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,digest));
    }

    private static List<CSVRecord> records(String csv) throws IOException {
        CSVFormat format=CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true).get();
        try (CSVParser reader=CSVParser.parse(csv,format)) { return reader.getRecords(); }
    }
}
