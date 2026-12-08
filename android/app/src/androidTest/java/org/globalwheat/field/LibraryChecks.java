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
            check(db.delete(db.photos(project)) && db.photos(project).isEmpty());
        }
    }
}
