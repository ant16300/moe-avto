package ru.ant16300.moeavto;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class GarageStore extends SQLiteOpenHelper {
    private static final String DATABASE = "garage.db";
    private final SharedPreferences legacy;

    GarageStore(Context context) {
        this(context, DATABASE, "garage");
    }

    GarageStore(Context context, String database, String preferences) {
        super(context, database, null, 3);
        legacy = context.getSharedPreferences(preferences, Context.MODE_PRIVATE);
    }

    @Override public void onCreate(SQLiteDatabase database) {
        database.execSQL("CREATE TABLE garage_settings (id INTEGER PRIMARY KEY CHECK(id = 1), "
                + "selected INTEGER NOT NULL, theme TEXT NOT NULL)");
        database.execSQL("CREATE TABLE garage_records (kind INTEGER NOT NULL, "
                + "position INTEGER NOT NULL, data TEXT NOT NULL, PRIMARY KEY(kind, position))");
    }

    @Override public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        if ((oldVersion != 1 && oldVersion != 2) || newVersion != 3) {
            throw new SQLiteException("Unsupported migration " + oldVersion + " -> " + newVersion);
        }
        onCreate(database);
        String themeColumn = oldVersion == 1 ? "'system'" : "theme";
        try (Cursor cursor = database.rawQuery(
                "SELECT cars, events, selected, " + themeColumn + " FROM garage WHERE id = 1", null)) {
            if (cursor.moveToFirst()) {
                write(database, new Snapshot(new JSONArray(cursor.getString(0)),
                        new JSONArray(cursor.getString(1)), cursor.getInt(2), cursor.getString(3)));
            }
        } catch (JSONException exception) {
            throw new IllegalStateException("Could not migrate garage data", exception);
        }
        database.execSQL("DROP TABLE garage");
    }

    Snapshot load() {
        return load(false);
    }

    // Scheduling only needs car identity, dated readings and reminder metadata.
    // PDF chunks are never interpreted as notifications.
    Snapshot loadForReminders() {
        return load(true);
    }

    private Snapshot load(boolean remindersOnly) {
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            Snapshot snapshot = read(database, remindersOnly);
            if (snapshot == null) {
                snapshot = new Snapshot(
                        new JSONArray(legacy.getString("cars", "[]")),
                        new JSONArray(legacy.getString("events", "[]")),
                        legacy.getInt("selected", 0));
                write(database, snapshot);
            }
            database.setTransactionSuccessful();
            return snapshot;
        } catch (JSONException exception) {
            throw new IllegalStateException("Invalid stored garage data", exception);
        } finally {
            database.endTransaction();
        }
    }

    private Snapshot read(SQLiteDatabase database, boolean remindersOnly) throws JSONException {
        try (Cursor cursor = database.rawQuery(
                "SELECT selected, theme FROM garage_settings WHERE id = 1", null)) {
            if (!cursor.moveToFirst()) return null;
            return new Snapshot(readRecords(database, 0, remindersOnly), readRecords(database, 1, remindersOnly),
                    cursor.getInt(0), cursor.getString(1), readRecords(database, 2, remindersOnly));
        }
    }

    private JSONArray readRecords(SQLiteDatabase database, int kind, boolean remindersOnly) throws JSONException {
        JSONArray records = new JSONArray();
        // PdfAttachments.encode writes kind first. A restored record may have
        // different key ordering: the parsed-object check below covers that.
        String prefix = "{\"kind\":\"pdfChunk\",";
        boolean skipPdf=remindersOnly && kind==2;
        String where=skipPdf ? "kind = ? AND substr(data,1,?) <> ?" : "kind = ?";
        String[] args=skipPdf ? new String[]{Integer.toString(kind),Integer.toString(prefix.length()),prefix}
                : new String[]{Integer.toString(kind)};
        try (Cursor cursor = database.query("garage_records", new String[]{"data"},
                where,args,null,null,"position ASC")) {
            while (cursor.moveToNext()) {
                JSONObject record=new JSONObject(cursor.getString(0));
                if(skipPdf && PdfAttachments.isChunk(record))continue;
                if(remindersOnly && kind!=2){
                    JSONObject small=new JSONObject();
                    String[] keys=kind==0?new String[]{"id","name","km","hours"}:new String[]{"car","km","time"};
                    for(String key:keys)if(record.has(key))small.put(key,record.get(key));
                    record=small;
                }
                records.put(record);
            }
        }
        return records;
    }

    void save(JSONArray cars, JSONArray events, int selected, String theme) {
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            writeSettings(database, selected, theme);
            writeRecords(database, 0, cars);
            writeRecords(database, 1, events);
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    void save(Snapshot snapshot) {
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            write(database, snapshot);
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    private void write(SQLiteDatabase database, Snapshot snapshot) {
        writeSettings(database, snapshot.selected, snapshot.theme);
        writeRecords(database, 0, snapshot.cars);
        writeRecords(database, 1, snapshot.events);
        writeRecords(database, 2, snapshot.notebook);
    }

    private void writeSettings(SQLiteDatabase database, int selected, String theme) {
        ContentValues values = new ContentValues();
        values.put("selected", selected);
        values.put("theme", theme);
        values.put("id", 1);
        if (database.insertWithOnConflict("garage_settings", null, values,
                SQLiteDatabase.CONFLICT_REPLACE) == -1) {
            throw new SQLiteException("Could not save garage settings");
        }
    }

    private void writeRecords(SQLiteDatabase database, int kind, JSONArray records) {
        database.delete("garage_records", "kind = ? AND position >= ?",
                new String[]{Integer.toString(kind), Integer.toString(records.length())});
        try (android.database.sqlite.SQLiteStatement insert = database.compileStatement(
                "INSERT OR IGNORE INTO garage_records(data, kind, position) VALUES (?1, ?2, ?3)");
                android.database.sqlite.SQLiteStatement update = database.compileStatement(
                        "UPDATE garage_records SET data = ?1 WHERE kind = ?2 AND position = ?3 AND data <> ?1")) {
            for (int i = 0; i < records.length(); i++) {
                JSONObject record = records.optJSONObject(i);
                if (record == null) {
                    throw new SQLiteException("Invalid garage record");
                }
                String payload = record.toString();
                insert.bindString(1, payload);
                insert.bindLong(2, kind);
                insert.bindLong(3, i);
                if (insert.executeInsert() == -1) {
                    update.bindString(1, payload);
                    update.bindLong(2, kind);
                    update.bindLong(3, i);
                    update.executeUpdateDelete();
                }
            }
        }
    }

    static final class Snapshot {
        final JSONArray cars;
        final JSONArray events;
        final int selected;
        final String theme;
        final JSONArray notebook;

        Snapshot(JSONArray cars, JSONArray events, int selected) {
            this(cars, events, selected, "system");
        }

        Snapshot(JSONArray cars, JSONArray events, int selected, String theme) {
            this(cars, events, selected, theme, new JSONArray());
        }

        Snapshot(JSONArray cars, JSONArray events, int selected, String theme, JSONArray notebook) {
            this.cars = cars;
            this.events = events;
            this.selected = selected;
            this.theme = theme;
            this.notebook = notebook;
        }
    }
}
