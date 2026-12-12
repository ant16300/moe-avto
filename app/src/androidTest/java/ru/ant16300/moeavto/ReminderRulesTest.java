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

    @Test public void forecastUsesDatedReadingsAndRejectsBadHistory() throws Exception {
        java.time.ZoneId zone=java.time.ZoneId.of("UTC");
        long now=Instant.parse("2026-12-10T12:00:00Z").toEpochMilli();
        JSONObject car=new JSONObject().put("id","a").put("km",2000);
        JSONObject note=new JSONObject().put("kind","reminder").put("km",2500);
        org.json.JSONArray events=new org.json.JSONArray()
            .put(new JSONObject().put("car","a").put("time",now-10*86400000L).put("km",1000))
            .put(new JSONObject().put("car","a").put("time",now).put("km",2000))
            .put(new JSONObject().put("car","b").put("time",now).put("km",9000));
        Double daily=ReminderRules.dailyDistance(events,car,now,zone);
        assertEquals(100.0,daily,0.001);
        assertEquals(java.time.LocalDate.of(2026,12,15),ReminderRules.estimate(note,car,daily,now,zone));
        events.put(new JSONObject().put("car","a").put("time",now-2*86400000L).put("km",900));
        assertNull(ReminderRules.dailyDistance(events,car,now,zone));
        assertNull(ReminderRules.estimate(note,car,null,now,zone));
    }

    @Test public void oilIntervalStartsAtActualEarlyService() throws Exception {
        JSONObject car=new JSONObject().put("km",14500);
        JSONObject note=new JSONObject().put("kind","reminder").put("title","Замена масла")
                .put("km",15000).put("repeatKm",5000);
        assertEquals(19500,ReminderRules.complete(note,car,1).getLong("km"));
    }

    @Test public void nearestMileageReminderIsSelectedRegardlessOfInsertionOrder() throws Exception {
        JSONObject car=new JSONObject().put("id","a").put("km",1000);
        JSONObject far=new JSONObject().put("car","a").put("kind","reminder").put("km",9000);
        JSONObject near=new JSONObject().put("car","a").put("kind","reminder").put("km",2000);
        org.json.JSONArray notes=new org.json.JSONArray().put(far).put(near);
        assertEquals(2000,ReminderRules.next(notes,car).getLong("km"));
    }

    @Test public void oneTimeReminderIsArchived() throws Exception {
        JSONObject car = new JSONObject().put("hours", 150);
        JSONObject note = new JSONObject().put("kind", "reminder").put("hours", 150);
        assertTrue(ReminderRules.isDue(note, car, 1));
        assertFalse(ReminderRules.active(ReminderRules.complete(note, car, 1)));
    }
}
