package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.time.Instant;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ReminderRulesTest {
    @Test public void anyThresholdCanTriggerAndRecurringTargetsAdvance() throws Exception {
        long today = Instant.parse("2026-12-08T10:00:00Z").toEpochMilli();
        JSONObject car = new JSONObject().put("km", 12000).put("hours", 150);
        JSONObject note = new JSONObject().put("kind", "reminder")
                .put("date", today + 3600000).put("km", 11500).put("hours", 160)
                .put("repeatDays", 30).put("repeatKm", 1000).put("repeatHours", 25);
        assertTrue(ReminderRules.isDue(note, car, today));
        JSONObject advanced = ReminderRules.complete(note, car, today);
        assertEquals(13000, advanced.getLong("km"));
        assertEquals(185, advanced.getLong("hours"));
        assertTrue(advanced.getLong("date") > today);
        assertFalse(ReminderRules.isDue(advanced, car, today));
        assertTrue(ReminderRules.active(advanced));
    }

    @Test public void oneTimeReminderIsArchived() throws Exception {
        JSONObject car = new JSONObject().put("hours", 150);
        JSONObject note = new JSONObject().put("kind", "reminder").put("hours", 150);
        assertTrue(ReminderRules.isDue(note, car, 1));
        assertFalse(ReminderRules.active(ReminderRules.complete(note, car, 1)));
    }
}
