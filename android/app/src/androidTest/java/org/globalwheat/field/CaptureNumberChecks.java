package org.globalwheat.field;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;

/** A full library delete can reuse a display number while prior gallery and ZIP images remain distinct. */
final class CaptureNumberChecks {
    static void verify(Context context) throws Exception {
        verifyMigration();
        File file=FieldSamplingChecks.rotatedOriginal(context);
        Uri uri=Uri.fromFile(file);
        try (Store db=new Store(context.getApplicationContext(),null)) {
            long project=db.project(0,"Wheat experiment","E1",null,"S1");
            long session=db.sessions(project).keySet().iterator().next();
            FieldRoute.install(db.getWritableDatabase(),session, Arrays.asList(
                    new FieldPlan.Plot("P1","{}"),new FieldPlan.Plot("P2","{}")));
            FieldRoute.Ticket first=FieldRoute.current(db.getReadableDatabase(),session);
            String token=UUID.randomUUID().toString();
            Store.Photo one=save(db,project,session,first,uri,token);
            check(one.trace().displayLabel().equals("E1-S1-P1-#1"));
            check(db.albumDisplayName(file).equals(one.trace().imageStem()+".jpg"));
            check(save(db,project,session,first,uri,token).equals(one));
            Store.Photo two=save(db,project,session,first,uri,UUID.randomUUID().toString());
            check(two.trace().captureNumber()==2);
            check(db.delete(Collections.singletonList(two)));
            Store.Photo three=save(db,project,session,first,uri,UUID.randomUUID().toString());
            check(three.trace().captureNumber()==3);
            // A reanalysis stored in a different project still owns its original capture number.
            long repeat=db.rerun(one,Parameters.profile(),null);
            Store.Photo rerun=db.find(repeat);
            long other=db.moveToNewProject(Collections.singletonList(rerun),"Other");
            check(other!=0 && db.find(repeat).trace().equals(one.trace()));
            check(db.delete(Arrays.asList(one,three)));
            Store.Photo four=save(db,project,session,first,uri,UUID.randomUUID().toString());
            check(four.trace().captureNumber()==4);
            check(db.delete(Arrays.asList(db.find(repeat),four)));
            Store.Photo fresh=save(db,project,session,first,uri,UUID.randomUUID().toString());
            check(fresh.trace().displayLabel().equals(one.trace().displayLabel()));
            check(!fresh.trace().imageStem().equals(one.trace().imageStem()) && fresh.id()>one.id());
            check(FieldRoute.seek(db.getWritableDatabase(),session,first.revision(),1));
            FieldRoute.Ticket second=FieldRoute.current(db.getReadableDatabase(),session);
            Store.Photo nextPlot=save(db,project,session,second,uri,UUID.randomUUID().toString());
            check(nextPlot.trace().displayLabel().equals("E1-S1-P2-#1"));
            check(db.delete(Arrays.asList(fresh,nextPlot)));
        } finally { file.delete(); }
    }

    private static Store.Photo save(Store db,long project,long session,FieldRoute.Ticket ticket,Uri source,String token)
            throws java.io.IOException {
        db.add(project,session,source,Parameters.profile(),ImageSettings.FAST,OriginalLink.retain(db.app,source,false),
                null,ticket,false,token);
        return db.photos(project).get(0);
    }

    private static void verifyMigration() {
        try(SQLiteDatabase db=SQLiteDatabase.create(null)) {
            db.execSQL("CREATE TABLE capture_traces(capture INTEGER PRIMARY KEY, context TEXT NOT NULL)");
            db.beginTransaction();
            try {
                for(long id : new long[]{62,14,90}) {
                    String meta=CaptureTrace.legacy("old-"+id,"EXP","S",id==90?"P2":"P1","{}").pack();
                    db.execSQL("INSERT INTO capture_traces VALUES(?,?)",new Object[]{id,meta});
                }
                CaptureNumbers.migrate(db);
                try(Cursor c=db.rawQuery("SELECT context FROM capture_traces ORDER BY capture",null)) {
                    for(long number : new long[]{1,2,1}) {
                        check(c.moveToNext() && CaptureTrace.read(c.getString(0)).captureNumber()==number);
                    }
                }
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
        }
    }

    private static void check(boolean expected) {
        if(!expected) throw new AssertionError("Capture numbering regression");
    }
}
