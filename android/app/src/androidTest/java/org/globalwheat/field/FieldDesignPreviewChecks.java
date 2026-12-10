package org.globalwheat.field;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.inspector.WindowInspector;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.FutureTask;

/** Run the Capture import and preview against the test's isolated database. */
final class FieldDesignPreviewChecks {
    static void verify(Instrumentation test,MainActivity a,Store fixture,long session,Uri image,boolean evidence) throws Exception {
        File csv=File.createTempFile("field-preview-",".csv",a.getCacheDir());
        String design="plot_id,block,row,column,target_images\n001,B1,1,1,1\n002,B1,1,2,2\n003,B1,1,3,1\n"
                +"006,B2,2,3,2\n005,B2,2,2,1\n004,B2,2,1,1\n";
        Files.write(csv.toPath(),design.getBytes(StandardCharsets.UTF_8));
        IntentFilter picker=new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.addDataType("*/*");
        Instrumentation.ActivityMonitor monitor=test.addMonitor(picker,
                new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(Uri.fromFile(csv))),true);
        boolean allSessions=a.library.all;
        try {
            test.runOnMainSync(()->{a.project=1;a.tab=0;a.detail=0;a.library.session=session;a.draw(false);});
            click(test,"Import field design");
            click(test,"Choose CSV");
            click(test,"Use design");
            find(test,"0/6 plots complete · Photos saved / target");
            click(test,"Close");
            for(int i=0;i<2;i++) {
                FieldRoute.Ticket plot=FieldRoute.current(fixture.getReadableDatabase(),session);
                fixture.add(1,session,image,Parameters.profile(),ImageSettings.HIGH,OriginalLink.retain(a,image,false),
                        null,plot,true,UUID.randomUUID().toString());
            }
            FieldRoute.Ticket current=FieldRoute.current(fixture.getReadableDatabase(),session);
            if(!current.plot().equals("002"))throw new AssertionError("Unexpected active plot");
            test.runOnMainSync(()->a.draw(false));
            click(test,"Review field design");
            View header=find(test,"1/6 plots complete · Photos saved / target");
            find(test,"1/1  ✓");
            View progress=find(test,"1/2");
            View tile=(View)progress.getParent();
            if(PreflightChecks.find(tile,"002")==null || PreflightChecks.find(tile,"Current")==null)
                throw new AssertionError("Missing current plot or progress");
            if(evidence)ReviewScreenChecks.capture(test,a,header.getRootView(),"field-design");
            click(test,"Close");
            test.runOnMainSync(()->{a.tab=2;a.draw(false);});
            click(test,"Review field design");
            find(test,"1/6 plots complete · Photos saved / target");
            click(test,"Close");
            long other=fixture.session(1,0,"Evening plots");
            FieldRoute.install(fixture.getWritableDatabase(),other,FieldPlan.sequential("E", "1","1","1"));
            test.runOnMainSync(()->{a.library.all=true;a.draw(false);});
            click(test,"Review field design");
            View evening=find(test,"Evening plots");
            test.runOnMainSync(()->{
                View parent=evening;
                while(!(parent instanceof android.widget.ListView))parent=(View)parent.getParent();
                android.widget.ListView choices=(android.widget.ListView)parent;
                choices.performItemClick(evening,choices.getPositionForView(evening),0);
            });
            find(test,"0/1 plots complete · Photos saved / target");
            find(test,"E1");
            click(test,"Close");
            if(a.library.session!=session)throw new AssertionError("Review changed the collection session");
            if(!current.equals(FieldRoute.current(fixture.getReadableDatabase(),session)))
                throw new AssertionError("Preview changed the sampling route");
        } finally {test.runOnMainSync(()->a.library.all=allSessions);test.removeMonitor(monitor);csv.delete();}
    }

    private static void click(Instrumentation test,String text) throws Exception {
        View view=find(test,text);
        test.runOnMainSync(view::performClick);
        test.waitForIdleSync();
    }

    private static View find(Instrumentation test,String text) throws Exception {
        long deadline=SystemClock.elapsedRealtime()+8000;
        do {
            FutureTask<View> lookup=new FutureTask<>(()->{
                for(View window:WindowInspector.getGlobalWindowViews()) {
                    View view=PreflightChecks.find(window,text);
                    if(view!=null && view.isShown())return view;
                }
                return null;
            });
            test.runOnMainSync(lookup);
            View view=lookup.get();
            if(view!=null)return view;
            SystemClock.sleep(60);
        } while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Missing field design control: "+text);
    }
}
