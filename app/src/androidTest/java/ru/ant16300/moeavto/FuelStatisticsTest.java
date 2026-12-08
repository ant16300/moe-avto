package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class FuelStatisticsTest {
    @Test public void partialFillsCountOnlyBetweenFullFillsOfSameFuel() throws Exception {
        JSONArray events = new JSONArray();
        events.put(fill("a", "Бензин", 300, 10, 500, true));
        events.put(fill("a", "Бензин", 100, 50, 2500, true));
        events.put(fill("a", "Бензин", 200, 8, 400, false));
        events.put(fill("a", "Бензин", 400, 4, 200, false));
        events.put(fill("a", "Электричество", 125, 12, 300, true));
        events.put(fill("a", "Электричество", 275, 34, 400, true));
        events.put(fill("b", "Бензин", 240, 40, 1000, true));

        Map<String, FuelStatistics.Result> results = FuelStatistics.calculate(events, "a");
        assertEquals(new BigDecimal("9.00"), results.get("Бензин").quantityPer100Km);
        assertEquals(new BigDecimal("4.50"), results.get("Бензин").costPerKm);
        assertEquals(new BigDecimal("22.67"), results.get("Электричество").quantityPer100Km);
        assertEquals(new BigDecimal("2.67"), results.get("Электричество").costPerKm);
    }

    @Test public void unknownLegacyFillBreaksOpenInterval() throws Exception {
        JSONArray events = new JSONArray();
        events.put(fill("a", "Бензин", 10, 40, 2000, true));
        events.put(new JSONObject().put("car", "a").put("type", "Заправка").put("km", 20));
        events.put(fill("a", "Бензин", 30, 10, 500, true));
        assertTrue(FuelStatistics.calculate(events, "a").isEmpty());
    }

    @Test public void fullFillsAtTheSameMileageDoNotCreateAnInterval() throws Exception {
        JSONArray events = new JSONArray();
        events.put(fill("a", "Дизель", 100, 30, 2000, true));
        events.put(fill("a", "Дизель", 100, 10, 500, true));
        events.put(fill("a", "Дизель", 200, 8, 400, true));
        FuelStatistics.Result result = FuelStatistics.calculate(events, "a").get("Дизель");
        assertEquals(new BigDecimal("8.00"), result.quantityPer100Km);
        assertEquals(new BigDecimal("4.00"), result.costPerKm);
    }

    private JSONObject fill(String car, String fuel, int km, int quantity, int cost, boolean full)
            throws Exception {
        return new JSONObject().put("car", car).put("type", "Заправка").put("fuel", fuel)
                .put("km", km).put("quantity", quantity).put("cost", cost).put("full", full);
    }
}
