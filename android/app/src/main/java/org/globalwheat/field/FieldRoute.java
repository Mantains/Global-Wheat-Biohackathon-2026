package org.globalwheat.field;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A ticket binds the previewed position to the transaction that saves the photo. */
final class FieldRoute {
    record Ticket(String revision,int index,int total,String plot,String metadata) {}
    static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE session_routes(session INTEGER PRIMARY KEY,revision TEXT NOT NULL,cursor INTEGER NOT NULL,total INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE field_plots(session INTEGER NOT NULL,pos INTEGER NOT NULL,plot TEXT NOT NULL,metadata TEXT NOT NULL,PRIMARY KEY(session,pos))");
        db.execSQL("CREATE TRIGGER remove_route_plots AFTER DELETE ON session_routes BEGIN DELETE FROM field_plots WHERE session=OLD.session; END");
    }
    static void install(SQLiteDatabase db,long session,List<FieldPlan.Plot> plots) {
        if(plots.isEmpty())throw new IllegalArgumentException("Design contains no plots");
        db.beginTransaction();
        try {
            db.delete("session_routes","session=?",Store.args(session));
            db.execSQL("INSERT INTO session_routes VALUES(?,?,0,?)",new Object[]{session,UUID.randomUUID().toString(),plots.size()});
            try(SQLiteStatement insert=db.compileStatement("INSERT INTO field_plots VALUES(?,?,?,?)")) {
                int pos=0;
                for(FieldPlan.Plot plot:plots) {
                    insert.bindLong(1,session); insert.bindLong(2,pos++);
                    insert.bindString(3,plot.id()); insert.bindString(4,plot.metadata()); insert.executeInsert();
                }
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    static Ticket current(SQLiteDatabase db,long session) {
        String sql="SELECT revision,cursor,total,COALESCE(plot,''),COALESCE(metadata,'') FROM session_routes r "
                +"LEFT JOIN field_plots p ON p.session=r.session AND pos=cursor WHERE r.session=?";
        try(Cursor c=db.rawQuery(sql,Store.args(session))) {
            return c.moveToFirst() ? new Ticket(c.getString(0),c.getInt(1),c.getInt(2),c.getString(3),c.getString(4))
                    : new Ticket("",0,0,"","");
        }
    }
    static void advance(SQLiteDatabase db,long session,Ticket expected,boolean advance) {
        Ticket actual=current(db,session);
        if(!actual.equals(expected)) throw new IllegalStateException("Plot changed after capture");
        if(actual.total()==0)return;
        if(actual.index()>=actual.total())throw new IllegalStateException("All plots completed");
        if(advance)db.execSQL("UPDATE session_routes SET cursor=cursor+1 WHERE session=?",new Object[]{session});
    }
    static void seek(SQLiteDatabase db,long session,int index) {
        if(index<0 || index>=current(db,session).total()) throw new IllegalArgumentException("Invalid plot");
        db.execSQL("UPDATE session_routes SET cursor=? WHERE session=?",new Object[]{index,session});
    }
    static List<FieldPlan.Plot> plots(SQLiteDatabase db,long session) {
        List<FieldPlan.Plot> plots=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT plot,metadata FROM field_plots WHERE session=? ORDER BY pos",Store.args(session))) {
            while(c.moveToNext())plots.add(new FieldPlan.Plot(c.getString(0),c.getString(1)));
        }
        return plots;
    }
}
