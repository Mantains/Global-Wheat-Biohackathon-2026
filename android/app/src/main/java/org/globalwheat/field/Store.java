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
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }
    private Store(Context c) {
        super(c,"field.db",null,2);
        app = (android.app.Application)c;
    }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE projects(id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        db.execSQL("INSERT INTO projects VALUES(1,'First project')");
        db.execSQL("CREATE TABLE photos(id INTEGER PRIMARY KEY AUTOINCREMENT, project INTEGER, stamp INTEGER, " +
                "file TEXT, w INTEGER, h INTEGER, state TEXT DEFAULT 'waiting', error TEXT DEFAULT '', " +
                "note TEXT DEFAULT '', heads INTEGER DEFAULT 0, model TEXT, params TEXT NOT NULL DEFAULT '{}')");
        db.execSQL("CREATE INDEX photo_project ON photos(project,id)");
    }
    public void onUpgrade(SQLiteDatabase db,int before,int after) {
        if(before<2) db.execSQL("ALTER TABLE photos ADD COLUMN params TEXT NOT NULL DEFAULT '{}'");
    }
    record Photo(long id, long project, long stamp, File file, int w, int h, String state,
                 String error, String note, int heads, String model, String params) {
        Parameters options() { return Parameters.read(model,params); }
        File result() { return new File(file.getParentFile(),file.getName()+".json"); }
        boolean full() { return options().full; }
        boolean done() { return state.equals("done"); }
    }
    Map<Long,String> projects() {
        Map<Long,String> items = new LinkedHashMap<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM projects ORDER BY id DESC",null)) {
            while(c.moveToNext()) items.put(c.getLong(0), c.getString(1));
        }
        return items;
    }
    long project(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        if(id == 0) return getWritableDatabase().insertOrThrow("projects",null,v);
        getWritableDatabase().update("projects",v,"id=?",args(id));
        return id;
    }
    static String[] args(long id) { return new String[]{Long.toString(id)}; }
    List<Photo> photos(long project) {
        return query("project=? ORDER BY id DESC",project);
    }
    Photo next() {
        List<Photo> list = query("state IN ('waiting','active') AND id>? ORDER BY id LIMIT 1",0);
        return list.isEmpty() ? null : list.get(0);
    }
    Photo find(long id) {
        List<Photo> list = query("id=?",id);
        return list.isEmpty() ? null : list.get(0);
    }
    private List<Photo> query(String where, long id) {
        List<Photo> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM photos WHERE "+where,args(id))) {
            while(c.moveToNext()) list.add(new Photo(c.getLong(0), c.getLong(1), c.getLong(2),
                    new File(app.getFilesDir(),c.getString(3)),c.getInt(4),c.getInt(5),c.getString(6),
                    c.getString(7),c.getString(8),c.getInt(9),c.getString(10),c.getString(11)));
        }
        return list;
    }
    void state(long id, String status, String error, int heads) {
        getWritableDatabase().execSQL("UPDATE photos SET state=?,error=?,heads=? WHERE id=?",
                new Object[]{status,error,heads,id});
    }
    void note(long id,String note) {
        getWritableDatabase().execSQL("UPDATE photos SET note=? WHERE id=?", new Object[]{note,id});
    }
    synchronized boolean delete(Photo p) {
        int n = getWritableDatabase().delete("photos","id=? AND state!='active'",args(p.id));
        if(n > 0) {
            p.file.delete();
            Profile.remove(p.result());
        }
        return n > 0;
    }
    synchronized Photo claim() {
        Photo p = next();
        if (p != null) state(p.id,"active","",0);
        return p;
    }
    synchronized long rerun(Photo source, Parameters options) throws IOException {
        File file=File.createTempFile("field_",".jpg",app.getFilesDir());
        try {
            java.nio.file.Files.copy(source.file().toPath(),file.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ContentValues v=new ContentValues();
            v.put("project",source.project());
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
    void add(long project, Uri uri, Parameters options) throws IOException {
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
            v.put("model",options.model);
            v.put("params",options.json());
            v.put("file",file.getName());
            v.put("stamp",System.currentTimeMillis());
            v.put("w",bitmap.getWidth());
            v.put("h",bitmap.getHeight());
            getWritableDatabase().insertOrThrow("photos",null,v);
        } catch (Exception e) {
            file.delete();
            throw e;
        } finally { bitmap.recycle(); }
    }
}
