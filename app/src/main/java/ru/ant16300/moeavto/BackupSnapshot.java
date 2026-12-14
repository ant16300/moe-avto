package ru.ant16300.moeavto;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

final class BackupSnapshot {
    private BackupSnapshot() {}

    static String encode(GarageStore.Snapshot snapshot) throws JSONException {
        JSONObject data = new JSONObject();
        data.put("cars", snapshot.cars);
        data.put("events", snapshot.events);
        data.put("selected", snapshot.selected);
        data.put("theme", snapshot.theme);
        data.put("notebook", snapshot.notebook);
        return data.toString();
    }

    static GarageStore.Snapshot decode(String value) throws JSONException {
        JSONObject data = new JSONObject(value);
        return validate(data.getJSONArray("cars"), data.getJSONArray("events"),
                data.has("notebook") ? data.getJSONArray("notebook") : new JSONArray(),
                data.getInt("selected"), data.optString("theme", "system"));
    }

    static GarageStore.Snapshot validate(JSONArray cars, JSONArray events, JSONArray notebook,
            int selected, String theme) throws JSONException {
        if (selected < 0 || selected >= Math.max(1, cars.length())) {
            throw new JSONException("Invalid active car");
        }
        Set<String> carIds = new HashSet<>();
        for (int i = 0; i < cars.length(); i++) {
            JSONObject car = cars.getJSONObject(i);
            String id = car.getString("id");
            if (id.isEmpty() || !carIds.add(id) || car.getString("name").trim().isEmpty()
                    || car.getLong("km") < 0) {
                throw new JSONException("Invalid vehicle");
            }
        }
        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.getJSONObject(i);
            double cost = event.getDouble("cost");
            event.getLong("time");
            if (!carIds.contains(event.getString("car")) || event.getString("type").isEmpty()
                    || !Double.isFinite(cost) || cost < 0 || event.getLong("km") < 0) {
                throw new JSONException("Invalid event");
            }
        }
        if (!"light".equals(theme) && !"dark".equals(theme) && !"system".equals(theme)) {
            throw new JSONException("Invalid theme");
        }
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < notebook.length(); i++) {
            JSONObject note = notebook.getJSONObject(i);
            if (!carIds.contains(note.getString("car")) || !java.util.Arrays.asList("reminder", "part", "tires", "document", "contact", "workPlan", "mileageReminder", "pdfChunk")
                    .contains(note.getString("kind"))
                    || note.getString("title").trim().isEmpty() || note.getString("id").isEmpty()
                    || !ids.add(note.getString("id"))) {
                throw new JSONException("Invalid notebook entry");
            }
            if (WorkPlans.isPlan(note)) WorkPlans.validate(note);
            if ("mileageReminder".equals(note.optString("kind")) && !MileageRules.enabled(note))
                throw new JSONException("Invalid mileage reminder");
        }
        PdfAttachments.validate(events,notebook);
        return new GarageStore.Snapshot(cars, events, selected, theme, notebook);
    }
}
