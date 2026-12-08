package org.globalwheat.field;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import java.util.*;

/** Framework-only checks, using a private in-memory database and nonexistent UUID file names. */
public class LibraryChecks extends Instrumentation {
    @Override public void onCreate(Bundle args) {super.onCreate(args);start();}
    @Override public void onStart() {
        Bundle report=new Bundle();
        try {verify(getTargetContext());report.putString("library","passed");finish(-1,report);}
        catch(Throwable e){report.putString("failure",e.toString());finish(0,report);}
    }
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void verify(Context c) {
        try(Store db=new Store(c.getApplicationContext(),null)) {
            long first=db.sessions(1).keySet().iterator().next();
            long second=db.session(1,0,"Field B");
            long project=db.project(0,"Trial");
            long other=db.sessions(project).keySet().iterator().next();
            for(int i=0;i<3;i++)db.getWritableDatabase().execSQL(
                    "INSERT INTO photos(project,session,file,w,h,stamp,model,params) VALUES(1,?,?,40,60,10,?,?)",
                    new Object[]{first,"test-"+UUID.randomUUID(),Gateway.SPROUT,i==0?Parameters.profile().json():"{}"});
            db.state(1,"done","",8);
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
            check(!Upload.allowed(prefs,true));
            prefs.edit().putBoolean("secret",true).putBoolean("autoUpload",false).apply();
            check(!Upload.allowed(prefs,false) && Upload.allowed(prefs,true));
            prefs.edit().putBoolean("paused",true).apply();
            check(!Upload.allowed(prefs,true) && !Upload.allowed(prefs,false));
            prefs.edit().putBoolean("paused",false).putBoolean("autoUpload",true).apply();
            check(Upload.allowed(prefs,false));
        }finally{
            c.deleteSharedPreferences(scratch);
        }
    }
}
