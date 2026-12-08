package ru.ant16300.moeavto;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

final class JournalIntervals {
    private JournalIntervals() {}

    static Map<Integer, Long> calculate(JSONArray events, String carId) {
        List<Integer> chronology = new ArrayList<>();
        for (int i = 0; i < events.length(); i++) {
            JSONObject record = events.optJSONObject(i);
            if (record != null && carId.equals(record.optString("car"))) {
                chronology.add(i);
            }
        }
        // Journal dates have day precision; preserve entry order within the same day.
        chronology.sort(Comparator.comparingLong(index -> events.optJSONObject(index).optLong("time")));

        Map<List<String>, Long> previousMileage = new HashMap<>();
        Map<Integer, Long> distances = new HashMap<>();
        for (int index : chronology) {
            JSONObject record = events.optJSONObject(index);
            List<String> group = group(record);
            if (group.isEmpty()) continue;
            long mileage = record.optLong("km", -1);
            Long previous = previousMileage.put(group, mileage);
            if (previous != null && previous >= 0 && mileage >= previous) {
                distances.put(index, mileage - previous);
            }
        }
        return distances;
    }

    private static List<String> group(JSONObject record) {
        String type = record.optString("type");
        if ("Заправка".equals(type)) {
            String fuel = record.optString("fuel");
            if (Arrays.asList(FuelStatistics.FUELS).contains(fuel)) return Arrays.asList(type, fuel);
        } else if ("ТО".equals(type) || "Ремонт".equals(type)) {
            String work = record.optString("description").trim().toLowerCase(Locale.ROOT)
                    .replace('ё', 'е').replaceAll("\\s+", " ");
            if (!work.isEmpty()) return Arrays.asList(type, work);
        }
        return java.util.Collections.emptyList();
    }
}
