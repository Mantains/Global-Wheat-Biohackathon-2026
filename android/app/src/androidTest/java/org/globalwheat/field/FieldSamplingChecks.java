package org.globalwheat.field;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.ExifInterface;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;

/** An asymmetric image makes a crop from the wrong corner observable on a real decoder. */
final class FieldSamplingChecks {
    static void verify(Context context) throws Exception {
        PlotTargetChecks.verify();
        android.content.Intent picker = FieldCapture.fieldDesignPicker();
        android.content.ClipDescription accepted = new android.content.ClipDescription("Field design",
                picker.getStringArrayExtra(android.content.Intent.EXTRA_MIME_TYPES));
        check(accepted.hasMimeType("text/csv") && accepted.hasMimeType("text/comma-separated-values"));
        check(!accepted.hasMimeType("application/zip"));
        File original=rotatedOriginal(context);
        Uri uri=Uri.fromFile(original);
        OriginalLink link=OriginalLink.retain(context,uri,false);
        try(Store db=new Store(context.getApplicationContext(),null)) {
            long session=db.sessions(1).keySet().iterator().next();
            java.util.List<FieldPlan.Plot> plots=FieldPlan.parse(new java.io.StringReader(
                    "\ufeffplot_id,block,treatment,target_images\r\n001,1,\"Trial, A\",1\r\n003,1,Check,2\r\n"));
            FieldRoute.install(db.getWritableDatabase(),session,plots);
            FieldRoute.Ticket first=FieldRoute.current(db.getReadableDatabase(),session);
            check(first.plot().equals("001"));
            SourceCrop region=new SourceCrop(800,1200,420,20,780,560);
            db.add(1,session,uri,Parameters.spikeWorkflow(),ImageSettings.HIGH,link,region,first,true,"synthetic-capture");
            Store.Photo photo=db.photos(1).get(0);
            try {
                check(photo.plot().equals("001") && photo.plotMetadata().contains("Trial, A"));
                checkRedCenter(photo.file(),360,540);
                check(FieldRoute.current(db.getReadableDatabase(),session).plot().equals("003"));
                db.add(1,session,uri,Parameters.spikeWorkflow(),ImageSettings.HIGH,link,region,first,true,"synthetic-capture");
                check(db.photos(1).size()==1);
                boolean stale=false;
                try { db.add(1,session,uri,Parameters.spikeWorkflow(),ImageSettings.FAST,link,region,first,true,"stale"); }
                catch(Exception expected) { stale=true; }
                check(stale && db.photos(1).size()==1);
                check(db.reprocess(java.util.Collections.singletonList(photo), ImageSettings.FAST));
                photo=db.find(photo.id()); checkRedCenter(photo.file(),360,540);
                verifyRun(photo);
                db.state(photo.id(),"done","",2);
                photo=db.find(photo.id());
                long rerun=db.rerun(photo,Parameters.spikeWorkflow(),null);
                check(db.find(rerun).captureId()==photo.id() && db.find(rerun).plot().equals("001"));
                check(FieldRoute.current(db.getReadableDatabase(),session).plot().equals("003"));
                java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
                Export.write(data,"Synthetic",java.util.Collections.singletonList(photo));
                java.util.Map<String,String> csv=new java.util.HashMap<>();
                try(java.util.zip.ZipInputStream in=new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(data.toByteArray()))) {
                    for(java.util.zip.ZipEntry e; (e=in.getNextEntry())!=null;) {
                        if(!e.getName().endsWith(".csv")) continue;
                        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                        byte[] buf=new byte[2048];
                        for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
                        csv.put(e.getName(),out.toString("UTF-8"));
                    }
                }
                check(csv.get("spikes.csv").contains(",done,0") && csv.get("spikelet_instances.csv").contains("21.0,33.0"));
                check(csv.get("records.csv").contains("420,20,780,560"));
                FieldRoute.Ticket last=FieldRoute.current(db.getReadableDatabase(),session);
                db.add(1,session,uri,Parameters.defaults(Gateway.SPROUT),ImageSettings.FAST,link,null,last,false,"stay");
                check(FieldRoute.current(db.getReadableDatabase(),session).plot().equals("003"));
                db.add(1,session,uri,Parameters.defaults(Gateway.SPROUT),ImageSettings.FAST,link,null,last,true,"end");
                check(FieldRoute.current(db.getReadableDatabase(),session).index()==2);
            } finally { db.delete(db.photos(1)); }
        } finally { original.delete(); }
    }

    private static String objects(String items) {
        return "{\"model\":\"sprout2-instance\",\"objects\":["+items+"]}";
    }
    private static void verifyRun(Store.Photo p) throws Exception {
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        SpikeRun.Predict model=(prompt,jpeg)-> {
            int n=calls.incrementAndGet();
            if(n==1) {
                check(prompt.equals("wheat head"));
                return objects("{\"idx\":8,\"bbox\":[20,30,40,60]},{\"idx\":3,\"bbox\":[90,150,30,45]}");
            }
            check(prompt.equals("wheat spikelet"));
            java.io.ByteArrayOutputStream body=new java.io.ByteArrayOutputStream(); jpeg.body().write(body);
            byte[] raw=body.toByteArray();
            Bitmap b=BitmapFactory.decodeByteArray(raw,0,raw.length);
            check(b!=null && b.getWidth()==(n==2?40:30)); b.recycle();
            if(n==3)throw new java.io.IOException("Synthetic interruption");
            return n==2 ? objects("{\"idx\":0,\"bbox\":[1,3,4,6],\"score\":0.83}") : objects("");
        };
        try { SpikeRun.run(p,model,()->true,msg->{}); throw new AssertionError("Expected interruption"); }
        catch(java.io.IOException expected) { check(calls.get()==3); }
        check(SpikeResults.read(p).get(1).spikelets()==null);
        try { SpikeRun.run(p,model,()->false,msg->{}); throw new AssertionError("Expected pause"); }
        catch(SpikeRun.Paused paused) { check(calls.get()==3); }
        check(SpikeRun.run(p,model,()->true,msg->{})==2 && calls.get()==4);
        check(SpikeRun.run(p,model,()->true,msg->{})==2 && calls.get()==4);
    }

    private static void check(boolean ok) {
        if(!ok)throw new AssertionError("Field sampling check failed");
    }

    static File rotatedOriginal(Context context) throws Exception {
        File original = File.createTempFile("field-sampling-test-", ".jpg", context.getCacheDir());
        Bitmap sensor = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(sensor);
        android.graphics.Paint paint = new android.graphics.Paint();
        canvas.drawColor(Color.WHITE);
        paint.setColor(Color.RED);
        canvas.drawRect(0, 0, 600, 400, paint);
        paint.setColor(Color.BLUE);
        canvas.drawRect(600, 400, 1200, 800, paint);
        try (FileOutputStream stream = new FileOutputStream(original)) {
            if (!sensor.compress(Bitmap.CompressFormat.JPEG, 98, stream)) throw new AssertionError("Synthetic input");
        } finally {
            sensor.recycle();
        }
        ExifInterface exif = new ExifInterface(original.toString());
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_ROTATE_90));
        exif.saveAttributes();
        return original;
    }

    static void checkRedCenter(File prepared, int expectedWidth, int expectedHeight) {
        Bitmap jpeg = BitmapFactory.decodeFile(prepared.toString());
        try {
            if (jpeg.getWidth() != expectedWidth || jpeg.getHeight() != expectedHeight)
                throw new AssertionError("Incorrect dimensions for oriented crop");
            int color = jpeg.getPixel(jpeg.getWidth() / 2, jpeg.getHeight() / 2);
            if (Color.red(color) < 200 || Color.blue(color) > 40 || Color.green(color) > 40)
                throw new AssertionError("Crop used the wrong part of the original");
        } finally {
            jpeg.recycle();
        }
    }
}
