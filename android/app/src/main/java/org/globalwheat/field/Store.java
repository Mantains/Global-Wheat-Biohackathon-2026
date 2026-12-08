package org.globalwheat.field;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.graphics.*;
import android.net.Uri;
import java.io.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    private static Store instance;
    final android.app.Application app;
    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext(),"field.db");
        return instance;
    }
    Store(Context c,String databaseName) {
        super(c,databaseName,null,3);
        app = (android.app.Application)c;
    }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        db.execSQL("INSERT INTO projects VALUES(1,'First project')");
        db.execSQL("CREATE TABLE photos(id INTEGER PRIMARY KEY AUTOINCREMENT, project INTEGER, stamp INTEGER, " +
                "file TEXT, w INTEGER, h INTEGER, state TEXT DEFAULT 'waiting', error TEXT DEFAULT '', " +
                "note TEXT DEFAULT '', heads INTEGER DEFAULT 0, model TEXT, params TEXT NOT NULL DEFAULT '{}')");
        db.execSQL("CREATE INDEX photo_project ON photos(project,id)");
        addSessions(db);
    }
    public void onUpgrade(SQLiteDatabase db,int before,int after) {
        if(before<2) db.execSQL("ALTER TABLE photos ADD COLUMN params TEXT NOT NULL DEFAULT '{}'");
        if(before<3)addSessions(db);
    }
    private static void addSessions(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sessions(id INTEGER PRIMARY KEY AUTOINCREMENT, project INTEGER NOT NULL, name TEXT NOT NULL)");
        db.execSQL("INSERT INTO sessions(project,name) SELECT id,'Session 1' FROM projects");
        db.execSQL("ALTER TABLE photos ADD COLUMN session INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE photos ADD COLUMN analyzed INTEGER");
        db.execSQL("UPDATE photos SET session=(SELECT id FROM sessions WHERE project=photos.project)");
        db.execSQL("CREATE INDEX photo_session ON photos(session,id)");
    }
    Map<Long,String> sessions(long project) {
        Map<Long,String> map=new LinkedHashMap<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,name FROM sessions WHERE project=? ORDER BY id DESC",args(project))) {
            while(c.moveToNext())map.put(c.getLong(0),c.getString(1));
        }
        return map;
    }
    synchronized long session(long project,long id,String name) {
        ContentValues values=new ContentValues();
        values.put("name",name);values.put("project",project);
        if(id==0)return getWritableDatabase().insertOrThrow("sessions",null,values);
        getWritableDatabase().update("sessions",values,"id=? AND project=?",new String[]{""+id,""+project});
        return id;
    }
    synchronized boolean removeEmpty(long project,long id) {
        return getWritableDatabase().delete("sessions","id=? AND project=? AND NOT EXISTS (SELECT 1 FROM photos WHERE session=?) AND (SELECT count(*) FROM sessions WHERE project=?)>1",
                new String[]{""+id,""+project,""+id,""+project})==1;
    }
    synchronized long moveToNewProject(List<Photo> items,String name) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            long id=project(0,name);
            if(!move(items,id,sessions(id).keySet().iterator().next()))return 0;
            db.setTransactionSuccessful();
            return id;
        }finally{db.endTransaction();}
    }
    synchronized boolean move(List<Photo> items,long project,long session) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            if(!sessions(project).containsKey(session))return false;
            ContentValues values=new ContentValues();values.put("project",project);values.put("session",session);
            for(Photo p:items)if(db.update("photos",values,"id=? AND session=? AND state!='active'",
                    new String[]{""+p.id(),""+p.session()})!=1)return false;
            db.setTransactionSuccessful();
            return true;
        }finally{db.endTransaction();}
    }
    record Photo(long id, long project, long stamp, File file, int w, int h, String state,
                 String error, String note, int heads, String model, String params,long session,String sessionName,long analyzed) {
        String kind(){return full()?"profile":"target:"+options().group();}
        Parameters options() { return Parameters.read(model,params); }
        File result() { return new File(file.getParentFile(),file.getName()+".json"); }
        boolean full() { return options().full; }
        // A resumable profile always saves its first pass at result(). Keep it intact.
        boolean editable() { return (state.equals("waiting") || state.equals("failed")) && !result().exists(); }
        boolean done() { return state.equals("done"); }
    }
    Map<Long,String> projects() {
        Map<Long,String> items = new LinkedHashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM projects ORDER BY id DESC",null)) {
            while(c.moveToNext()) items.put(c.getLong(0), c.getString(1));
        }
        return items;
    }
    synchronized long project(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        if(id == 0) {
            SQLiteDatabase db=getWritableDatabase();
            db.beginTransaction();
            try {
                long created=db.insertOrThrow("projects",null,v);
                session(created,0,"Session 1");
                db.setTransactionSuccessful();
                return created;
            }finally{db.endTransaction();}
        }
        getWritableDatabase().update("projects",v,"id=?",args(id));
        return id;
    }
    // Refuse to delete a different set of photos than the one the user confirmed.
    synchronized long deleteProject(long id,List<Photo> confirmed,Map<Long,String> batches) {
        SQLiteDatabase db=getWritableDatabase();
        long next;
        db.beginTransaction();
        try {
            Map<Long,String> all=projects();
            if(!all.containsKey(id) || !sessions(id).equals(batches) || !photos(id).equals(confirmed)
                    || confirmed.stream().anyMatch(p->p.state().equals("active")))return 0;
            all.remove(id);
            next=all.isEmpty()?project(0,"First project"):all.keySet().iterator().next();
            db.delete("photos","project=?",args(id));
            db.delete("sessions","project=?",args(id));
            if(db.delete("projects","id=?",args(id))!=1)return 0;
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        removeFiles(confirmed);
        return next;
    }
    static String[] args(long id) { return new String[]{Long.toString(id)}; }
    List<Photo> photos(long project) {
        return query("project=? ORDER BY id DESC",project);
    }
    Photo find(long id) {
        List<Photo> list = query("id=?",id);
        return list.isEmpty() ? null : list.get(0);
    }
    private List<Photo> query(String where, long id) {
        List<Photo> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT photos.*, (SELECT name FROM sessions WHERE id=photos.session) FROM photos WHERE "+where,args(id))) {
            while(c.moveToNext()) list.add(new Photo(c.getLong(0), c.getLong(1), c.getLong(2),
                    new File(app.getFilesDir(),c.getString(3)),c.getInt(4),c.getInt(5),c.getString(6),
                    c.getString(7),c.getString(8),c.getInt(9),c.getString(10),c.getString(11),c.getLong(12),c.getString(14),c.getLong(13)));
        }
        return list;
    }
    void state(long id, String status, String error, int heads) {
        getWritableDatabase().execSQL("UPDATE photos SET state=?,error=?,heads=?,analyzed=? WHERE id=?",
                new Object[]{status,error,heads,"done".equals(status)?System.currentTimeMillis():null,id});
    }
    void note(long id,String note) {
        getWritableDatabase().execSQL("UPDATE photos SET note=? WHERE id=?", new Object[]{note,id});
    }
    // Serialize with claim(). Reject the entire edit if the queue or another action changed a row.
    synchronized boolean updateParameters(List<Photo> items,Parameters options) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            for(Photo p:items) {
                if(!p.equals(find(p.id())) || !p.editable())return false;
                Parameters next=options;
                if(items.size()>1 && Gateway.SAM.equals(options.model)) {
                    Parameters previous=p.options();
                    next=new Parameters(options.model,options.prompt,options.threshold,options.size,options.limit,
                            previous.boxes,previous.points);
                }
                String json=next.json();
                if(p.model().equals(next.model) && p.options().json().equals(json))continue;
                ContentValues values=new ContentValues();
                values.put("model",next.model);
                values.put("params",json);
                values.put("error","");
                if(db.update("photos",values,"id=?",args(p.id()))!=1)return false;
            }
            db.setTransactionSuccessful();
            return true;
        }finally{db.endTransaction();}
    }
    synchronized boolean delete(List<Photo> items) {
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            for(Photo p:items)if(db.delete("photos","id=? AND session=? AND state!='active'",
                    new String[]{""+p.id(),""+p.session()})!=1)return false;
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        removeFiles(items);
        return true;
    }
    private void removeFiles(List<Photo> items) {
        for(Photo p:items) {
            p.file().delete();
            Profile.remove(p.result());
        }
    }
    synchronized Photo claim(long project,long[] ids) {
        // IDs are primitive longs from a single manual upload request, never text input.
        String scope="id>?";
        if(ids!=null) {
            if(ids.length==0)return null;
            StringJoiner values=new StringJoiner(",");
            for(long id:ids)values.add(Long.toString(id));
            scope="project=? AND id IN ("+values+")";
        }
        List<Photo> list=query("state IN ('waiting','active') AND "+scope+" ORDER BY id LIMIT 1",ids==null?0:project);
        if(list.isEmpty())return null;
        Photo p=list.get(0);
        state(p.id(),"active","",0);
        return p;
    }
    synchronized long rerun(Photo source, Parameters options) throws IOException {
        Photo current=find(source.id());
        if(current==null || current.session()!=source.session())throw new IOException("Record removed");
        File file=File.createTempFile("field_",".jpg",app.getFilesDir());
        try {
            java.nio.file.Files.copy(source.file().toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ContentValues v=new ContentValues();
            v.put("project",source.project());
            v.put("session",source.session());
            v.put("stamp",System.currentTimeMillis());
            v.put("w",source.w());
            v.put("h",source.h());
            v.put("model",options.model);
            v.put("params",options.json());
            v.put("file",file.getName());
            v.put("note",(options.full?"Profile of #":"Repeat of #")+source.id()+(source.note().isEmpty()?"":"  "+source.note()));
            return getWritableDatabase().insertOrThrow("photos",null,v);
        } catch(Exception e) {file.delete(); throw e;}
    }
    void add(long project,long session, Uri uri, Parameters options) throws IOException {
        ImageDecoder.Source src = ImageDecoder.createSource(app.getContentResolver(),uri);
        Bitmap bitmap = ImageDecoder.decodeBitmap(src,(decoder,info,source)-> {
            int w = info.getSize().getWidth(), h = info.getSize().getHeight();
            double scale = Math.min(1,(options.full?3072.0:1008.0)/Math.max(w,h));
            if(options.full)scale=Math.min(scale,Math.sqrt(3800000.0/((double)w*h)));
            decoder.setTargetSize(Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
        });
        File file = File.createTempFile("field_",".jpg",app.getFilesDir());
        try {
            try (OutputStream out = new FileOutputStream(file)) {
                if(!bitmap.compress(Bitmap.CompressFormat.JPEG,93,out)) throw new IOException("JPEG");
            }
            ContentValues v = new ContentValues();
            v.put("project",project);
            v.put("session",session);
            v.put("model",options.model);
            v.put("params",options.json());
            v.put("file",file.getName());
            v.put("stamp",System.currentTimeMillis());
            v.put("w",bitmap.getWidth());
            v.put("h",bitmap.getHeight());
            synchronized(this) {
                if(!sessions(project).containsKey(session))throw new IOException("Session removed");
                getWritableDatabase().insertOrThrow("photos",null,v);
            }
        } catch (Exception e) {
            file.delete();
            throw e;
        } finally { bitmap.recycle(); }
    }
}
