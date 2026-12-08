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

/**
 * Stores a garage snapshot atomically. The first read imports the original
 * preference values, which are kept as a migration fallback.
 */
final class GarageStore extends SQLiteOpenHelper {
    private static final String DATABASE = "garage.db";
    private final SharedPreferences legacy;

    GarageStore(Context context) {
        this(context, DATABASE, "garage");
    }

    GarageStore(Context context, String database, String preferences) {
        super(context, database, null, 1);
        legacy = context.getSharedPreferences(preferences, Context.MODE_PRIVATE);
    }

    @Override public void onCreate(SQLiteDatabase database) {
        database.execSQL("CREATE TABLE garage (id INTEGER PRIMARY KEY CHECK(id = 1), "
                + "cars TEXT NOT NULL, events TEXT NOT NULL, selected INTEGER NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        throw new SQLiteException("Unsupported migration " + oldVersion + " -> " + newVersion);
    }

    Snapshot load() {
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            Snapshot snapshot = read(database);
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

    private Snapshot read(SQLiteDatabase database) throws JSONException {
        try (Cursor cursor = database.rawQuery(
                "SELECT cars, events, selected FROM garage WHERE id = 1", null)) {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return new Snapshot(new JSONArray(cursor.getString(0)),
                    new JSONArray(cursor.getString(1)), cursor.getInt(2));
        }
    }

    void save(JSONArray cars, JSONArray events, int selected) {
        write(getWritableDatabase(), new Snapshot(cars, events, selected));
    }

    private void write(SQLiteDatabase database, Snapshot snapshot) {
        ContentValues values = new ContentValues();
        values.put("cars", snapshot.cars.toString());
        values.put("events", snapshot.events.toString());
        values.put("selected", snapshot.selected);
        values.put("id", 1);
        if (database.insertWithOnConflict("garage", null, values,
                SQLiteDatabase.CONFLICT_REPLACE) == -1) {
            throw new SQLiteException("Could not save garage");
        }
    }

    static final class Snapshot {
        final JSONArray cars;
        final JSONArray events;
        final int selected;

        Snapshot(JSONArray cars, JSONArray events, int selected) {
            this.cars = cars;
            this.events = events;
            this.selected = selected;
        }
    }
}
