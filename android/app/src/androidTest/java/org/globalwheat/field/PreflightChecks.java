package org.globalwheat.field;

import android.app.Instrumentation;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.FutureTask;

/** Walk the production preflight screen with a synthetic image and discard it. */
final class PreflightChecks {
    static void verify(Instrumentation test, MainActivity a, boolean evidence) throws Exception {
        File original=FieldSamplingChecks.rotatedOriginal(a);
        File capture=OriginalAlbum.begin(a);
        PreflightActivity preview=null;
        Instrumentation.ActivityMonitor monitor=test.addMonitor(PreflightActivity.class.getName(),null,false);
        try {
            Files.copy(original.toPath(),capture.toPath(),StandardCopyOption.REPLACE_EXISTING);
            Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".photos",capture);
            test.runOnMainSync(()->a.startActivity(new Intent(a,PreflightActivity.class).setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra("plot","001")));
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
                if(find(root,"Prepare photo")==null || find(root,"Plot 001")==null || find(root,"Save photo")==null)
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
            verify=new FutureTask<>(()->{
                find(screen.getWindow().getDecorView(),"Skip").performClick();
                return null;
            });
            test.runOnMainSync(verify);verify.get();
        } finally {
            test.removeMonitor(monitor);
            if(preview!=null && !preview.isFinishing())test.runOnMainSync(preview::finish);
            original.delete();capture.delete();
        }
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
