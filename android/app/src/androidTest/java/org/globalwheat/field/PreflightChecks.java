package org.globalwheat.field;

import android.app.Activity;
import android.app.Fragment;
import android.app.Instrumentation;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.FutureTask;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Walk the production preflight screen with a synthetic image. The test receives its result. */
final class PreflightChecks {
    public static final class ResultReceiver extends Fragment {
        final CompletableFuture<Intent> result = new CompletableFuture<>();

        @Override public void onActivityResult(int requestCode, int resultCode, Intent data) {
            if (requestCode == 1 && resultCode == Activity.RESULT_OK && data != null) result.complete(data);
            else result.completeExceptionally(new AssertionError("Preflight returned an unexpected result"));
        }
    }

    static void verify(Instrumentation test, MainActivity a, boolean evidence) throws Exception {
        TraceMetadataChecks.verify(a);
        File original=FieldSamplingChecks.rotatedOriginal(a);
        File capture=OriginalAlbum.begin(a);
        PreflightActivity preview=null;
        ResultReceiver receiver=new ResultReceiver();
        Instrumentation.ActivityMonitor monitor=test.addMonitor(PreflightActivity.class.getName(),null,false);
        try {
            Files.copy(original.toPath(),capture.toPath(),StandardCopyOption.REPLACE_EXISTING);
            Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".photos",capture);
            test.runOnMainSync(()->{
                a.getFragmentManager().beginTransaction().add(receiver,"preflight-result").commitNow();
                receiver.startActivityForResult(new Intent(a,PreflightActivity.class).setData(uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra("plot","001")
                        .putExtra("position","Block B2 · Plot 001").putExtra("plotSaved",1).putExtra("plotTarget",3),1);
            });
            preview=(PreflightActivity)test.waitForMonitorWithTimeout(monitor,10000);
            if(preview==null)throw new AssertionError("Preflight did not open");
            PreflightActivity screen=preview;
            long deadline=android.os.SystemClock.elapsedRealtime()+8000;
            while(true) {
                FutureTask<Boolean> ready=new FutureTask<>(()->find(screen.getWindow().getDecorView(),"Original 800 × 1200 px")!=null);
                test.runOnMainSync(ready); if(ready.get())break;
                if(android.os.SystemClock.elapsedRealtime()>=deadline)throw new AssertionError("Source dimensions not shown");
                android.os.SystemClock.sleep(80);
            }
            FutureTask<Void> verify=new FutureTask<>(()->{
                View root=screen.getWindow().getDecorView();
                if(find(root,"Prepare photo")==null || find(root,"Block B2 · Plot 001 · 1/3 photos saved")==null
                        || find(root,"Capture GPS · Missing (gallery import)")==null || find(root,"Save photo")==null)
                    throw new AssertionError("Missing assignment or save action");
                SourceRegionPicker picker=picker(root);
                picker.select(new android.graphics.Rect(420,20,780,560));
                if(find(root,"Region 360 × 540 px")==null || find(root,"Upload 360 × 540 px · JPEG quality 93")==null)
                    throw new AssertionError("Selection did not update output dimensions");
                find(root,"Full image").performClick();
                if(find(root,"Upload 672 × 1008 px · JPEG quality 93")==null)
                    throw new AssertionError("Full image reset failed");
                find(root,"High resolution").performClick();
                if(!find(root,"High resolution").isSelected() || find(root,"Upload 800 × 1200 px · JPEG quality 93")==null)
                    throw new AssertionError("High resolution choice did not update the output");
                picker.select(new android.graphics.Rect(120,80,680,950));
                return null;
            });
            test.runOnMainSync(verify);verify.get();
            if(evidence) ReviewScreenChecks.capture(test,screen,"crop");
            String note = "黄叶, rolled leaves\nNorth border";
            verify=new FutureTask<>(()->{
                View root = screen.getWindow().getDecorView();
                editor(root,"Photo note").setText(note);
                find(root,"Field coordinates (optional)").performClick();
                editor(root,"Latitude (−90 to 90)").setText("-33.25");
                find(root,"Save photo").performClick();
                if (screen.isFinishing()) throw new AssertionError("Preflight accepted a half-entered coordinate");
                editor(root,"Longitude (−180 to 180)").setText("151.125");
                find(root,"Save photo").performClick();
                return null;
            });
            test.runOnMainSync(verify);verify.get();
            Intent result = receiver.result.get(10,TimeUnit.SECONDS);
            if (!note.equals(result.getStringExtra("note"))
                    || result.getDoubleExtra("fieldLat",Double.NaN) != -33.25
                    || result.getDoubleExtra("fieldLon",Double.NaN) != 151.125)
                throw new AssertionError("Saved crop lost the field note or image-level site");
        } finally {
            test.removeMonitor(monitor);
            if(preview!=null && !preview.isFinishing())test.runOnMainSync(preview::finish);
            test.runOnMainSync(()->{
                if (receiver.isAdded()) a.getFragmentManager().beginTransaction()
                        .remove(receiver).commitNowAllowingStateLoss();
            });
            original.delete();capture.delete();
        }
    }

    private static EditText editor(View root, String description) {
        java.util.ArrayList<View> matches = new java.util.ArrayList<>();
        root.findViewsWithText(matches,description,View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        for (View match : matches) if (match instanceof EditText edit) return edit;
        throw new AssertionError("Missing editor: " + description);
    }

    static View find(View view,String text) {
        if(view instanceof TextView t && text.contentEquals(t.getText()))return view;
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            View child=find(g.getChildAt(i),text); if(child!=null)return child;
        }
        return null;
    }
    private static SourceRegionPicker picker(View view) {
        if(view instanceof SourceRegionPicker p)return p;
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            SourceRegionPicker child=picker(g.getChildAt(i)); if(child!=null)return child;
        }
        return null;
    }
}
