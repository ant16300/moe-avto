package ru.ant16300.moeavto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import org.json.JSONObject;
import org.json.JSONException;

/** Derive a single notification from its owning record; no duplicate notebook entry. */
final class RecordReminder {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    static boolean supported(String kind) {
        return "plan".equals(kind) || "document".equals(kind) || "part".equals(kind);
    }

    static JSONObject from(JSONObject record, ZoneId zone) {
        if (record == null || !record.optBoolean("notifyRecord")) return null;
        String kind = record.optString("kind");
        if (!supported(kind) || ("part".equals(kind) && record.optBoolean("shopping"))) return null;
        String id = record.optString("id"), car = record.optString("car");
        if (id.isEmpty() || car.isEmpty()) return null;
        int lead = record.optInt("notifyLeadDays", -1);
        if (lead < 0 || lead > 365) return null;
        String dateField = "plan".equals(kind) ? "field0" : "document".equals(kind) ? "field1" : "field6";
        String rawDate = record.optString(dateField).trim();
        try {
            JSONObject result = new JSONObject().put("id", id).put("car", car).put("kind", "reminder")
                    .put("title", ("plan".equals(kind) ? "Предстоящая работа: " : "part".equals(kind)
                    ? "Гарантия: " : "Срок документа: ") + record.optString("title"));
            if (!rawDate.isEmpty()) {
                LocalDate date = LocalDate.parse(rawDate, DATE);
                if (date.getYear() < 2000 || date.getYear() > 9999) return null;
                long deadline = date.minusDays(lead).atTime(LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli();
                result.put("date", deadline).put("sourceDate", rawDate);
            }
            if ("plan".equals(kind) && !record.optString("field1").isEmpty()) {
                long km = Long.parseLong(record.optString("field1"));
                if (km < 0) return null;
                result.put("km", km);
            }
            if (!result.has("date") && !result.has("km")) return null;
            return result;
        } catch (JSONException | java.time.DateTimeException | NumberFormatException invalid) {
            return null;
        }
    }

    static String summary(JSONObject derived) {
        if (!derived.has("sourceDate")) return ReminderRules.summary(derived);
        String result = "Срок: " + derived.optString("sourceDate");
        if (derived.has("km")) result += " или " + derived.optLong("km") + " км";
        return result;
    }

    private RecordReminder() {}
}
