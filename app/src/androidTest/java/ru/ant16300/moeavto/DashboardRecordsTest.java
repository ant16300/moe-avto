package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.time.LocalDate;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class DashboardRecordsTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
    private JSONObject note(String id, String kind, String car) throws Exception {
        return new JSONObject().put("id",id).put("kind",kind).put("car",car).put("title",id);
    }

    @Test public void documentsUseActualExpiryEvenWithoutNotifications() throws Exception {
        JSONObject car = new JSONObject().put("id","a");
        JSONArray notes = new JSONArray()
                .put(note("other","document","b").put("field1","01.01.2020"))
                .put(note("unknown","document","a"))
                .put(note("invalid","document","a").put("field1","31.02.2026"))
                .put(note("later","document","a").put("field1","20.12.2026"))
                .put(note("expired","document","a").put("field1","13.12.2026"));
        assertEquals("expired",DashboardRecords.nearestDocument(notes,car,TODAY).getString("id"));
        assertNull(DashboardRecords.nearestDocument(new JSONArray(),car,TODAY));
    }

    @Test public void plansCompareCalendarAndMileageOnlyWithReliableForecast() throws Exception {
        JSONObject car = new JSONObject().put("id","a").put("km",1000);
        JSONObject dated = note("dated","plan","a").put("field0","22.12.2026");
        JSONObject mileage = note("mileage","plan","a").put("field1","1200");
        JSONArray notes = new JSONArray().put(note("other","plan","b").put("field1","1"))
                .put(dated).put(mileage);
        assertEquals("dated",DashboardRecords.nearestPlan(notes,car,TODAY,null).getString("id"));
        assertEquals("mileage",DashboardRecords.nearestPlan(notes,car,TODAY,100.0).getString("id"));
        car.put("km",1200);
        assertEquals("mileage",DashboardRecords.nearestPlan(notes,car,TODAY,null).getString("id"));
        assertEquals("Пробег достигнут",DashboardRecords.planDetail(mileage,car,TODAY));
    }

    @Test public void undatedPlanRemainsVisibleWithoutInventedDeadline() throws Exception {
        JSONObject car = new JSONObject().put("id","a").put("km",1000);
        JSONObject plan = note("plain","plan","a");
        assertEquals(plan,DashboardRecords.nearestPlan(new JSONArray().put(plan),car,TODAY,null));
        assertEquals("Срок не задан",DashboardRecords.planDetail(plan,car,TODAY));
    }
}
