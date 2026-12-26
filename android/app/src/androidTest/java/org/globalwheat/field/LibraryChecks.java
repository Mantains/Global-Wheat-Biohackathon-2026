package org.globalwheat.field;

import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import java.util.*;

/** Framework-only checks, using a private in-memory database and nonexistent UUID file names. */
public class LibraryChecks extends Instrumentation {
    private boolean testGallery, folderExportOnly;
    private boolean testSettings, uiEvidence;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        folderExportOnly=args!=null && "true".equals(args.getString("folderExportOnly"));
        testGallery=args!=null && "true".equals(args.getString("gallery"));
        testSettings=args!=null && "true".equals(args.getString("settings"));
        uiEvidence=args!=null && "true".equals(args.getString("uiEvidence"));
        start();
    }
    @Override public void onStart() {
        Bundle report=new Bundle();
        try {
            if (folderExportOnly) {
                ProjectExportFilesChecks.verify(getTargetContext(),uiEvidence);
                report.putString("folderExport",android.os.Build.VERSION.SDK_INT >= 29 ? "passed" : "fixture requires Android 10");
                finish(-1,report);
                return;
            }
            verify(getTargetContext());
            report.putString("library","passed");
            TraceChecks.verify(getTargetContext());
            CaptureNumberChecks.verify(getTargetContext());
            report.putString("trace","passed");
            FieldSamplingChecks.verify(getTargetContext());
            report.putString("fieldSampling","passed");
            CaptureOnlyChecks.verify(getTargetContext());
            report.putString("captureOnly","passed");
            ProjectExportFilesChecks.verify(getTargetContext(),uiEvidence);
            if (android.os.Build.VERSION.SDK_INT >= 29) report.putString("folderExport","passed");
            if(testGallery) {
                GalleryChecks.verify(getTargetContext());
                report.putString("gallery","passed");
            }
            if(testSettings) {
                SettingsMirrorChecks.verify(this,uiEvidence);
                report.putString("settings","passed");
            }
            finish(-1,report);
        }
        catch(Throwable e){android.util.Log.e("WheatFieldChecks","Instrumentation failure",e);report.putString("failure",e.toString());finish(0,report);}
    }
    static void check(boolean value){if(!value)throw new AssertionError();}
    private static void verifyUpgrade(Context context) {
        try (Store helper = new Store(context.getApplicationContext(), null);
             android.database.sqlite.SQLiteDatabase old = android.database.sqlite.SQLiteDatabase.create(null)) {
            old.execSQL("CREATE TABLE photos(id INTEGER PRIMARY KEY, project INTEGER, stamp INTEGER, " +
                    "file TEXT, w INTEGER, h INTEGER, state TEXT, error TEXT, note TEXT, heads INTEGER, " +
                    "model TEXT, params TEXT, session INTEGER, analyzed INTEGER)");
            old.execSQL("INSERT INTO photos VALUES(4,2,100,'fixture.jpg',800,600,'done','','plot',7," +
                    "'sprout2-instance','{}',3,200)");
            helper.onUpgrade(old, 3, 4);
            try (android.database.Cursor row = old.rawQuery(
                    "SELECT id,session,analyzed,heads,note,original_uri,original_hash,long_edge,jpeg_quality FROM photos", null)) {
                check(row.moveToFirst() && row.getLong(0) == 4 && row.getLong(1) == 3 && row.getLong(2) == 200);
                check(row.getInt(3) == 7 && row.getString(4).equals("plot"));
                check(row.getString(5).isEmpty() && row.getString(6).isEmpty());
                check(row.isNull(7) && row.isNull(8) && !row.moveToNext());
            }
            // Simulate the published 1.9 database before the next field collection.
            old.execSQL("CREATE TABLE sessions(id INTEGER PRIMARY KEY AUTOINCREMENT, project INTEGER NOT NULL, name TEXT NOT NULL)");
            old.execSQL("INSERT INTO sessions VALUES (3,2,'Morning')");
            helper.onUpgrade(old, 4, 5);
            try (android.database.Cursor row = old.rawQuery(
                    "SELECT COALESCE(capture_id,id),session,analyzed,heads,note FROM photos WHERE id=4", null)) {
                check(row.moveToFirst() && row.getLong(0) == 4 && row.getLong(1) == 3);
                check(row.getLong(2) == 200 && row.getInt(3) == 7 && row.getString(4).equals("plot"));
            }
            old.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY,name TEXT NOT NULL)");
            old.execSQL("INSERT INTO projects VALUES(2,'Trial')");
            old.execSQL("INSERT INTO photos(id,project,stamp,file,w,h,session,capture_id) VALUES(9,2,500,'repeat.jpg',800,600,3,4)");
            helper.onUpgrade(old,5,6);
            try (android.database.Cursor row = old.rawQuery("SELECT context FROM capture_traces WHERE capture=4",null)) {
                check(row.moveToFirst());
                CaptureTrace migrated=CaptureTrace.read(row.getString(0));
                check(migrated.imageId().length()==36 && !migrated.projectId().isEmpty() && !migrated.sessionId().isEmpty());
                check(migrated.site()==null && migrated.metadata().capturedAt()==0 && migrated.metadata().latitude()==null);
                check(migrated.origin().equals("legacy_at_upgrade") && !row.moveToNext());
                old.delete("photos","id=4",null);
                check(android.database.DatabaseUtils.queryNumEntries(old,"capture_traces")==1);
                old.delete("photos","id=9",null);
                check(android.database.DatabaseUtils.queryNumEntries(old,"capture_traces")==0);
            }
        }
    }

    public static void verify(Context c) {
        verifyUpgrade(c);
        try(Store db=new Store(c.getApplicationContext(),null)) {
            long first=db.sessions(1).keySet().iterator().next();
            long second=db.session(1,0,"Field B");
            long planned=db.session(1,0,"Planted field");
            List<FieldPlan.Plot> design=FieldPlan.sequential("B","01","2","3");
            FieldRoute.install(db.getWritableDatabase(),planned,design);
            String revision=FieldRoute.current(db.getReadableDatabase(),planned).revision();
            check(!db.removeEmpty(1,planned));
            FieldRoute.install(db.getWritableDatabase(),planned,design);
            check(!db.removeSessionWithoutPhotos(1,planned,revision));
            check(FieldRoute.stops(db.getReadableDatabase(),planned).size()==2);
            check(db.removeSessionWithoutPhotos(1,planned,FieldRoute.current(db.getReadableDatabase(),planned).revision()));
            check(FieldRoute.stops(db.getReadableDatabase(),planned).isEmpty());
            long project=db.project(0,"Trial");
            long other=db.sessions(project).keySet().iterator().next();
            for(int i=0;i<3;i++)db.getWritableDatabase().execSQL(
                    "INSERT INTO photos(project,session,file,w,h,stamp,model,params) VALUES(1,?,?,40,60,10,?,?)",
                    new Object[]{first,"test-"+UUID.randomUUID(),Gateway.SPROUT,i==0?Parameters.legacyProfile().json():"{}"});
            List<Store.Photo> targets = Arrays.asList(db.find(2), db.find(3));
            Parameters count = Parameters.defaults("tasselnetv4");
            check(db.updateParameters(targets, count));
            check(db.find(2).state().equals("input") && db.claim(1, new long[]{2,3}) == null);
            check(db.updateParameters(Collections.singletonList(db.find(2)), count.withBoxes("[[1,2,3,4,1]]")));
            check(db.find(2).state().equals("waiting") && db.find(3).state().equals("input"));
            check(db.updateParameters(Arrays.asList(db.find(2),db.find(3)), count));
            check(!db.find(2).options().boxes.isEmpty() && db.find(3).options().boxes.isEmpty());
            check(db.updateParameters(Arrays.asList(db.find(2),db.find(3)), Parameters.defaults(Gateway.SPROUT)));
            Store.Photo initial=db.find(3);
            Parameters mouse=new Parameters(Gateway.SAM,"mouse",0.55,784,64,"","[[2,3,1]]");
            check(db.updateParameters(Collections.singletonList(initial),mouse));
            Store.Photo edited=db.find(3);
            check(edited.options().prompt.equals("mouse") && edited.file().equals(initial.file())
                    && edited.session()==initial.session() && edited.stamp()==initial.stamp());
            check(!db.updateParameters(Collections.singletonList(initial),Parameters.profile()));
            db.state(2,"failed","bad request",0);
            List<Store.Photo> batch=Arrays.asList(edited,db.find(2));
            Parameters laptop=mouse.target("laptop");
            check(db.updateParameters(batch,laptop));
            check(db.find(3).options().points.equals(mouse.points) && db.find(2).options().points.isEmpty());
            check(db.find(2).state().equals("failed") && db.find(2).error().isEmpty());
            check(db.find(3).options().prompt.equals("laptop") && db.find(2).options().size==784);
            batch=Arrays.asList(db.find(3),db.find(2));
            db.state(2,"active","",0);
            check(!db.updateParameters(batch,Parameters.profile()) && db.find(3).equals(batch.get(0)));
            check(!db.updateParameters(Collections.singletonList(db.find(2)),laptop));
            db.state(2,"waiting","",0);
            check(db.updateParameters(Arrays.asList(db.find(2),db.find(3)),Parameters.defaults(Gateway.SPROUT)));
            db.state(1,"done","",8);
            check(!db.updateParameters(Collections.singletonList(db.find(1)),laptop));
            check(db.find(1).analyzed()>10 && db.find(1).kind().equals("profile"));
            check(db.find(2).kind().equals("target:wheat head") && db.find(2).analyzed()==0);
            List<Store.Photo> rows=db.photos(1);
            db.state(2,"active","",0);
            check(!db.delete(rows) && db.photos(1).size()==3);
            check(!db.move(rows,1,second) && db.find(3).session()==first);
            db.state(2,"waiting","",0);
            check(!db.move(rows,1,other));
            check(db.move(rows,1,second) && db.find(1).sessionName().equals("Field B"));
            check(!db.delete(rows));
            check(!db.removeEmpty(1,second) && db.removeEmpty(1,first));
            check(db.move(db.photos(1),project,other) && db.photos(1).isEmpty());
            check(!db.removeEmpty(1,second));
            check(db.find(1).heads()==8 && db.find(1).done());
            List<Store.Photo> snapshot=db.photos(project);
            Map<Long,String> sessions=db.sessions(project);
            check(db.claim(1,new long[]{2})==null);
            check(db.claim(project,new long[]{3}).id()==3);
            check(db.deleteProject(project,db.photos(project),sessions)==0);
            check(db.moveToNewProject(db.photos(project),"Blocked")==0 && db.projects().size()==2);
            db.state(3,"waiting","",0);
            db.note(3,"Changed during confirmation");
            check(db.deleteProject(project,snapshot,sessions)==0);
            long destination=db.moveToNewProject(Collections.singletonList(db.find(3)),"New trial");
            check(destination>0 && db.find(3).project()==destination);
            check(db.claim(project,new long[]{3})==null);
            check(db.deleteProject(project,db.photos(project),sessions)>0);
            check(db.find(1)==null && db.find(2)==null && db.find(3)!=null);
            check(db.sessions(project).isEmpty() && !db.projects().containsKey(project));
            check(db.delete(db.photos(destination)) && db.photos(destination).isEmpty());
            check(db.deleteProject(destination,db.photos(destination),db.sessions(destination))==1);
            long replacement=db.deleteProject(1,db.photos(1),db.sessions(1));
            check(replacement!=1 && db.projects().size()==1 && db.sessions(replacement).size()==1);
        }
        String scratch="test-"+UUID.randomUUID();
        try {
            android.content.SharedPreferences prefs=c.getSharedPreferences(scratch,Context.MODE_PRIVATE);
            check(ModelPicker.visible(prefs).size() == 5);
            check(ModelPicker.selected(prefs,ModelPicker.visible(prefs)).equals(GwhsProfile.STRUCTURE));
            Set<String> selected = new LinkedHashSet<>(Collections.singleton("sprout-l-gwfss"));
            SharedPreferences.Editor editor = prefs.edit();
            ModelPicker.save(prefs, editor, selected);
            editor.apply();
            selected.clear();
            check(ModelPicker.visible(prefs).size() == 1 && prefs.getString("model","").equals("sprout-l-gwfss"));
            check(!Upload.allowed(prefs,true));
            // An upgrade can have a key, an enabled queue and a manual job already waiting.
            prefs.edit().putBoolean("secret",true).putBoolean("autoUpload",true).apply();
            check(Upload.captureOnly(prefs) && !Upload.allowed(prefs,true) && !Upload.allowed(prefs,false));
            prefs.edit().putBoolean(Upload.CAPTURE_ONLY,false).apply();
            check(Upload.allowed(prefs,true) && Upload.allowed(prefs,false));
            prefs.edit().putBoolean("secret",true).putBoolean("autoUpload",false).apply();
            check(!Upload.allowed(prefs,false) && Upload.allowed(prefs,true));
            prefs.edit().putBoolean("paused",true).apply();
            check(!Upload.allowed(prefs,true) && !Upload.allowed(prefs,false));
            prefs.edit().putBoolean("paused",false).putBoolean("autoUpload",true).apply();
            check(Upload.allowed(prefs,false));
            prefs.edit().putBoolean(Upload.CAPTURE_ONLY,true).apply();
            check(!Upload.allowed(prefs,true) && !Upload.allowed(prefs,false) && Upload.automatic(prefs));
            ImagePreferences.LOCAL.save(prefs,ImageSettings.FAST);
            check(ImagePreferences.forRequest(null).read(prefs).equals(ImageSettings.FAST));
            check(ImagePreferences.forRequest(Parameters.profile()).read(prefs).equals(ImageSettings.HIGH));
        }finally{
            c.deleteSharedPreferences(scratch);
        }
    }
}
