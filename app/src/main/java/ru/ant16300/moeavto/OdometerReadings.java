package ru.ant16300.moeavto;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.TreeMap;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

/** Keep dated odometer samples separate from actual expenses and service history. */
final class OdometerReadings {
    static final String KEY = "odometerReadings";

    static void record(JSONObject car, long km, long now, ZoneId zone) throws JSONException {
        if (km < car.optLong("km", 0) || km < 0 || now < 0) throw new IllegalArgumentException("Invalid odometer");
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        TreeMap<LocalDate, JSONObject> readings = new TreeMap<>();
        JSONArray old = car.optJSONArray(KEY);
        if (old != null) for (int i = 0; i < old.length(); i++) {
            JSONObject sample = old.optJSONObject(i);
            if (sample == null) continue;
            long time = sample.optLong("time", -1), value = sample.optLong("km", -1);
            if (time < 0 || value < 0 || time > now) continue;
            LocalDate day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate();
            if (!day.isBefore(today.minusDays(90)) && day.isBefore(today)) readings.put(day, sample);
        }
        readings.put(today, new JSONObject().put("time", now).put("km", km));
        JSONArray result = new JSONArray();
        for (JSONObject sample : readings.values()) result.put(sample);
        car.put(KEY, result).put("km", km);
    }

    static void merge(JSONObject car, TreeMap<LocalDate, Long> readings, long now, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        JSONArray samples = car.optJSONArray(KEY);
        if (samples == null) return;
        for (int i = 0; i < samples.length(); i++) {
            JSONObject sample = samples.optJSONObject(i);
            if (sample == null) continue;
            long time = sample.optLong("time", -1), km = sample.optLong("km", -1);
            if (time < 0 || time > now || km < 0) continue;
            LocalDate day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate();
            if (!day.isBefore(today.minusDays(90))) readings.merge(day, km, Math::max);
        }
    }

    private OdometerReadings() {}
}
