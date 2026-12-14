package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class OdometerReadingsTest {
    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final long NOW = Instant.parse("2026-12-14T12:00:00Z").toEpochMilli();
    private static final long DAY = 86400000L;

    @Test public void manualReadingsProvideForecastWithoutExpenseRecords() throws Exception {
        JSONObject car = new JSONObject().put("id", "a").put("km", 1000);
        JSONArray events = new JSONArray();
        OdometerReadings.record(car, 1000, NOW - 10 * DAY, ZONE);
        assertNull(ReminderRules.dailyDistance(events, car, NOW, ZONE));
        OdometerReadings.record(car, 2000, NOW, ZONE);
        assertEquals(100.0, ReminderRules.dailyDistance(events, car, NOW, ZONE), 0.001);
        assertEquals(0, events.length());
        assertEquals(2000L, car.getLong("km"));
    }

    @Test public void repeatedUpdateOnSameDayReplacesSample() throws Exception {
        JSONObject car = new JSONObject().put("id", "a").put("km", 1000);
        OdometerReadings.record(car, 1000, NOW - 10 * DAY, ZONE);
        OdometerReadings.record(car, 1900, NOW - 3600000, ZONE);
        OdometerReadings.record(car, 2000, NOW, ZONE);
        assertEquals(2, car.getJSONArray(OdometerReadings.KEY).length());
        assertEquals(100.0, ReminderRules.dailyDistance(new JSONArray(), car, NOW, ZONE), 0.001);
        try {
            OdometerReadings.record(car, 1999, NOW, ZONE);
            fail("Decreasing reading accepted");
        } catch (IllegalArgumentException expected) {}
        assertEquals(2000L, car.getLong("km"));
    }

    @Test public void oldSamplesAreBoundedAndContradictoryHistoryIsRejected() throws Exception {
        JSONObject car = new JSONObject().put("id", "a").put("km", 100);
        OdometerReadings.record(car, 100, NOW - 100 * DAY, ZONE);
        OdometerReadings.record(car, 1000, NOW - 10 * DAY, ZONE);
        OdometerReadings.record(car, 2000, NOW, ZONE);
        assertEquals(2, car.getJSONArray(OdometerReadings.KEY).length());
        JSONArray events = new JSONArray().put(new JSONObject().put("car", "a")
                .put("time", NOW - 5 * DAY).put("km", 900));
        assertNull(ReminderRules.dailyDistance(events, car, NOW, ZONE));
    }
}
