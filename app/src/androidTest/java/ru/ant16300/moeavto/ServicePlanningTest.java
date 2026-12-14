package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ServicePlanningTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);

    @Test public void expiryUsesCalendarDaysAndHandlesInvalidDates() {
        assertEquals("", NotebookEditor.expiryStatus("", TODAY, false));
        assertEquals("", NotebookEditor.expiryStatus(null, TODAY, true));
        assertEquals("Срок действия истёк", NotebookEditor.expiryStatus("13.12.2026", TODAY, false));
        assertEquals("Срок действия заканчивается сегодня", NotebookEditor.expiryStatus("14.12.2026", TODAY, false));
        assertEquals("До окончания срока: 18 дн.", NotebookEditor.expiryStatus("01.01.2027", TODAY, false));
        assertEquals("Гарантия истекла", NotebookEditor.expiryStatus("13.12.2026", TODAY, true));
        assertEquals("Гарантия заканчивается сегодня", NotebookEditor.expiryStatus("14.12.2026", TODAY, true));
        assertEquals("До окончания гарантии: 1 дн.", NotebookEditor.expiryStatus("15.12.2026", TODAY, true));
        assertEquals("Проверьте срок действия", NotebookEditor.expiryStatus("31.02.2026", TODAY, false));
        assertEquals("Проверьте дату гарантии", NotebookEditor.expiryStatus("bad", TODAY, true));
        assertEquals("До окончания срока: 1 дн.", NotebookEditor.expiryStatus(
                "29.02.2028", LocalDate.of(2028, 2, 28), false));
    }

    @Test public void plannedWorkSurvivesEncryptedBackupSeparatelyFromActualExpenses() throws Exception {
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String db = "plan-test-" + UUID.randomUUID();
        JSONArray cars = new JSONArray().put(new JSONObject().put("id", "a").put("name", "Авто").put("km", 42));
        JSONArray events = new JSONArray().put(new JSONObject().put("car", "a").put("type", "ТО")
                .put("cost", 100).put("time", 1).put("km", 42));
        JSONArray notebook = new JSONArray().put(new JSONObject().put("id", "plan-1").put("car", "a")
                .put("kind", "plan").put("title", "Колодки").put("field0", "22.12.2026")
                .put("field1", "1000").put("field2", "8500").put("field3", "Комплект колодок"));
        GarageStore.Snapshot source = new GarageStore.Snapshot(cars, events, 0, "dark", notebook);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        BackupArchive.write(output, source, "test-password".toCharArray());
        GarageStore.Snapshot restored = BackupArchive.read(new ByteArrayInputStream(output.toByteArray()),
                "test-password".toCharArray());
        try (GarageStore store = new GarageStore(context, db, db)) {
            store.save(restored);
            GarageStore.Snapshot read = store.load();
            assertEquals(1, read.events.length());
            assertEquals(100.0, read.events.getJSONObject(0).getDouble("cost"), 0.001);
            assertEquals(1, read.notebook.length());
            assertEquals("8500", read.notebook.getJSONObject(0).getString("field2"));
            assertEquals(notebook.toString(), read.notebook.toString());
        } finally {
            context.deleteDatabase(db);
        }
    }
}
