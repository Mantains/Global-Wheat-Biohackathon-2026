package org.globalwheat.field;

import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;

/** Human-facing numbers are local to the original experiment, session and plot. */
final class CaptureNumbers {
    private CaptureNumbers() {}

    /** Caller holds the same SQLite write transaction that inserts the capture. */
    static long allocate(SQLiteDatabase db, String scope) {
        db.execSQL("INSERT OR IGNORE INTO capture_number_scopes(scope,last_number) VALUES(?,0)",new Object[]{scope});
        db.execSQL("UPDATE capture_number_scopes SET last_number=last_number+1 WHERE scope=?",new Object[]{scope});
        return DatabaseUtils.longForQuery(db,"SELECT last_number FROM capture_number_scopes WHERE scope=?",new String[]{scope});
    }

    /** Assign existing captures once, in their original insertion order, including orphaned reruns. */
    static void migrate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE capture_number_scopes(scope TEXT PRIMARY KEY, last_number INTEGER NOT NULL)");
        db.execSQL("ALTER TABLE capture_traces ADD COLUMN number_scope TEXT NOT NULL DEFAULT ''");
        db.execSQL("CREATE INDEX traces_by_scope ON capture_traces(number_scope)");
        try (Cursor row=db.rawQuery("SELECT capture,context FROM capture_traces ORDER BY capture",null)) {
            while (row.moveToNext()) {
                CaptureTrace old=CaptureTrace.read(row.getString(1));
                String scope=TraceIds.scopeKey(old.projectId(),old.sessionId(),old.plotId());
                CaptureTrace numbered=old.numbered(allocate(db,scope));
                db.execSQL("UPDATE capture_traces SET number_scope=?,context=? WHERE capture=?",
                        new Object[]{scope,numbered.pack(),row.getLong(0)});
            }
        }
        // Deleting an analysis may delete its trace only when the last record for that capture is gone.
        db.execSQL("CREATE TRIGGER reset_empty_capture_scope AFTER DELETE ON capture_traces BEGIN "
                + "DELETE FROM capture_number_scopes WHERE scope=OLD.number_scope AND NOT EXISTS "
                + "(SELECT 1 FROM capture_traces WHERE number_scope=OLD.number_scope); END");
    }
}
