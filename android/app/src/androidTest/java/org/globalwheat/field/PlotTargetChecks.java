package org.globalwheat.field;

import android.database.sqlite.SQLiteDatabase;
import java.util.List;

final class PlotTargetChecks {
    static void verify() {
        try (SQLiteDatabase db=SQLiteDatabase.create(null)) {
            db.execSQL("CREATE TABLE photos(id INTEGER PRIMARY KEY,session INTEGER,plot_number TEXT,capture_id INTEGER)");
            FieldRoute.create(db);
            db.execSQL("INSERT INTO session_routes VALUES(3,'old',0,1)");
            db.execSQL("INSERT INTO field_plots VALUES(3,0,'P01','{}')");
            db.execSQL("INSERT INTO photos VALUES(4,3,'P01',NULL),(6,3,'P01',4),(8,9,'P01',NULL)");
            FieldRoute.addProgress(db);
            check(FieldRoute.count(db,3,"P01")==1);

            List<FieldPlan.Plot> plots=FieldPlan.sequential("P","01","2","2");
            FieldRoute.install(db,3,plots);
            FieldRoute.Ticket first=FieldRoute.current(db,3);
            db.beginTransaction(); // A failed photo save must roll back both count and cursor.
            try { FieldRoute.advance(db,3,first,true); }
            finally { db.endTransaction(); }
            check(FieldRoute.count(db,3,"P01")==1 && FieldRoute.current(db,3).equals(first));
            FieldRoute.advance(db,3,first,true);
            FieldRoute.Ticket second=FieldRoute.current(db,3);
            check(second.plot().equals("P02") && FieldRoute.count(db,3,"P01")==2);
            FieldRoute.advance(db,3,second,true);
            check(second.equals(FieldRoute.current(db,3)) && FieldRoute.count(db,3,"P02")==1);

            FieldRoute.edit(db,3,second,FieldPlan.settings(plots.get(1),"3","35","139"));
            try {
                FieldRoute.install(db,3,plots,second.revision());
                throw new AssertionError("A stale replacement must not overwrite a plot edit");
            } catch (IllegalStateException expected) { }
            check(!FieldRoute.seek(db,3,second.revision(),0));
            try {
                FieldRoute.advance(db,3,second,true);
                throw new AssertionError("A capture preview must keep its original plot settings");
            } catch (IllegalStateException expected) { }
            FieldRoute.Ticket edited=FieldRoute.current(db,3);
            FieldRoute.advance(db,3,edited,true);
            FieldRoute.advance(db,3,edited,false);
            check(edited.equals(FieldRoute.current(db,3)) && FieldRoute.count(db,3,"P02")==3);
            FieldRoute.advance(db,3,edited,true);
            check(FieldRoute.current(db,3).index()==2);
            FieldRoute.install(db,3,plots);
            check(FieldRoute.current(db,3).index()==2 && FieldRoute.count(db,3,"P02")==4);
            check(!FieldRoute.seek(db,3,first.revision(),0));
            check(FieldRoute.seek(db,3,FieldRoute.current(db,3).revision(),0));
            check(FieldRoute.stops(db,3).get(0).captured()==2);
        }
    }

    private static void check(boolean passed) {
        if (!passed) throw new AssertionError("Incorrect plot sampling progress");
    }
}
