package org.globalwheat.field;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.MotionEvent;
import android.webkit.WebView;
import android.graphics.Bitmap;
import android.view.PixelCopy;
import android.view.Window;
import java.io.FileOutputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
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
        IntentFilter picker=new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.addDataType("*/*");
        Instrumentation.ActivityMonitor monitor=test.addMonitor(picker,
                new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(Uri.fromFile(csv))),true);
        boolean allSessions=a.library.all;
        try {
            long sample=fixture.session(1,0,"300-accession trial");
            test.runOnMainSync(()->{a.project=1;a.tab=0;a.detail=0;a.library.session=sample;a.draw(false);});
            click(test,"Preview sample plot map");
            WebView preview=ready(test,"0/900 plots complete");
            check(test,preview,"!currentPlot && el('current').hidden");
            check(test,preview,"el('controls').contains(zoom.getContainer())");
            String overview=js(test,preview,"map.getZoom()");
            js(test,preview,"document.querySelector('.leaflet-control-zoom-in').click()");
            check(test,preview,"map.getZoom()>"+overview);
            js(test,preview,"query.value='acc-027';el('find').click()");
            check(test,preview,"document.querySelectorAll('#matches button').length===3");
            click(test,"Close");
            if(a.field.current(sample).total()!=0)throw new AssertionError("Sample installed a field design");
            roundTripSample(test,a,csv,evidence);
            selectAccession(test,a,sample);
            if(fixture.removeEmpty(1,sample))throw new AssertionError("Deleted a planned session as empty");
            test.runOnMainSync(()->{a.tab=3;a.library.kind=null;a.library.collapsed=false;a.draw(false);});
            click(test,"Plot map");
            ready(test,"0/900 plots complete");
            click(test,"Close");
            Files.write(csv.toPath(),design.getBytes(StandardCharsets.UTF_8));
            test.runOnMainSync(()->{a.project=1;a.tab=0;a.detail=0;a.library.session=session;a.draw(false);});
            click(test,"Import field design");
            click(test,"Choose CSV");
            click(test,"Use design");
            ready(test,"0/6 plots complete");
            click(test,"Close");
            for(int i=0;i<2;i++) {
                FieldRoute.Ticket plot=FieldRoute.current(fixture.getReadableDatabase(),session);
                fixture.add(1,session,image,Parameters.profile(),ImageSettings.HIGH,OriginalLink.retain(a,image,false),
                        null,plot,true,UUID.randomUUID().toString());
            }
            FieldRoute.Ticket current=FieldRoute.current(fixture.getReadableDatabase(),session);
            if(!current.plot().equals("002"))throw new AssertionError("Unexpected active plot");
            test.runOnMainSync(()->a.draw(false));
            click(test,"Plot map");
            WebView web=ready(test,"1/6 plots complete");
            check(test,web,"el('selection').textContent.includes('002') && el('selection').textContent.includes('1/2')");
            if(evidence)capture(test,a,"field-design");
            click(test,"Close");
            test.runOnMainSync(()->{a.tab=2;a.draw(false);});
            click(test,"Plot map");
            ready(test,"1/6 plots complete");
            click(test,"Close");
            long other=fixture.session(1,0,"Evening plots");
            java.util.List<FieldPlan.Plot> large=new java.util.ArrayList<>();
            for(int i=0;i<12000;i++) {
                String metadata="{\"block\":\"B"+(1+i/100)+"\",\"row\":"+(1+i%100/10)+",\"column\":"+(1+i%10)
                        +",\"plot_number\":\""+(1+i%100)+"\",\"target_images\":2}";
                large.add(new FieldPlan.Plot("E"+(i+1),metadata));
            }
            FieldRoute.install(fixture.getWritableDatabase(),other,large);
            test.runOnMainSync(()->{a.library.all=true;a.draw(false);});
            click(test,"Plot map");
            View evening=find(test,"Evening plots");
            test.runOnMainSync(()->{
                View parent=evening;
                while(!(parent instanceof android.widget.ListView))parent=(View)parent.getParent();
                android.widget.ListView choices=(android.widget.ListView)parent;
                choices.performItemClick(evening,choices.getPositionForView(evening),0);
            });
            long start=SystemClock.elapsedRealtime();
            WebView big=ready(test,"0/12000 plots complete");
            android.util.Log.i("WheatFieldChecks","12,000-plot map ready in "+(SystemClock.elapsedRealtime()-start)+" ms; canvas tiles "+js(test,big,"document.querySelectorAll('canvas.leaflet-tile').length"));
            check(test,big,"field.byId.size===12000 && map.touchZoom.enabled() && map.dragging.enabled()");
            String fitZoom=js(test,big,"map.getZoom()");
            check(test,big,"map.getZoom()<0 && document.querySelectorAll('canvas.leaflet-tile').length<100");
            pinch(test,big);
            check(test,big,"map.getZoom()>"+fitZoom);
            js(test,big,"document.querySelector('#fit').click()");
            check(test,big,"map.getZoom()==="+fitZoom);
            js(test,big,"query.value='100';el('find').click()");
            check(test,big,"document.querySelectorAll('#matches button').length>1");
            js(test,big,"query.value='E12000';el('find').click()");
            check(test,big,"el('selection').textContent.includes('E12000') && el('selection').textContent.includes('Block B120') && map.getZoom()>=0");
            awaitFrame(test,big);
            // Real screen tap on the adjacent tile. Leaflet handles the touch and spatial lookup.
            String point=js(test,big,"(()=>{const q=map.latLngToContainerPoint(center(field.byId.get('E11999'))), r=el('map').getBoundingClientRect();return [(q.x+r.left)/innerWidth,(q.y+r.top)/innerHeight]})()");
            org.json.JSONArray xy=new org.json.JSONArray(point);
            float x=(float)xy.getDouble(0)*big.getWidth(), y=(float)xy.getDouble(1)*big.getHeight();
            touch(test,big,x,y,0);
            check(test,big,"el('selection').textContent.includes('E11999')");
            if(evidence)capture(test,a,"field-map-detail");
            String oldCenter=js(test,big,"map.getCenter().lng");
            touch(test,big,big.getWidth()/2f,big.getHeight()/2f,100);
            check(test,big,"Math.abs(map.getCenter().lng-("+oldCenter+"))>5");
            js(test,big,"el('current').click()");
            check(test,big,"el('selection').textContent.includes('(E1)')");
            js(test,big,"el('fit').click()");
            check(test,big,"map.getZoom()==="+fitZoom);
            if(evidence)capture(test,a,"field-map-overview");
            click(test,"Close");
            if(a.library.session!=session)throw new AssertionError("Review changed the collection session");
            if(!current.equals(FieldRoute.current(fixture.getReadableDatabase(),session)))
                throw new AssertionError("Preview changed the sampling route");
        } finally {test.runOnMainSync(()->a.library.all=allSessions);test.removeMonitor(monitor);csv.delete();}
    }

    private static void selectAccession(Instrumentation test, MainActivity a, long session) throws Exception {
        click(test,"Choose plot");
        View window=find(test,a.getString(android.R.string.cancel)).getRootView();
        test.runOnMainSync(()->{
            android.widget.SearchView search=window.findViewWithTag("plot-search");
            search.setQuery("acc-027",false);
        });
        long deadline=SystemClock.elapsedRealtime()+10000;
        while(SystemClock.elapsedRealtime()<deadline) {
            FutureTask<Boolean> choose=new FutureTask<>(()->{
                android.widget.ListView list=window.findViewWithTag("plot-results");
                if(!list.isEnabled() || list.getCount()!=3 || list.getChildCount()<2)return false;
                return list.performItemClick(list.getChildAt(1),1,list.getItemIdAtPosition(1));
            });
            test.runOnMainSync(choose);
            if(choose.get()) {
                if(!a.field.current(session).plot().equals("B2-P158"))
                    throw new AssertionError("Filtered choice changed the wrong plot");
                return;
            }
            SystemClock.sleep(60);
        }
        throw new AssertionError("Could not select the second plot for ACC-027");
    }

    private static void roundTripSample(Instrumentation test,MainActivity a,File csv,boolean evidence) throws Exception {
        IntentFilter picker=new IntentFilter(Intent.ACTION_CREATE_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.addDataType("text/csv");
        Instrumentation.ActivityMonitor save=test.addMonitor(picker,
                new Instrumentation.ActivityResult(Activity.RESULT_OK,new Intent().setData(Uri.fromFile(csv))),true);
        try {
            click(test,"Import field design");
            click(test,"Save sample CSV");
            byte[] expected;
            try(java.io.InputStream input=a.getAssets().open("field-design.csv")) {
                java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
                byte[] buffer=new byte[4096];
                for(int n;(n=input.read(buffer))!=-1;)bytes.write(buffer,0,n);
                expected=bytes.toByteArray();
            }
            long deadline=SystemClock.elapsedRealtime()+5000;
            while(csv.length()<expected.length && SystemClock.elapsedRealtime()<deadline) SystemClock.sleep(30);
            if(!java.util.Arrays.equals(expected,Files.readAllBytes(csv.toPath())))throw new AssertionError("Incomplete sample export");
            click(test,"Import field design");
            click(test,"Choose CSV");
            click(test,"Use design");
            WebView web=ready(test,"0/900 plots complete");
            check(test,web,"field.plots.every(p=>p.target===3 && p.accession) && field.byId.size===900");
            check(test,web,"field.blockTree.all().length===3 && field.blockTree.all().every(b=>b.block.positioned && b.block.plots.length===300 && new Set(b.block.plots.map(p=>p.accession)).size===300)");
            check(test,web,"el('selection').textContent.includes('0/3') && el('selection').textContent.includes('ACC-027')");
            if(evidence)capture(test,a,"field-map-sample");
            click(test,"Close");
        } finally {test.removeMonitor(save);}
    }

    private static WebView ready(Instrumentation test,String summary) throws Exception {
        View close=find(test,"Close");
        FutureTask<WebView> lookup=new FutureTask<>(()->close.getRootView().findViewWithTag("field-design-preview"));
        test.runOnMainSync(lookup);
        WebView web=lookup.get();
        check(test,web,"typeof field !== 'undefined' && !!field && el('summary').textContent==='"+summary
                +"' && document.querySelector('canvas.leaflet-tile')!==null");
        return web;
    }

    private static String js(Instrumentation test,WebView web,String script) throws Exception {
        CompletableFuture<String> result=new CompletableFuture<>();
        test.runOnMainSync(()->web.evaluateJavascript(script,result::complete));
        return result.get(5,TimeUnit.SECONDS);
    }

    private static void check(Instrumentation test,WebView web,String condition) throws Exception {
        long deadline=SystemClock.elapsedRealtime()+15000;
        do {
            if("true".equals(js(test,web,condition)))return;
            SystemClock.sleep(80);
        } while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError(condition+"; visible map text: "+js(test,web,"document.body.innerText.slice(0,600)"));
    }

    private static void touch(Instrumentation test,WebView web,float x,float y,float drag) {
        long down=SystemClock.uptimeMillis();
        for(int step=0;step<=6;step++) {
            int action=step==0?MotionEvent.ACTION_DOWN:step==6?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
            MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x+drag*step/6,y,0);
            event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
            test.runOnMainSync(()->web.dispatchTouchEvent(event));
            event.recycle();
            SystemClock.sleep(20);
        }
    }

    private static void awaitFrame(Instrumentation test, WebView web) throws Exception {
        CompletableFuture<Void> rendered=new CompletableFuture<>();
        test.runOnMainSync(()->web.postVisualStateCallback(1,new WebView.VisualStateCallback() {
            @Override public void onComplete(long requestId) { rendered.complete(null); }
        }));
        rendered.get(5,TimeUnit.SECONDS);
    }

    private static void pinch(Instrumentation test,WebView web) {
        long down=SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[2];
        for(int i=0;i<2;i++) {
            props[i]=new MotionEvent.PointerProperties();
            props[i].id=i;
            props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            coords[i]=new MotionEvent.PointerCoords();
            coords[i].pressure=1;
            coords[i].size=1;
            coords[i].y=web.getHeight()/2f;
        }
        for(int step=0;step<=12;step++) {
            int fingers=step==0||step==12?1:2;
            int action=switch(step) {
                case 0 -> MotionEvent.ACTION_DOWN;
                case 1 -> MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                case 11 -> MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
                case 12 -> MotionEvent.ACTION_UP;
                default -> MotionEvent.ACTION_MOVE;
            };
            float radius=web.getWidth()*(0.05f+Math.min(step,10)*0.018f);
            coords[0].x=web.getWidth()/2f-radius;
            coords[1].x=web.getWidth()/2f+radius;
            MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,fingers,props,coords,0,0,1,1,0,0,
                    android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
            test.runOnMainSync(()->web.dispatchTouchEvent(event));
            event.recycle();
            SystemClock.sleep(30);
        }
        SystemClock.sleep(350);
    }

    private static void capture(Instrumentation test,MainActivity a,String name) throws Exception {
        SystemClock.sleep(400);
        CompletableFuture<Bitmap> frame=new CompletableFuture<>();
        test.runOnMainSync(()->{
            android.app.DialogFragment dialog=(android.app.DialogFragment)a.getFragmentManager().findFragmentByTag("field-design-preview");
            Window window=dialog.getDialog().getWindow();
            View view=window.getDecorView();
            Bitmap bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
            PixelCopy.request(window,bitmap,status->{
                if(status==PixelCopy.SUCCESS)frame.complete(bitmap);
                else frame.completeExceptionally(new IllegalStateException("PixelCopy "+status));
            },view.getHandler());
        });
        Bitmap bitmap=frame.get(5,TimeUnit.SECONDS);
        try(FileOutputStream file=new FileOutputStream(new File(a.getCacheDir(),"review-ui-"+name+".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,file);
        } finally { bitmap.recycle(); }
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
