package ru.ant16300.moeavto;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ReminderRules {
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu HH:mm", Locale.ROOT)
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);

    private ReminderRules() {}

    static boolean active(JSONObject reminder) {
        return reminder != null && "reminder".equals(reminder.optString("kind"))
                && !reminder.optBoolean("completed");
    }

    static boolean isDue(JSONObject reminder, JSONObject car, long now) {
        long date = reminder.optLong("date", -1);
        long km = reminder.optLong("km", -1);
        long hours = reminder.optLong("hours", -1);
        return (date >= 0 && date <= now)
                || (km >= 0 && car.optLong("km", -1) >= km)
                || (hours >= 0 && car.optLong("hours", -1) >= hours);
    }

    static JSONObject next(JSONArray notes, JSONObject car) {
        JSONObject next = null;
        long bestDate = Long.MAX_VALUE;
        long now = System.currentTimeMillis();
        for (int i = 0; i < notes.length(); i++) {
            JSONObject note = notes.optJSONObject(i);
            if (!active(note) || !car.optString("id").equals(note.optString("car"))) continue;
            if (isDue(note, car, now)) return note;
            long date = note.optLong("date", Long.MAX_VALUE);
            if (next == null || date < bestDate) {
                next = note;
                bestDate = date;
            }
        }
        return next;
    }

    static String summary(JSONObject note) {
        List<String> conditions = new ArrayList<>();
        long date = note.optLong("date", -1);
        if (date >= 0) conditions.add(Instant.ofEpochMilli(date).atZone(ZoneId.systemDefault()).format(DATE));
        if (note.has("km")) conditions.add(note.optLong("km") + " км");
        if (note.has("hours")) conditions.add(note.optLong("hours") + " моточасов");
        return String.join(" или ", conditions);
    }

    static JSONObject complete(JSONObject note, JSONObject car, long now) throws JSONException {
        JSONObject updated = new JSONObject(note.toString());
        long date = note.optLong("date", -1);
        long km = note.optLong("km", -1);
        long hours = note.optLong("hours", -1);
        long days = note.optLong("repeatDays", 0);
        long kmInterval = note.optLong("repeatKm", 0);
        long hourInterval = note.optLong("repeatHours", 0);
        updated.remove("date");
        updated.remove("km");
        updated.remove("hours");
        if (date >= 0 && days > 0) {
            ZoneId zone = ZoneId.systemDefault();
            ZonedDateTime previous = Instant.ofEpochMilli(date).atZone(zone);
            ZonedDateTime today = Instant.ofEpochMilli(now).atZone(zone);
            ZonedDateTime base = previous.isAfter(today) ? previous
                    : ZonedDateTime.of(today.toLocalDate(), previous.toLocalTime(), zone);
            updated.put("date", base.plusDays(days).toInstant().toEpochMilli());
        }
        if (km >= 0 && kmInterval > 0) {
            updated.put("km", Math.addExact(Math.max(km, car.optLong("km", 0)), kmInterval));
        }
        if (hours >= 0 && hourInterval > 0) {
            updated.put("hours", Math.addExact(Math.max(hours, car.optLong("hours", 0)), hourInterval));
        }
        if (!updated.has("date") && !updated.has("km") && !updated.has("hours")) {
            updated = new JSONObject(note.toString());
            updated.put("completed", true);
        }
        return updated;
    }
}
