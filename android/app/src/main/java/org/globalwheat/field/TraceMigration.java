package org.globalwheat.field;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.util.UUID;

/** v5 to v6. Android runs the schema and data migration in one database transaction. */
final class TraceMigration {
    private TraceMigration() {}

    static void apply(SQLiteDatabase db) {
        FieldRoute.addProgress(db);
        for (String table : new String[]{"projects","sessions"}) {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN field_code TEXT COLLATE NOCASE");
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN code_locked INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN latitude REAL");
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN longitude REAL");
            try (Cursor rows = db.rawQuery("SELECT id,name FROM " + table,null)) {
                while (rows.moveToNext()) db.execSQL("UPDATE " + table + " SET field_code=? WHERE id=?",
                        new Object[]{TraceIds.suggest(rows.getString(1)) + "-" + rows.getLong(0),rows.getLong(0)});
            }
        }
        db.execSQL("UPDATE projects SET code_locked=1 WHERE id IN (SELECT project FROM photos)");
        db.execSQL("UPDATE sessions SET code_locked=1 WHERE id IN (SELECT session FROM photos)");
        // Once used, an identifier stays stable even when the image is moved to another project.
        String lockCodes = " BEGIN UPDATE projects SET code_locked=1 WHERE id=NEW.project AND code_locked=0; " +
                "UPDATE sessions SET code_locked=1 WHERE id=NEW.session AND code_locked=0; END";
        db.execSQL("CREATE TRIGGER lock_capture_codes AFTER INSERT ON photos" + lockCodes);
        db.execSQL("CREATE TRIGGER lock_destination_codes AFTER UPDATE OF project,session ON photos" + lockCodes);
        for (String table : new String[]{"projects","sessions"}) {
            db.execSQL("CREATE TRIGGER keep_" + table + "_code BEFORE UPDATE OF field_code ON " + table +
                    " WHEN OLD.code_locked=1 AND NEW.field_code != OLD.field_code COLLATE BINARY " +
                    "BEGIN SELECT RAISE(ABORT,'This identifier has been used for field records'); END");
        }
        db.execSQL("CREATE UNIQUE INDEX project_code ON projects(field_code)");
        db.execSQL("CREATE UNIQUE INDEX session_code ON sessions(project,field_code)");
        db.execSQL("CREATE TABLE capture_traces(capture INTEGER PRIMARY KEY, context TEXT NOT NULL)");
        db.execSQL("CREATE INDEX photo_capture ON photos(COALESCE(capture_id,id))");
        db.execSQL("CREATE TRIGGER delete_unused_trace AFTER DELETE ON photos BEGIN " +
                "DELETE FROM capture_traces WHERE capture=COALESCE(OLD.capture_id,OLD.id) AND NOT EXISTS " +
                "(SELECT 1 FROM photos WHERE COALESCE(capture_id,id)=capture_traces.capture); END");
        // SQLite's single MIN selects columns from the earliest surviving record, including orphaned reruns.
        try (Cursor rows = db.rawQuery("SELECT COALESCE(p.capture_id,p.id),pr.field_code,s.field_code," +
                "p.plot_number,p.plot_metadata,MIN(p.id) FROM photos p JOIN projects pr ON pr.id=p.project " +
                "JOIN sessions s ON s.id=p.session GROUP BY COALESCE(p.capture_id,p.id)",null)) {
            while (rows.moveToNext()) {
                CaptureTrace trace = CaptureTrace.legacy(UUID.randomUUID().toString(),rows.getString(1),
                        rows.getString(2),rows.getString(3),rows.getString(4));
                db.execSQL("INSERT INTO capture_traces VALUES(?,?)",new Object[]{rows.getLong(0),trace.pack()});
            }
        }
    }
}
