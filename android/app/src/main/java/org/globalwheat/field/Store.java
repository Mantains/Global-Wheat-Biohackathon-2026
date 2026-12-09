package org.globalwheat.field;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.net.Uri;
import java.io.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    private static Store instance;
    final android.app.Application app;
    private final ImageProcessor processor;
    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext(),"field.db");
        return instance;
    }
    Store(Context c,String databaseName) {
        super(c,databaseName,null,5);
        processor = new ImageProcessor(c);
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
        addImageMetadata(db);
        addCaptureIdentity(db);
    }
    public void onUpgrade(SQLiteDatabase db,int before,int after) {
        if(before<2) db.execSQL("ALTER TABLE photos ADD COLUMN params TEXT NOT NULL DEFAULT '{}'");
        if(before<3)addSessions(db);
        if(before<4)addImageMetadata(db);
        if(before<5 && after>=5)addCaptureIdentity(db);
    }
    private static void addCaptureIdentity(SQLiteDatabase db) {
        // NULL identifies an original capture. A rerun points at its first record, even if later deleted.
        db.execSQL("ALTER TABLE photos ADD COLUMN capture_id INTEGER");
        db.execSQL("ALTER TABLE photos ADD COLUMN source_crop TEXT");
        db.execSQL("ALTER TABLE photos ADD COLUMN plot_number TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE photos ADD COLUMN plot_metadata TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE photos ADD COLUMN intake_token TEXT");
        db.execSQL("CREATE UNIQUE INDEX photo_intake ON photos(intake_token)");
        FieldRoute.create(db);
        db.execSQL("CREATE TRIGGER remove_session_route AFTER DELETE ON sessions BEGIN DELETE FROM session_routes WHERE session=OLD.id; END");
    }
    private static void addImageMetadata(SQLiteDatabase db) {
        // Legacy copies may have been rerun with a different model. Never infer their preset.
        db.execSQL("ALTER TABLE photos ADD COLUMN original_uri TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE photos ADD COLUMN original_hash TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE photos ADD COLUMN long_edge INTEGER");
        db.execSQL("ALTER TABLE photos ADD COLUMN jpeg_quality INTEGER");
        db.execSQL("CREATE INDEX photo_original ON photos(original_uri)");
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
                 String error, String note, int heads, String model, String params,long session,String sessionName,long analyzed,
                 OriginalLink original, ImageSettings processing, long captureId, SourceCrop crop, String plot, String plotMetadata) {
        Photo(long id, long project, long stamp, File file, int w, int h, String state,
              String error, String note, int heads, String model, String params, long session,
              String sessionName, long analyzed, OriginalLink original, ImageSettings processing) {
            this(id, project, stamp, file, w, h, state, error, note, heads, model, params, session,
                    sessionName, analyzed, original, processing, id, null, "", "");
        }
        String plotNumber(){return FieldPlan.number(plot,plotMetadata);}
        String kind(){return options().perSpike?"per-spike":options().gwhs()?"gwhs-profile":full()?"profile":"target:"+options().group();}
        Parameters options() { return Parameters.read(model,params); }
        File result() { return new File(file.getParentFile(),file.getName()+".json"); }
        boolean full() { return options().full; }
        // A resumable profile always saves its first pass at result(). Keep it intact.
        boolean editable() { return (state.equals("waiting") || state.equals("failed") || state.equals("input")) && !result().exists(); }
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
        String sql = "SELECT id,project,stamp,file,w,h,state,error,note,heads,model,params,session,analyzed," +
                "original_uri,original_hash,long_edge,jpeg_quality,COALESCE(capture_id,id) AS source_photo,source_crop,plot_number,plot_metadata," +
                "(SELECT name FROM sessions WHERE id=photos.session) AS session_name " +
                "FROM photos WHERE " + where;
        try (Cursor c = getReadableDatabase().rawQuery(sql,args(id))) {
            int edge = c.getColumnIndexOrThrow("long_edge");
            int quality = c.getColumnIndexOrThrow("jpeg_quality");
            int uri = c.getColumnIndexOrThrow("original_uri");
            int hash = c.getColumnIndexOrThrow("original_hash");
            int sessionName = c.getColumnIndexOrThrow("session_name");
            while (c.moveToNext()) {
                ImageSettings settings = c.isNull(edge) ? null : new ImageSettings(c.getInt(edge), c.getInt(quality));
                list.add(new Photo(c.getLong(0), c.getLong(1), c.getLong(2),
                        new File(app.getFilesDir(),c.getString(3)),c.getInt(4),c.getInt(5),c.getString(6),
                        c.getString(7),c.getString(8),c.getInt(9),c.getString(10),c.getString(11),
                        c.getLong(12),c.getString(sessionName),c.getLong(13),
                        new OriginalLink(c.getString(uri),c.getString(hash)),settings,c.getLong(c.getColumnIndexOrThrow("source_photo")),
                        SourceCrop.unpack(c.getString(c.getColumnIndexOrThrow("source_crop"))),
                        c.getString(c.getColumnIndexOrThrow("plot_number")),c.getString(c.getColumnIndexOrThrow("plot_metadata"))));
            }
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
                if (items.size() > 1 && options.spec().output() == ModelCatalog.Output.COUNT
                        && p.model().equals(options.model)) next = options.withBoxes(p.options().boxes);
                String json=next.json();
                if(p.model().equals(next.model) && p.options().json().equals(json))continue;
                ContentValues values=new ContentValues();
                if (next.needsInput()) values.put("state", "input");
                else if (p.state().equals("input")) values.put("state", "waiting");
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
            SpikeRun.remove(p.result());
            Profile.remove(p.result());
            releaseIfUnused(p.original());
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
    private synchronized void releaseIfUnused(OriginalLink original) {
        if (!original.available()) return;
        try (Cursor rows = getReadableDatabase().rawQuery(
                "SELECT 1 FROM photos WHERE original_uri=? LIMIT 1", new String[]{original.location()})) {
            if (!rows.moveToFirst()) original.release(app);
        }
    }

    private static ContentValues imageValues(ImageProcessor.Copy copy, Parameters options) {
        ContentValues values = new ContentValues();
        values.put("file", copy.file().getName());
        values.put("w", copy.width());
        values.put("h", copy.height());
        if (copy.settings() != null) {
            values.put("long_edge", copy.settings().longEdge());
            values.put("jpeg_quality", copy.settings().quality());
        }
        values.put("model", options.model);
        values.put("params", options.json());
        return values;
    }

    private synchronized long insert(long project, long session, ImageProcessor.Copy copy, OriginalLink link,
                                     Parameters options, String note, long captureId, SourceCrop crop, String plot, String metadata, String token) throws IOException {
        if (!sessions(project).containsKey(session)) throw new IOException("Session removed");
        ContentValues values = imageValues(copy, options);
        values.put("project", project);
        values.put("session", session);
        values.put("stamp", System.currentTimeMillis());
        if (options.needsInput()) values.put("state", "input");
        values.put("original_uri", link.location());
        values.put("original_hash", link.digest());
        values.put("source_crop", crop == null ? null : crop.pack());
        values.put("plot_number", plot);
        values.put("plot_metadata", metadata);
        values.put("intake_token", token);
        values.put("note", note);
        if (captureId > 0) values.put("capture_id", captureId);
        return getWritableDatabase().insertOrThrow("photos", null, values);
    }

    void add(long project, long session, Uri uri, Parameters options, ImageSettings settings,
             OriginalLink link) throws IOException {
        add(project, session, uri, options, settings, link, null,
                FieldRoute.current(getReadableDatabase(),session), true, null);
    }

    boolean hasIntake(String token) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM photos WHERE intake_token=?", new String[]{token})) {
            return c.moveToFirst();
        }
    }

    void add(long project, long session, Uri uri, Parameters options, ImageSettings settings, OriginalLink link,
             SourceCrop crop, FieldRoute.Ticket ticket, boolean advance, String token) throws IOException {
        ImageProcessor.Copy copy = null;
        try {
            if (token != null && hasIntake(token)) return;
            copy = processor.encode(uri, settings, crop);
            synchronized (this) {
                SQLiteDatabase db = getWritableDatabase();
                db.beginTransaction();
                try {
                    FieldRoute.advance(db, session, ticket, advance);
                    insert(project, session, copy, link, options, "", 0, crop, ticket.plot(), ticket.metadata(), token);
                    db.setTransactionSuccessful();
                } finally { db.endTransaction(); }
            }
        } catch (IOException | RuntimeException e) {
            if (copy != null) copy.file().delete();
            releaseIfUnused(link);
            throw e;
        }
    }

    synchronized void albumSaved(File pending, Uri published) {
        ContentValues values = new ContentValues();
        values.put("original_uri", published.toString());
        getWritableDatabase().update("photos", values, "original_uri=?",
                new String[]{Uri.fromFile(pending).toString()});
    }

    long rerun(Photo source, Parameters options, ImageSettings settings) throws IOException {
        ImageProcessor.Copy copy = settings == null || settings.equals(source.processing())
                ? processor.duplicate(source) : processor.rebuild(source, settings);
        try {
            Parameters mapped = ImageGeometry.remap(options, source.w(), source.h(), copy.width(), copy.height());
            String note = (options.full ? "Profile of #" : "Repeat of #") + source.id()
                    + (source.note().isEmpty() ? "" : "  " + source.note());
            synchronized (this) {
                if (!source.equals(find(source.id()))) throw new IOException("Record changed");
                return insert(source.project(), source.session(), copy, source.original(), mapped, note, source.captureId(), source.crop(), source.plot(), source.plotMetadata(), null);
            }
        } catch (IOException | RuntimeException e) {
            copy.file().delete();
            throw e;
        }
    }

    // Decode outside the write transaction. Commit new paths together, then retire old JPEGs.
    boolean reprocess(List<Photo> items, ImageSettings settings) throws IOException {
        Map<Photo, ImageProcessor.Copy> staged = new LinkedHashMap<>();
        boolean committed = false;
        try {
            for (Photo p : items) {
                if (!p.editable()) return false;
                if (!settings.equals(p.processing())) staged.put(p, processor.rebuild(p, settings));
            }
            committed = swapCopies(items, staged);
            return committed;
        } finally {
            for (Map.Entry<Photo, ImageProcessor.Copy> entry : staged.entrySet()) {
                File obsolete = committed ? entry.getKey().file() : entry.getValue().file();
                obsolete.delete();
            }
        }
    }

    private synchronized boolean swapCopies(List<Photo> items, Map<Photo, ImageProcessor.Copy> staged) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Photo p : items) {
                if (!p.equals(find(p.id())) || !p.editable()) return false;
                ImageProcessor.Copy copy = staged.get(p);
                if (copy == null) continue;
                Parameters options = ImageGeometry.remap(p.options(), p.w(), p.h(), copy.width(), copy.height());
                ContentValues values = imageValues(copy, options);
                values.put("error", "");
                if (db.update("photos", values, "id=?", args(p.id())) != 1) return false;
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }
}
