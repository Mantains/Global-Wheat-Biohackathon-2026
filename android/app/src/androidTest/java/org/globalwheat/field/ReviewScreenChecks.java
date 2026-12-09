package org.globalwheat.field;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.FutureTask;

/** Exercise the production Review navigation using a fresh database and local fixture files. */
final class ReviewScreenChecks {
    static void verify(Instrumentation test, MainActivity a, boolean evidence) throws Exception {
        Store originalDb = a.db;
        long project = a.project, session = a.library.session;
        int tab = a.tab;
        long detail = a.detail;
        boolean chinese = a.chinese;
        File original = FieldSamplingChecks.rotatedOriginal(a);
        try (Store fixture = new Store(a.getApplicationContext(), null)) {
            long trial = fixture.session(1, 0, "Morning collection");
            Uri uri = Uri.fromFile(original);
            fixture.add(1, trial, uri, Parameters.spikeWorkflow(), ImageSettings.HIGH, OriginalLink.retain(a,uri,false));
            Store.Photo photo = fixture.photos(1).get(0);
            try {
                Files.write(photo.result().toPath(), objects("{\"idx\":4,\"bbox\":[260,260,270,440]},"
                        + "{\"idx\":8,\"bbox\":[100,680,240,350]}"));
                File child = SpikeRun.child(photo.result(), 1);
                Files.createDirectories(child.toPath().getParent());
                Files.write(child.toPath(), objects("{\"idx\":7,\"bbox\":[85,290,115,130],\"score\":0.83}"));
                test.runOnMainSync(() -> {
                    a.db=fixture; a.project=1; a.library.session=trial; a.tab=2; a.detail=0; a.chinese=false;
                    a.draw(false);
                });
                clickRow(test,a,"Spikelets per spike");
                await(test,a,"Choose a spike");
                if(evidence) capture(test,a,"spikes");
                clickRow(test,a,"Spike 1");
                await(test,a,"115 × 130 px   ·   Score 83%");
                if(evidence) capture(test,a,"spikelets");
                test.runOnMainSync(a::onBackPressed);
                await(test,a,"Choose a spike");
                clickRow(test,a,"Spike 2");
                await(test,a,"Pending analysis");
                test.runOnMainSync(() -> PreflightChecks.find(a.root,"‹  Spikes").performClick());
                await(test,a,"Choose a spike");
                Files.write(SpikeRun.child(photo.result(),2).toPath(), objects(""));
                clickRow(test,a,"Spike 2");
                await(test,a,"0 spikelets");
            } finally {
                test.runOnMainSync(() -> {
                    a.db=originalDb; a.project=project; a.library.session=session; a.chinese=chinese;
                    a.review.clear(); a.tab=tab; a.detail=detail; a.draw(false);
                });
                fixture.delete(fixture.photos(1));
            }
        } finally { original.delete(); }
    }

    private static byte[] objects(String items) {
        return ("{\"model\":\"sprout2-instance\",\"objects\":["+items+"]}").getBytes(StandardCharsets.UTF_8);
    }

    private static void clickRow(Instrumentation test, MainActivity a, String label) {
        test.runOnMainSync(() -> {
            View view = PreflightChecks.find(a.root,label);
            while(view!=null && !view.isClickable()) view = (View)view.getParent();
            if(view==null || !view.performClick()) throw new AssertionError("Cannot open "+label);
        });
    }

    private static void await(Instrumentation test, MainActivity a, String value) throws Exception {
        long deadline=SystemClock.elapsedRealtime()+8000;
        do {
            FutureTask<Boolean> ready=new FutureTask<>(() -> PreflightChecks.find(a.root,value)!=null);
            test.runOnMainSync(ready);
            if(ready.get()) return;
            SystemClock.sleep(60);
        } while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Missing review content: "+value);
    }

    // Only the synthetic screen is rendered. The optional evidence stays in the test run's cache.
    static void capture(Instrumentation test, Activity activity, String name) throws Exception {
        test.waitForIdleSync();
        FutureTask<Bitmap> frame=new FutureTask<>(() -> {
            View content=activity.findViewById(android.R.id.content);
            // The test may run with the display asleep and a pending layout traversal.
            int width = content.getWidth(), height = content.getHeight();
            content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            content.layout(content.getLeft(), content.getTop(), content.getLeft()+width, content.getTop()+height);
            Bitmap image=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            content.draw(new Canvas(image));
            return image;
        });
        test.runOnMainSync(frame);
        Bitmap image=frame.get();
        try(FileOutputStream file=new FileOutputStream(new File(activity.getCacheDir(),"review-ui-"+name+".png"))) {
            if(!image.compress(Bitmap.CompressFormat.PNG,100,file))throw new AssertionError("Missing screenshot");
        } finally { image.recycle(); }
    }
}
