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
        return next(notes,car,null,System.currentTimeMillis(),ZoneId.systemDefault());
    }

    static JSONObject next(JSONArray notes,JSONObject car,Double daily,long now,ZoneId zone) {
        JSONObject next = null;
        long bestDate = Long.MAX_VALUE,bestKm=Long.MAX_VALUE,bestHours=Long.MAX_VALUE;
        for (int i = 0; i < notes.length(); i++) {
            JSONObject note = notes.optJSONObject(i);
            if (!active(note) || !car.optString("id").equals(note.optString("car"))) continue;
            if (isDue(note, car, now)) return note;
            long date = note.optLong("date", Long.MAX_VALUE);
            java.time.LocalDate forecast=estimate(note,car,daily,now,zone);
            if(forecast!=null)date=Math.min(date,forecast.atStartOfDay(zone).toInstant().toEpochMilli());
            long km=note.optLong("km",Long.MAX_VALUE);
            long hours=note.optLong("hours",Long.MAX_VALUE);
            if (next == null || date < bestDate || (date==bestDate && (km<bestKm || (km==bestKm&&hours<bestHours)))) {
                next = note;
                bestDate = date;
                bestKm=km;bestHours=hours;
            }
        }
        return next;
    }

    static int[] status(JSONArray notes, JSONObject car, long now) {
        int activeCount=0,dueCount=0;
        for(int i=0;i<notes.length();i++){
            JSONObject note=notes.optJSONObject(i);
            if(!active(note)||!car.optString("id").equals(note.optString("car")))continue;
            activeCount++;
            if(isDue(note,car,now))dueCount++;
        }
        return new int[]{activeCount,dueCount};
    }

    /** Estimate from dated odometer readings over the last 90 days; never infer a date
     * from a single reading or a contradictory odometer history. */
    static Double dailyDistance(JSONArray events, JSONObject car, long now, ZoneId zone) {
        java.time.LocalDate today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        java.util.TreeMap<java.time.LocalDate,Long> readings=new java.util.TreeMap<>();
        long current=car.optLong("km",-1);
        for(int i=0;i<events.length();i++){
            JSONObject event=events.optJSONObject(i);
            if(event==null||!car.optString("id").equals(event.optString("car"))||!event.has("time"))continue;
            long time=event.optLong("time",-1),km=event.optLong("km",-1);
            if(time<0||km<0||time>now)continue;
            java.time.LocalDate day=Instant.ofEpochMilli(time).atZone(zone).toLocalDate();
            if(day.isBefore(today.minusDays(90)))continue;
            readings.merge(day,km,Math::max);
        }
        OdometerReadings.merge(car, readings, now, zone);
        if(readings.size()<2)return null;
        long previous=-1;
        for(long km:readings.values()){
            if(km<previous)return null;
            previous=km;
        }
        if(current<previous)return null;
        long days=java.time.temporal.ChronoUnit.DAYS.between(readings.firstKey(),readings.lastKey());
        long distance=readings.lastEntry().getValue()-readings.firstEntry().getValue();
        if(days<7||distance<=0||readings.lastKey().isBefore(today.minusDays(30)))return null;
        return distance/(double)days;
    }

    static java.time.LocalDate estimate(JSONObject note,JSONObject car,Double daily,long now,ZoneId zone){
        long target=note.optLong("km",-1),current=car.optLong("km",-1);
        if(!active(note)||daily==null||!Double.isFinite(daily)||daily<=0||current<0||target<=current||isDue(note,car,now))return null;
        double days=Math.ceil((target-current)/daily);
        if(days>3650)return null;
        java.time.LocalDate result=Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays((long)days);
        long date=note.optLong("date",-1);
        if(date>=0){
            java.time.LocalDate deadline=Instant.ofEpochMilli(date).atZone(zone).toLocalDate();
            if(deadline.isBefore(result))return null; // scheduled calendar date is already earlier
        }
        return result;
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
            // Oil intervals begin at the actual service odometer, even when changed early.
            long current=car.optLong("km",0);
            long baseKm="Замена масла".equalsIgnoreCase(note.optString("title").trim()) ? current : Math.max(km,current);
            updated.put("km", Math.addExact(baseKm, kmInterval));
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
