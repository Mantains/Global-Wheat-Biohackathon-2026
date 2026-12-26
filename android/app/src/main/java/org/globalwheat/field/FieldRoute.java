package org.globalwheat.field;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A ticket binds the previewed position to the transaction that saves the photo. */
final class FieldRoute {
    record Ticket(String revision,int index,int total,String plot,String metadata) {}
    record Stop(FieldPlan.Plot plot,int captured) {}
    static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE session_routes(session INTEGER PRIMARY KEY,revision TEXT NOT NULL,cursor INTEGER NOT NULL,total INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE field_plots(session INTEGER NOT NULL,pos INTEGER NOT NULL,plot TEXT NOT NULL,metadata TEXT NOT NULL,PRIMARY KEY(session,pos))");
        db.execSQL("CREATE TRIGGER remove_route_plots AFTER DELETE ON session_routes BEGIN DELETE FROM field_plots WHERE session=OLD.session; END");
    }

    static void addProgress(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE field_plots ADD COLUMN captured INTEGER NOT NULL DEFAULT 0");
        db.execSQL("CREATE UNIQUE INDEX route_plot_id ON field_plots(session,plot)");
        // Recover distinct captures (including surviving reruns) from the previous schema.
        db.execSQL("CREATE INDEX photo_session_plot ON photos(session,plot_number)");
        db.execSQL("UPDATE field_plots SET captured=(SELECT COUNT(DISTINCT COALESCE(capture_id,id)) FROM photos "
                + "WHERE photos.session=field_plots.session AND plot_number=field_plots.plot)");
    }

    static void install(SQLiteDatabase db,long session,List<FieldPlan.Plot> plots) {
        install(db,session,plots,current(db,session).revision());
    }

    static void install(SQLiteDatabase db,long session,List<FieldPlan.Plot> plots,String expectedRevision) {
        if(plots.isEmpty())throw new IllegalArgumentException("Design contains no plots");
        db.beginTransaction();
        try {
            if(!current(db,session).revision().equals(expectedRevision))
                throw new IllegalStateException("Field design changed");
            Map<String,Integer> counts = new HashMap<>();
            try (Cursor rows = db.rawQuery("SELECT plot,captured FROM field_plots WHERE session=? AND captured>0",Store.args(session))) {
                while (rows.moveToNext()) counts.put(rows.getString(0),rows.getInt(1));
            }
            db.delete("session_routes","session=?",Store.args(session));
            db.execSQL("INSERT INTO session_routes VALUES(?,?,0,?)",new Object[]{session,UUID.randomUUID().toString(),plots.size()});
            int next = plots.size();
            try(SQLiteStatement insert=db.compileStatement("INSERT INTO field_plots(session,pos,plot,metadata,captured) VALUES(?,?,?,?,?)")) {
                for(int pos=0; pos<plots.size(); pos++) {
                    FieldPlan.Plot plot=plots.get(pos);
                    int saved=counts.getOrDefault(plot.id(),0);
                    insert.bindLong(1,session); insert.bindLong(2,pos);
                    insert.bindString(3,plot.id()); insert.bindString(4,plot.metadata()); insert.bindLong(5,saved);
                    insert.executeInsert();
                    if (next==plots.size() && saved<plot.target()) next=pos;
                }
            }
            cursor(db,session,next);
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
    static int count(SQLiteDatabase db,long session,String plot) {
        try(Cursor c=db.rawQuery("SELECT captured FROM field_plots WHERE session=? AND plot=?",new String[]{Long.toString(session),plot})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }
    static void advance(SQLiteDatabase db,long session,Ticket expected,boolean advance) {
        Ticket actual=current(db,session);
        if(!actual.equals(expected)) throw new IllegalStateException("Plot changed after capture");
        if(actual.total()==0)return;
        if(actual.index()>=actual.total())throw new IllegalStateException("All plots completed");
        db.execSQL("UPDATE field_plots SET captured=captured+1 WHERE session=? AND pos=?",new Object[]{session,actual.index()});
        if(advance && count(db,session,actual.plot())>=FieldPlan.target(actual.metadata())) {
            int next=nextIncomplete(db,session,actual.index()+1,actual.total());
            if(next==actual.total()) next=nextIncomplete(db,session,0,actual.total());
            cursor(db,session,next);
        }
    }
    private static int nextIncomplete(SQLiteDatabase db,long session,int start,int total) {
        try(Cursor c=db.rawQuery("SELECT pos,metadata,captured FROM field_plots WHERE session=? AND pos>=? ORDER BY pos",
                new String[]{Long.toString(session),Integer.toString(start)})) {
            while(c.moveToNext()) if(c.getInt(2)<FieldPlan.target(c.getString(1))) return c.getInt(0);
        }
        return total;
    }
    private static void cursor(SQLiteDatabase db,long session,int index) {
        db.execSQL("UPDATE session_routes SET cursor=? WHERE session=?",new Object[]{index,session});
    }
    static boolean seek(SQLiteDatabase db,long session,String revision,int index) {
        if(index<0) return false;
        ContentValues values=new ContentValues();
        values.put("cursor",index);
        return db.update("session_routes",values,"session=? AND revision=? AND total>?",
                new String[]{Long.toString(session),revision,Integer.toString(index)})==1;
    }
    static void edit(SQLiteDatabase db,long session,Ticket expected, FieldPlan.Plot updated) {
        db.beginTransaction();
        try {
            if(!expected.equals(current(db,session)) || expected.plot().isEmpty() || !expected.plot().equals(updated.id()))
                throw new IllegalStateException("Plot changed while editing");
            db.execSQL("UPDATE field_plots SET metadata=? WHERE session=? AND pos=?",new Object[]{updated.metadata(),session,expected.index()});
            db.execSQL("UPDATE session_routes SET revision=? WHERE session=?",new Object[]{UUID.randomUUID().toString(),session});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }
    static Map<Long,String> plannedSessions(SQLiteDatabase db,long project) {
        Map<Long,String> sessions=new java.util.LinkedHashMap<>();
        try(Cursor c=db.rawQuery("SELECT s.id,s.name FROM sessions s JOIN session_routes r ON s.id=r.session "
                +"WHERE s.project=? AND r.total>0 ORDER BY s.id DESC",Store.args(project))) {
            while(c.moveToNext())sessions.put(c.getLong(0),c.getString(1));
        }
        return sessions;
    }

    static List<Stop> stops(SQLiteDatabase db,long session) {
        List<Stop> plots=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT plot,metadata,captured FROM field_plots WHERE session=? ORDER BY pos",Store.args(session))) {
            while(c.moveToNext())plots.add(new Stop(new FieldPlan.Plot(c.getString(0),c.getString(1)),c.getInt(2)));
        }
        return plots;
    }
}
