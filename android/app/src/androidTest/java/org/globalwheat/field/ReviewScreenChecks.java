package org.globalwheat.field;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.widget.CheckBox;
import android.widget.TextView;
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
                Files.write(child.toPath(), objects("{\"idx\":7,\"bbox\":[85,290,115,130],\"score\":0.83,\"rle\":{\"size\":[440,270],\"counts\":\"PoZ1`Y4PhT2\"}}"));
                test.runOnMainSync(() -> {
                    a.db=fixture; a.project=1; a.library.session=trial; a.tab=2; a.detail=0; a.chinese=false;
                    a.draw(false);
                });
                clickRow(test,a,"Spikelets per spike");
                await(test,a,"Choose a spike");
                await(test,a,"This result contains boxes only.");
                checkLayers(test,a,"Detected spikes",false,true,false);
                if(evidence) capture(test,a,"spikes");
                clickRow(test,a,"Spike 1");
                await(test,a,"115 × 130 px   ·   Score 83%");
                checkLayers(test,a,"Spikelet detections",true,true,true);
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
                await(test,a,"No detections in this result. No layers to display.");
                checkLayers(test,a,"Spikelet detections",false,false,false);
                verifyGwhs(test,a,fixture,trial,uri,evidence);
                verifyRecordCard(test,a,fixture,uri,evidence);
                FieldDesignPreviewChecks.verify(test,a,fixture,trial,uri,evidence);
                verifyQueueAndSettings(test,a,fixture,trial,uri);
            } finally {
                test.runOnMainSync(() -> {
                    a.db=originalDb; a.project=project; a.library.session=session; a.chinese=chinese;
                    a.review.clear(); a.tab=tab; a.detail=detail; a.draw(false);
                });
                fixture.delete(fixture.photos(1));
            }
        } finally { original.delete(); }
    }

    private static void verifyQueueAndSettings(Instrumentation test, MainActivity a, Store fixture,
                                               long session, Uri uri) throws Exception {
        fixture.add(1,session,uri,Parameters.defaults(Gateway.SPROUT),ImageSettings.HIGH,OriginalLink.retain(a,uri,false));
        long waiting=fixture.photos(1).get(0).id();
        long active=fixture.photos(1).stream().filter(photo -> photo.id()!=waiting).findFirst().get().id();
        for (Store.Photo photo : fixture.photos(1)) {
            if (photo.id() != active && photo.id() != waiting) fixture.state(photo.id(),"done","",0);
        }
        fixture.state(active,"active","",0);
        String scratch="settings-"+java.util.UUID.randomUUID();
        android.content.SharedPreferences prefs=a.getSharedPreferences(scratch,Activity.MODE_PRIVATE);
        prefs.edit().putBoolean("secret",true).putBoolean("autoUpload",false)
                .putBoolean(Upload.CAPTURE_ONLY,false).apply();
        android.content.SharedPreferences previous=a.prefs;
        FutureTask<Void> verify=new FutureTask<>(()->{
            a.prefs=prefs;
            a.project=1; a.library.session=session; a.tab=1; a.detail=0;
            a.draw(false);
            LibraryChecks.check(PreflightChecks.find(a.root,"1 waiting  ·  1 in progress  ·  0 failed")!=null);
            LibraryChecks.check(PreflightChecks.find(a.root,"Upload once · 1 waiting")!=null);
            fixture.state(waiting,"done","",0);
            a.draw(false);
            LibraryChecks.check(PreflightChecks.find(a.root,"Resume unfinished upload")!=null);
            return null;
        });
        try {
            test.runOnMainSync(verify);
            verify.get();
            SettingsMirrorChecks.verifyModelSettings(test,a);
        } finally {
            test.runOnMainSync(()->a.prefs=previous);
            fixture.state(active,"done","",0);
            a.deleteSharedPreferences(scratch);
        }
    }

    private static void verifyRecordCard(Instrumentation test, MainActivity a, Store fixture,
                                         Uri uri, boolean evidence) throws Exception {
        long project=fixture.project(0,"Wheat experiment","EXP1",null,"Session-1");
        long session=fixture.sessions(project).keySet().iterator().next();
        String kind=a.library.kind;
        try {
            fixture.getWritableDatabase().execSQL("UPDATE sqlite_sequence SET seq=61 WHERE name='photos'");
            FieldRoute.install(fixture.getWritableDatabase(),session,java.util.Collections.singletonList(
                    new FieldPlan.Plot("Plot1","{\"block\":\"B2\",\"plot_number\":\"001\"}")));
            fixture.add(project,session,uri,Parameters.profile(),ImageSettings.HIGH,OriginalLink.retain(a,uri,false),
                    null,FieldRoute.current(fixture.getReadableDatabase(),session),false,"record-card",
                    "Leaf rolling",CaptureMetadata.unknown());
            Store.Photo photo=fixture.photos(project).get(0);
            if(photo.id()!=62) throw new AssertionError("Expected a previously used database sequence");
            test.runOnMainSync(()->{
                a.review.clear();
                a.project=project; a.library.session=session; a.library.kind="";
                a.tab=3; a.detail=0; a.draw(false);
            });
            await(test,a,"EXP1-Session-1-Plot1-#1");
            await(test,a,"Block B2 · Plot 001");
            await(test,a,"Leaf rolling");
            FutureTask<Boolean> hierarchy=new FutureTask<>(()->{
                TextView heading=(TextView)PreflightChecks.find(a.root,"EXP1-Session-1-Plot1-#1");
                TextView method=(TextView)PreflightChecks.find(a.root,a.analysisMethod(photo)+"  ·  "+a.date(photo));
                return method!=null && heading.getTextSize()>method.getTextSize();
            });
            test.runOnMainSync(hierarchy);
            if(!hierarchy.get()) throw new AssertionError("Field label should be more prominent than the model");
            if(evidence) capture(test,a,"record-labels");
            verifyLocalCapture(test,a,fixture,uri,project,session,evidence);
        } finally {
            a.library.kind=kind;
            fixture.delete(fixture.photos(project));
        }
    }

    private static void verifyLocalCapture(Instrumentation test, MainActivity a, Store db, Uri uri,
                                           long project, long session, boolean evidence) throws Exception {
        String scratch="capture-"+java.util.UUID.randomUUID();
        android.content.SharedPreferences previous=a.prefs;
        android.content.SharedPreferences prefs=a.getSharedPreferences(scratch,Activity.MODE_PRIVATE);
        db.add(project,session,uri,null,ImageSettings.HIGH,OriginalLink.retain(a,uri,false));
        Store.Photo photo=db.photos(project).get(0);
        try {
            test.runOnMainSync(()->{
                a.prefs=prefs;
                a.tab=0; a.detail=0; a.draw(false);
            });
            await(test,a,"Saved on device  ·  "+a.date(photo));
            if(evidence) capture(test,a,"capture-only");
            FutureTask<Void> check=new FutureTask<>(()->{
                LibraryChecks.check(PreflightChecks.find(a.root,"Capture only").isSelected());
                LibraryChecks.check(a.capture.request()==null && PreflightChecks.find(a.root,"Parameters")==null);
                a.tab=1; a.draw(false);
                LibraryChecks.check(PreflightChecks.find(a.root,photo.trace().displayLabel())==null);
                a.tab=3; a.library.kind="local"; a.draw(false);
                LibraryChecks.check(PreflightChecks.find(a.root,photo.trace().displayLabel())!=null);
                a.detail=photo.id(); a.draw(false);
                LibraryChecks.check(PreflightChecks.find(a.root,"Saved on device")!=null);
                // Recreating the Activity must preserve a local batch even if the global mode changes.
                android.os.Bundle state=new android.os.Bundle();
                state.putBoolean("intakeLocal",true);
                state.putLong("pendingSession",session);
                state.putStringArrayList("pendingIntake",new java.util.ArrayList<>(
                        java.util.Arrays.asList(uri.toString(),uri.toString())));
                prefs.edit().putBoolean(Upload.CAPTURE_ONLY,false).apply();
                PhotoIntake intake=new PhotoIntake(a);
                intake.restore(state);
                android.os.Bundle restored=new android.os.Bundle();
                intake.save(restored);
                LibraryChecks.check(intake.inProgress() && restored.getBoolean("intakeLocal")
                        && !restored.containsKey("model") && restored.getStringArrayList("pendingIntake").size()==2);
                a.tab=0; a.detail=0; a.draw(false);
                LibraryChecks.check(a.capture.request()!=null && PreflightChecks.find(a.root,"0 / 1 analyzed")!=null);
                PreflightChecks.find(a.root,"Capture only").performClick();
                LibraryChecks.check(a.captureOnly() && a.capture.request()==null);
                return null;
            });
            test.runOnMainSync(check);
            check.get();
        } finally {
            test.runOnMainSync(()->{ a.prefs=previous; a.detail=0; });
            a.deleteSharedPreferences(scratch);
        }
    }

    private static void verifyGwhs(Instrumentation test, MainActivity a, Store fixture, long trial,
                                   Uri uri, boolean evidence) throws Exception {
        fixture.add(1,trial,uri,Parameters.profile(),ImageSettings.HIGH,OriginalLink.retain(a,uri,false));
        Store.Photo p=fixture.photos(1).get(0);
        // A 60-column vertical band in the 800 x 1200 oriented synthetic image.
        String geometry="\"bbox\":[300,0,60,1200],\"rle\":{\"size\":[1200,800],\"counts\":\"Pbo:PZV2PdS`0\"}";
        String peduncle="\"idx\":24,\"category\":\"peduncle\",\"score\":0.76,\"bbox\":[600,0,60,1200],"
                +"\"rle\":{\"size\":[1200,800],\"counts\":\"PToe0PZV2PRT5\"}";
        String structure="{\"model\":\""+GwhsProfile.STRUCTURE+"\",\"objects\":[{\"idx\":7,\"category\":\"spikelet_-_terminal\",\"score\":0.92,"+geometry+"},{"+peduncle+"}]}";
        String symptom="{\"model\":\""+GwhsProfile.SYMPTOM+"\",\"objects\":[{\"idx\":81,\"category\":\"Brown-Spikelet\",\"score\":0.8,"+geometry+"}]}";
        Profile.write(p.result(),structure);
        Profile.write(GwhsProfile.symptomFile(p.result()),symptom);
        Profile.write(Profile.summary(p.result()),GwhsProfile.analyze(p.result(),p.w(),p.h()).toString());
        fixture.state(p.id(),"done","",1);
        test.runOnMainSync(()->a.review.open(fixture.find(p.id()),Review.TRAITS));
        await(test,a,"Symptom matches 1 / 1 · 0 ambiguous");
        if(evidence) capture(test,a,"gwhs-traits");
        clickRow(test,a,"Spikelets");
        await(test,a,"Structure · Terminal · 92.0%");
        clickRow(test,a,"Spikelet #7");
        await(test,a,"Symptom #81 · mask IoU 1.00");
        await(test,a,"Symptom · Brown · 80.0%");
        test.runOnMainSync(a::onBackPressed);
        clickRow(test,a,"Image");
        await(test,a,"Tap a target for details. Pinch to zoom.");
        test.runOnMainSync(()->{
            View mask=PreflightChecks.find(a.root,"Mask");
            Overlay overlay=findOverlay(mask.getRootView());
            float scale=Math.min((float)overlay.getWidth()/p.w(),(float)overlay.getHeight()/p.h());
            float x=overlay.getWidth()/2f+(630-p.w()/2f)*scale;
            long time=SystemClock.uptimeMillis();
            for(int action:new int[]{android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP}) {
                android.view.MotionEvent tap=android.view.MotionEvent.obtain(time,time,action,x,overlay.getHeight()/2f,0);
                overlay.dispatchTouchEvent(tap);
                tap.recycle();
            }
        });
        await(test,a,"Peduncle #24");
        await(test,a,"Excluded from the spikelet count.");
        await(test,a,"Pinch to zoom. Drag to inspect details.");
        test.runOnMainSync(()->{
            Overlay overlay=findOverlay(a.root);
            LibraryChecks.check(overlay.data.heads.size()==1 && overlay.data.heads.get(0).idx()==24);
            LibraryChecks.check(overlay.masks.getPixel(630,600)!=0 && overlay.masks.getPixel(330,600)==0);
            CheckBox toggle=(CheckBox)PreflightChecks.find(a.root,"Mask");
            toggle.performClick();
            LibraryChecks.check(!overlay.mask);
            toggle.performClick();
        });
        if(evidence) capture(test,a,"peduncle-mask");
        test.runOnMainSync(a::onBackPressed);
        clickRow(test,a,"Traits");
        await(test,a,"Spikelets 1 · Profiles 1");
        await(test,a,"Peduncles 1 · Unpaired symptom detections 0");
    }

    private static Overlay findOverlay(View view) {
        if(view instanceof Overlay overlay)return overlay;
        if(view instanceof android.view.ViewGroup group)for(int i=0;i<group.getChildCount();i++) {
            Overlay child=findOverlay(group.getChildAt(i));
            if(child!=null)return child;
        }
        return null;
    }

    private static void checkLayers(Instrumentation test, MainActivity a, String description,
                                    boolean mask, boolean boxes, boolean score) throws Exception {
        FutureTask<Void> verify = new FutureTask<>(() -> {
            java.util.ArrayList<View> overlays = new java.util.ArrayList<>();
            a.root.findViewsWithText(overlays,description,View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            Overlay overlay = (Overlay)overlays.get(0);
            String[] labels = {"Mask","Boxes","Score"};
            boolean[] expected = {mask,boxes,score};
            for (int i=0; i<labels.length; i++) {
                CheckBox check = (CheckBox)PreflightChecks.find(a.root,labels[i]);
                if (check == null || check.isEnabled() != expected[i] || check.isChecked() != expected[i])
                    throw new AssertionError("Wrong layer state: "+labels[i]);
                if (expected[i]) {
                    check.performClick();
                    if (overlay.mask != (mask && i!=0) || overlay.box != (boxes && i!=1) || overlay.score != (score && i!=2))
                        throw new AssertionError("Layer toggle affected the wrong overlay: "+labels[i]);
                    check.performClick();
                    if (overlay.mask != mask || overlay.box != boxes || overlay.score != score)
                        throw new AssertionError("Layer was not restored: "+labels[i]);
                }
            }
            return null;
        });
        test.runOnMainSync(verify);
        verify.get();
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
        capture(test,activity,activity.findViewById(android.R.id.content),name);
    }
    static void capture(Instrumentation test, Activity activity, View content, String name) throws Exception {
        test.waitForIdleSync();
        FutureTask<Bitmap> frame=new FutureTask<>(() -> {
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
