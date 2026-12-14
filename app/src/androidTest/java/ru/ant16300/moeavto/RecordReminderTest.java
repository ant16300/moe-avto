package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class RecordReminderTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Samara");

    private JSONObject record(String kind) throws Exception {
        return new JSONObject().put("id", "n1").put("car", "a")
                .put("title", "Запись").put("kind", kind)
                .put("notifyRecord", true).put("notifyLeadDays", 7);
    }

    private long atNine(int year, int month, int day) {
        return LocalDate.of(year, month, day).atTime(9, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    @Test public void documentReminderFollowsEditedExpiryAndCanBeDisabled() throws Exception {
        JSONObject source = record("document").put("field1", "22.12.2026");
        JSONObject first = RecordReminder.from(source, ZONE);
        assertNotNull(first);
        assertEquals(atNine(2026, 12, 15), first.getLong("date"));
        assertEquals("Срок: 22.12.2026", RecordReminder.summary(first));
        source.put("field1", "10.01.2027");
        assertEquals(atNine(2027, 1, 3), RecordReminder.from(source, ZONE).getLong("date"));
        source.put("notifyRecord", false);
        assertNull(RecordReminder.from(source, ZONE));
    }

    @Test public void missingAndInvalidExpiryDoNotCreateNotification() throws Exception {
        JSONObject source = record("document");
        assertNull(RecordReminder.from(source, ZONE));
        source.put("field1", "31.02.2026");
        assertNull(RecordReminder.from(source, ZONE));
        source.put("field1", "22.12.2026").put("notifyLeadDays", 366);
        assertNull(RecordReminder.from(source, ZONE));
    }

    @Test public void partWarrantyOnlyForInstalledParts() throws Exception {
        JSONObject source = record("part").put("field6", "22.12.2026");
        assertNotNull(RecordReminder.from(source, ZONE));
        source.put("shopping", true);
        assertNull(RecordReminder.from(source, ZONE));
    }

    @Test public void servicePlanCanUseMileageWithoutCalendarDate() throws Exception {
        JSONObject source = record("plan").put("field1", "1000");
        JSONObject derived = RecordReminder.from(source, ZONE);
        assertNotNull(derived);
        assertFalse(derived.has("date"));
        assertEquals(1000L, derived.getLong("km"));
        JSONObject car = new JSONObject().put("km", 999);
        assertFalse(ReminderRules.isDue(derived, car, atNine(2026, 12, 14)));
        car.put("km", 1000);
        assertTrue(ReminderRules.isDue(derived, car, atNine(2026, 12, 14)));
    }

    @Test public void notificationTargetsExistingRecordAndNotDeletedRecord() throws Exception {
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        JSONArray cars = new JSONArray().put(new JSONObject().put("id", "a"));
        android.content.Intent intent = ReminderReceiver.notificationIntent(context, "a", "n1");
        for (String kind : new String[]{"document", "plan", "part"}) {
            JSONArray notes = new JSONArray().put(record(kind));
            assertArrayEquals(new int[]{0, 0}, MainActivity.reminderTarget(intent, cars, notes));
            notes.remove(0);
            assertNull(MainActivity.reminderTarget(intent, cars, notes));
        }
    }
}
