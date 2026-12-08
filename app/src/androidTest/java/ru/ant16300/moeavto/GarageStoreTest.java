package ru.ant16300.moeavto;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

import java.util.UUID;

@RunWith(AndroidJUnit4.class)
public final class GarageStoreTest {
    private final String testName = "garage-test-" + UUID.randomUUID();
    private Context context;

    @Before public void setUp() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    }

    @After public void tearDown() {
        context.deleteDatabase(testName);
        context.deleteSharedPreferences(testName);
    }

    @Test public void testLegacyMigrationRunsOnceAndPreservesEvents() throws Exception {
        String cars = "[{\"id\":\"a\",\"name\":\"Лада\",\"km\":12},{\"id\":\"b\",\"name\":\"ГАЗ\"}]";
        String events = "[{\"car\":\"a\",\"type\":\"ТО\",\"cost\":2500,\"time\":1,\"km\":12}]";
        assertTrue(context.getSharedPreferences(testName, Context.MODE_PRIVATE)
                .edit().putString("cars", cars).putString("events", events).putInt("selected", 1).commit());

        try (GarageStore store = new GarageStore(context, testName, testName)) {
            GarageStore.Snapshot imported = store.load();
            assertEquals(cars, imported.cars.toString());
            assertEquals(events, imported.events.toString());
            assertEquals(1, imported.selected);
            imported.cars.getJSONObject(0).put("km", 42);
            store.save(imported.cars, imported.events, 0, "dark");
        }

        try (GarageStore reopened = new GarageStore(context, testName, testName)) {
            GarageStore.Snapshot saved = reopened.load();
            assertEquals(42, saved.cars.getJSONObject(0).getInt("km"));
            assertEquals("b", saved.cars.getJSONObject(1).getString("id"));
            assertEquals(events, saved.events.toString());
            assertEquals(0, saved.selected);
            assertEquals("dark", saved.theme);
        }
    }

    @Test public void testSqliteVersionTwoMigratesWithTheme() throws Exception {
        try (android.database.sqlite.SQLiteDatabase previous = context.openOrCreateDatabase(
                testName, Context.MODE_PRIVATE, null)) {
            previous.execSQL("CREATE TABLE garage (id INTEGER PRIMARY KEY, cars TEXT, events TEXT, selected INTEGER, theme TEXT)");
            previous.execSQL("INSERT INTO garage VALUES(1, ?, '[]', 0, 'dark')",
                    new String[]{"[{\"id\":\"car1\",\"name\":\"Волга\",\"km\":150}]"});
            previous.setVersion(2);
        }
        try (GarageStore store = new GarageStore(context, testName, testName)) {
            GarageStore.Snapshot imported = store.load();
            assertEquals("dark", imported.theme);
            assertEquals("car1", imported.cars.getJSONObject(0).getString("id"));
            assertEquals(0, imported.notebook.length());
        }
    }

    @Test public void testUnreadableLegacySnapshotCanBeRetried() {
        assertTrue(context.getSharedPreferences(testName, Context.MODE_PRIVATE)
                .edit().putString("cars", "{invalid").commit());
        try (GarageStore store = new GarageStore(context, testName, testName)) {
            try {
                store.load();
                fail("A damaged legacy value must not be replaced by an empty garage");
            } catch (IllegalStateException expected) {
                assertNotNull(expected.getCause());
            }
            assertTrue(context.getSharedPreferences(testName, Context.MODE_PRIVATE)
                    .edit().putString("cars", "[]").commit());
            assertEquals(0, store.load().cars.length());
        }
    }
}
