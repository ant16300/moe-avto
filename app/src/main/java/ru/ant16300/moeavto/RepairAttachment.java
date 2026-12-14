package ru.ant16300.moeavto;

import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/** Small PDF files are independent encrypted-backup records, not inline event payloads. */
final class RepairAttachment {
    static final String KIND = "attachment";
    static final int MAX_BYTES = 600 * 1024;
    static final int MAX_PER_EVENT = 8;

    private RepairAttachment() {}

    static boolean isAttachment(JSONObject value) {
        return value != null && KIND.equals(value.optString("kind"));
    }

    static boolean belongsTo(JSONObject value, String car, String event) {
        return isAttachment(value) && car.equals(value.optString("car"))
                && event.equals(value.optString("event"));
    }

    static byte[] readPdf(InputStream input) throws IOException {
        if (input == null) throw new IOException("Cannot read PDF");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = input.read(buffer)) != -1) {
            if (n == 0) continue;
            if (out.size() + n > MAX_BYTES) throw new IOException("PDF exceeds size limit");
            out.write(buffer, 0, n);
        }
        byte[] bytes = out.toByteArray();
        if (!hasPdfHeader(bytes)) throw new IOException("Invalid PDF signature");
        return bytes;
    }

    static boolean hasPdfHeader(byte[] bytes) {
        return bytes != null && bytes.length >= 8 && bytes.length <= MAX_BYTES
                && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D'
                && bytes[3] == 'F' && bytes[4] == '-'
                && bytes[5] >= '0' && bytes[5] <= '9' && bytes[6] == '.'
                && bytes[7] >= '0' && bytes[7] <= '9';
    }

    static byte[] decode(JSONObject note) throws JSONException {
        String encoded = note.getString("payload");
        if (encoded.length() > ((MAX_BYTES + 2) / 3) * 4)
            throw new JSONException("Attachment exceeds size limit");
        try {
            byte[] data = Base64.decode(encoded, Base64.NO_WRAP);
            if (!hasPdfHeader(data)) throw new JSONException("Invalid PDF attachment");
            return data;
        } catch (IllegalArgumentException bad) {
            throw new JSONException("Invalid attachment encoding");
        }
    }

    static JSONObject newPdf(String car, String event, String title, byte[] bytes) throws JSONException {
        if (car.isEmpty() || event.isEmpty() || !hasPdfHeader(bytes))
            throw new JSONException("Invalid attachment");
        String name = title == null ? "" : title.replaceAll("[\\p{Cntrl}/\\\\]", " ").trim();
        if (name.length() > 120) name = name.substring(0,120);
        if (name.isEmpty()) name = "Документ.pdf";
        return new JSONObject().put("kind", KIND).put("id", UUID.randomUUID().toString())
                .put("car", car).put("event", event).put("title", name)
                .put("mime", "application/pdf").put("payload", Base64.encodeToString(bytes, Base64.NO_WRAP));
    }

    static void validateAll(JSONArray events, JSONArray notebook) throws JSONException {
        java.util.HashMap<String, String> owners = new java.util.HashMap<>();
        java.util.HashSet<String> ambiguous = new java.util.HashSet<>();
        for (int i = 0; i < events.length(); i++) {
            JSONObject event = events.getJSONObject(i);
            String id = event.optString("id");
            if (id.isEmpty()) continue;
            String key = event.optString("car") + "\u0000" + id;
            if (owners.put(key, event.optString("type")) != null) ambiguous.add(key);
        }
        java.util.HashMap<String, Integer> counts = new java.util.HashMap<>();
        for (int i = 0; i < notebook.length(); i++) {
            JSONObject note = notebook.getJSONObject(i);
            if (!isAttachment(note)) continue;
            String key = note.getString("car") + "\u0000" + note.getString("event");
            String type = owners.get(key);
            if (ambiguous.contains(key) || !("ТО".equals(type) || "Ремонт".equals(type))
                    || !"application/pdf".equals(note.getString("mime"))
                    || note.optString("title").length() > 120)
                throw new JSONException("Invalid attachment owner or metadata");
            int count = counts.getOrDefault(key,0) + 1;
            if (count > MAX_PER_EVENT) throw new JSONException("Too many attachments");
            counts.put(key,count);
            decode(note);
        }
    }

    static void removeForEvent(JSONArray notes, String car, String event) {
        if (event.isEmpty()) return;
        for (int i = notes.length()-1; i >= 0; i--) {
            if (belongsTo(notes.optJSONObject(i),car,event)) notes.remove(i);
        }
    }
}
