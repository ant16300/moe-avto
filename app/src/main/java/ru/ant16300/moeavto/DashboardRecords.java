package ru.ant16300.moeavto;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Dashboard summaries use original records, independent of notification settings. */
final class DashboardRecords {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    static LocalDate date(String raw) {
        try {
            LocalDate value = LocalDate.parse(raw, DATE);
            return value.getYear() >= 2000 && value.getYear() <= 9999 ? value : null;
        } catch (java.time.DateTimeException invalid) { return null; }
    }

    private static boolean matches(JSONObject note, JSONObject car, String kind) {
        return note != null && kind.equals(note.optString("kind"))
                && !note.optString("id").isEmpty() && car.optString("id").equals(note.optString("car"));
    }

    static JSONObject nearestDocument(JSONArray notes, JSONObject car, LocalDate today) {
        JSONObject best = null;
        LocalDate bestDate = null;
        for (int i = 0; i < notes.length(); i++) {
            JSONObject note = notes.optJSONObject(i);
            if (!matches(note, car, "document")) continue;
            LocalDate due = date(note.optString("field1"));
            if (due == null) continue;
            if (bestDate == null || due.isBefore(bestDate)) { best = note; bestDate = due; }
        }
        return best;
    }

    static JSONObject nearestPlan(JSONArray notes, JSONObject car, LocalDate today, Double daily) {
        JSONObject best = null;
        long bestDay = Long.MAX_VALUE, bestRemaining = Long.MAX_VALUE;
        long current = car.optLong("km", -1);
        for (int i = 0; i < notes.length(); i++) {
            JSONObject note = notes.optJSONObject(i);
            if (!matches(note, car, "plan")) continue;
            LocalDate due = date(note.optString("field0"));
            long day = due == null ? Long.MAX_VALUE : due.toEpochDay();
            long km = note.optLong("field1", -1);
            long remaining = km >= 0 && current >= 0 ? Math.max(0, km-current) : Long.MAX_VALUE;
            if (remaining == 0) day = Math.min(day, today.toEpochDay());
            else if (remaining != Long.MAX_VALUE && daily != null && Double.isFinite(daily) && daily > 0) {
                double estimate = Math.ceil(remaining / daily);
                if (estimate <= 3650) day = Math.min(day, today.toEpochDay() + (long) estimate);
            }
            if (best == null || day < bestDay || (day == bestDay && remaining < bestRemaining)) {
                best = note; bestDay = day; bestRemaining = remaining;
            }
        }
        return best;
    }

    static String planDetail(JSONObject note, JSONObject car, LocalDate today) {
        LocalDate due = date(note.optString("field0"));
        long km = note.optLong("field1", -1), current = car.optLong("km", -1);
        String result = due == null ? "" : (due.isBefore(today) ? "Срок прошёл · " : due.equals(today) ? "Сегодня · " : "") + due.format(DATE);
        if (km >= 0 && current >= 0) {
            String distance = km <= current ? "Пробег достигнут" : "Осталось " + (km-current) + " км";
            result += (result.isEmpty() ? "" : " · ") + distance;
        }
        return result.isEmpty() ? "Срок не задан" : result;
    }

    private DashboardRecords() {}
}
