package ru.ant16300.moeavto;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Plain, bounded archive. SHA-256 detects corruption, not malicious tampering. */
final class PlainBackupArchive {
    private static final byte[] FORMAT = {'M','O','E','A','V','T','O',3};
    private PlainBackupArchive() {}

    static boolean matches(byte[] signature) { return Arrays.equals(FORMAT, signature); }

    static void write(OutputStream output, GarageStore.Snapshot snapshot)
            throws IOException, GeneralSecurityException, JSONException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        DigestOutputStream checked = new DigestOutputStream(output, digest);
        DataOutputStream data = new DataOutputStream(checked);
        data.write(FORMAT);
        Frames frames = new Frames();
        JSONObject header = new JSONObject().put("cars", snapshot.cars.length())
                .put("events", snapshot.events.length()).put("notebook", snapshot.notebook.length())
                .put("selected", snapshot.selected).put("theme", snapshot.theme);
        frames.write(data, header.toString());
        for (JSONArray entries : new JSONArray[]{snapshot.cars, snapshot.events, snapshot.notebook}) {
            if (entries.length() > BackupArchive.MAX_COUNT) throw new BackupArchive.ArchiveTooLargeException();
            for (int i = 0; i < entries.length(); i++) frames.write(data, entries.getJSONObject(i).toString());
        }
        frames.write(data, "");
        checked.on(false);
        data.write(digest.digest());
        data.flush();
    }

    static GarageStore.Snapshot read(InputStream input)
            throws IOException, GeneralSecurityException, JSONException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        DigestInputStream checked = new DigestInputStream(input, digest);
        DataInputStream data = new DataInputStream(checked);
        byte[] format = new byte[FORMAT.length];
        data.readFully(format);
        if (!matches(format)) throw new IOException("Unsupported backup format");
        Frames frames = new Frames();
        JSONObject header = new JSONObject(frames.read(data));
        JSONArray cars = readRecords(data, frames, header.getInt("cars"));
        JSONArray events = readRecords(data, frames, header.getInt("events"));
        JSONArray notebook = readRecords(data, frames, header.getInt("notebook"));
        if (!frames.read(data).isEmpty()) throw new IOException("Invalid plain backup ending");
        checked.on(false);
        byte[] expected = new byte[32];
        data.readFully(expected);
        if (!MessageDigest.isEqual(digest.digest(), expected) || data.read() != -1) {
            throw new IOException("Backup checksum mismatch");
        }
        return BackupSnapshot.validate(cars, events, notebook, header.getInt("selected"),
                header.getString("theme"));
    }

    private static JSONArray readRecords(DataInputStream data, Frames frames, int count)
            throws IOException, JSONException {
        if (count < 0 || count > BackupArchive.MAX_COUNT) throw new IOException("Invalid backup record count");
        JSONArray records = new JSONArray();
        for (int i = 0; i < count; i++) records.put(new JSONObject(frames.read(data)));
        return records;
    }

    private static final class Frames {
        private long bytes;
        private void reserve(int length) throws BackupArchive.ArchiveTooLargeException {
            if (length < 0 || length > BackupArchive.MAX_RECORD
                    || bytes + 4L + length > BackupArchive.MAX_PAYLOAD_BYTES)
                throw new BackupArchive.ArchiveTooLargeException();
            bytes += 4L + length;
        }

        void write(DataOutputStream output, String text) throws IOException {
            byte[] raw = text.getBytes(StandardCharsets.UTF_8);
            try {
                reserve(raw.length);
                output.writeInt(raw.length);
                output.write(raw);
            } finally { Arrays.fill(raw, (byte) 0); }
        }

        String read(DataInputStream input) throws IOException {
            int length = input.readInt();
            reserve(length);
            byte[] raw = new byte[length];
            input.readFully(raw);
            try {
                return StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(raw)).toString();
            } finally { Arrays.fill(raw, (byte) 0); }
        }
    }
}
