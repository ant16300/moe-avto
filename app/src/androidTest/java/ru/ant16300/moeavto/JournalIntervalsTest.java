package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import java.util.Map;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

@RunWith(AndroidJUnit4.class)
public final class JournalIntervalsTest {
    @Test public void usesChronologyAndKeepsFuelAndVehiclesSeparate() throws Exception {
        JSONArray journal = new JSONArray()
                .put(event("a", "Заправка", 3, 1400).put("fuel", "Бензин"))
                .put(event("a", "Заправка", 1, 1000).put("fuel", "Бензин"))
                .put(event("b", "Заправка", 2, 1350).put("fuel", "Бензин"))
                .put(event("a", "Заправка", 2, 1300).put("fuel", "Электричество"))
                .put(event("a", "Заправка", 3, 1430).put("fuel", "Электричество"))
                .put(event("a", "Заправка", 3, 1440).put("fuel", "Бензин"));

        Map<Integer, Long> distances = JournalIntervals.calculate(journal, "a");
        assertEquals(3, distances.size());
        assertEquals(Long.valueOf(400), distances.get(0));
        assertEquals(Long.valueOf(130), distances.get(4));
        assertEquals(Long.valueOf(40), distances.get(5));
    }

    @Test public void groupsNamedServiceWorkAndOmitsInconsistentOdometer() throws Exception {
        JSONArray journal = new JSONArray()
                .put(event("a", "ТО", 1, 1000).put("description", "Замена масла"))
                .put(event("a", "ТО", 2, 1010).put("description", "Фильтр салона"))
                .put(event("a", "Ремонт", 3, 1015).put("description", "Замена масла"))
                .put(event("a", "ТО", 4, 1100).put("description", "  ЗАМЕНА   масла  "))
                .put(event("a", "ТО", 5, 800).put("description", "Замена масла"))
                .put(event("a", "ТО", 6, 810).put("description", "Замена масла"));

        Map<Integer, Long> distances = JournalIntervals.calculate(journal, "a");
        assertEquals(Long.valueOf(100), distances.get(3));
        assertFalse(distances.containsKey(4));
        assertEquals(Long.valueOf(10), distances.get(5));
    }

    private JSONObject event(String car, String type, long time, long mileage) throws JSONException {
        return new JSONObject().put("car", car).put("type", type).put("time", time).put("km", mileage);
    }
}
