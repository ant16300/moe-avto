package ru.ant16300.moeavto;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Each record is independently authenticated. A terminal frame and the authenticated record
 * counts prevent a truncated, reordered, extended or partially restored archive.
 */
final class BackupArchive {
    private static final byte[] FORMAT = {'M', 'O', 'E', 'A', 'V', 'T', 'O', 2};
    static final int MAX_RECORD = 1024 * 1024;
    static final int MAX_COUNT = 100_000;
    private static final int TAG_BYTES = 16;
    static final long MAX_PAYLOAD_BYTES = Math.min(128L * 1024 * 1024,
            Runtime.getRuntime().maxMemory() / 4);

    private BackupArchive() {}

    static final class ArchiveTooLargeException extends IOException {
        ArchiveTooLargeException() {
            super("Backup exceeds supported size");
        }
    }

    // Account for actual UTF-8 frame sizes rather than imposing a tiny
    // independent PDF quota. Reserve two record-sized frames for new entries.
    static void ensureRoomForAttachments(GarageStore.Snapshot snapshot, JSONArray additions)
            throws ArchiveTooLargeException, JSONException {
        if(snapshot.cars.length()>MAX_COUNT || snapshot.events.length()>MAX_COUNT
            || (long)snapshot.notebook.length()+additions.length()>MAX_COUNT)
            throw new ArchiveTooLargeException();
        JSONObject header=new JSONObject().put("cars",snapshot.cars.length())
            .put("events",snapshot.events.length()).put("notebook",snapshot.notebook.length()+additions.length())
            .put("selected",snapshot.selected).put("theme",snapshot.theme);
        long limit=MAX_PAYLOAD_BYTES-2L*MAX_RECORD;
        long used=frameSize(header.toString())+TAG_BYTES; // terminal frame
        for(JSONArray records:new JSONArray[]{snapshot.cars,snapshot.events,snapshot.notebook,additions}){
            for(int i=0;i<records.length();i++){
                used+=frameSize(records.getJSONObject(i).toString());
                if(used>limit)throw new ArchiveTooLargeException();
            }
        }
        if(used>limit)throw new ArchiveTooLargeException();
    }

    private static int frameSize(String text)throws ArchiveTooLargeException{
        int bytes=text.getBytes(StandardCharsets.UTF_8).length;
        if(bytes>MAX_RECORD)throw new ArchiveTooLargeException();
        return bytes+TAG_BYTES;
    }

    static void write(OutputStream output, GarageStore.Snapshot snapshot, char[] password)
            throws IOException, GeneralSecurityException, JSONException {
        BackupSnapshot.validate(snapshot.cars, snapshot.events, snapshot.notebook, snapshot.selected, snapshot.theme);
        if (password == null) {
            PlainBackupArchive.write(output, snapshot);
            return;
        }
        byte[] salt = new byte[16];
        byte[] prefix = new byte[8];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(prefix);
        CipherFrames frames = new CipherFrames(password, salt, prefix);

        DataOutputStream data = new DataOutputStream(output);
        data.write(FORMAT);
        data.write(salt);
        data.write(prefix);
        JSONObject header = new JSONObject().put("cars", snapshot.cars.length())
                .put("events", snapshot.events.length()).put("notebook", snapshot.notebook.length())
                .put("selected", snapshot.selected).put("theme", snapshot.theme);
        frames.write(data, header.toString());
        for (JSONArray entries : new JSONArray[]{snapshot.cars, snapshot.events, snapshot.notebook}) {
            if (entries.length() > MAX_COUNT) throw new ArchiveTooLargeException();
            for (int i = 0; i < entries.length(); i++) frames.write(data, entries.getJSONObject(i).toString());
        }
        frames.write(data, "");
        data.flush();
    }

    static GarageStore.Snapshot read(InputStream input, char[] password)
            throws IOException, GeneralSecurityException, JSONException {
        BufferedInputStream buffered = new BufferedInputStream(input);
        buffered.mark(FORMAT.length);
        DataInputStream data = new DataInputStream(buffered);
        byte[] format = new byte[FORMAT.length];
        data.readFully(format);
        if (PlainBackupArchive.matches(format)) {
            buffered.reset();
            return PlainBackupArchive.read(buffered);
        }
        if (password == null || password.length == 0) {
            throw new GeneralSecurityException("Password required for encrypted backup");
        }
        if (!Arrays.equals(FORMAT, format)) {
            buffered.reset();
            return BackupSnapshot.decode(EncryptedBackup.read(buffered, password));
        }

        byte[] salt = new byte[16];
        byte[] prefix = new byte[8];
        data.readFully(salt);
        data.readFully(prefix);
        CipherFrames frames = new CipherFrames(password, salt, prefix);
        JSONObject header = new JSONObject(frames.read(data));
        JSONArray cars = readRecords(data, frames, header.getInt("cars"));
        JSONArray events = readRecords(data, frames, header.getInt("events"));
        JSONArray notebook = readRecords(data, frames, header.getInt("notebook"));
        if (!frames.read(data).isEmpty() || data.read() != -1) {
            throw new IOException("Invalid backup ending");
        }
        return BackupSnapshot.validate(cars, events, notebook, header.getInt("selected"),
                header.getString("theme"));
    }

    /** Inspect only the eight-byte signature. Caller closes the stream. */
    static boolean requiresPassword(InputStream input) throws IOException {
        byte[] signature = new byte[FORMAT.length];
        new DataInputStream(input).readFully(signature);
        if (PlainBackupArchive.matches(signature)) return false;
        if (Arrays.equals(FORMAT, signature)
                || Arrays.equals(new byte[]{'M','O','E','A','V','T','O',1}, signature)) return true;
        throw new IOException("Unsupported backup format");
    }

    private static JSONArray readRecords(DataInputStream data, CipherFrames frames, int count)
            throws IOException, GeneralSecurityException, JSONException {
        if (count < 0 || count > MAX_COUNT) throw new IOException("Invalid backup record count");
        JSONArray records = new JSONArray();
        for (int i = 0; i < count; i++) records.put(new JSONObject(frames.read(data)));
        return records;
    }

    private static final class CipherFrames {
        private final SecretKeySpec key;
        private final byte[] prefix;
        private int index;
        private long bytes;
        private void reserve(int length) throws ArchiveTooLargeException {
            if (length > MAX_RECORD + TAG_BYTES || bytes + length > MAX_PAYLOAD_BYTES) {
                throw new ArchiveTooLargeException();
            }
            bytes += length;
        }

        CipherFrames(char[] password, byte[] salt, byte[] prefix) throws GeneralSecurityException {
            this.prefix = prefix;
            PBEKeySpec spec = new PBEKeySpec(password, salt, 600_000, 256);
            byte[] raw = null;
            try {
                raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
                key = new SecretKeySpec(raw, "AES");
            } finally {
                spec.clearPassword();
                if (raw != null) Arrays.fill(raw, (byte) 0);
            }
        }

        private Cipher cipher(int mode) throws GeneralSecurityException {
            byte[] nonce = ByteBuffer.allocate(12).put(prefix).putInt(index++).array();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(TAG_BYTES * 8, nonce));
            cipher.updateAAD(FORMAT);
            return cipher;
        }

        void write(DataOutputStream output, String text) throws IOException, GeneralSecurityException {
            byte[] raw = text.getBytes(StandardCharsets.UTF_8);
            try {
                reserve(raw.length + TAG_BYTES);
                byte[] ciphertext = cipher(Cipher.ENCRYPT_MODE).doFinal(raw);
                output.writeInt(ciphertext.length);
                output.write(ciphertext);
            } finally {
                Arrays.fill(raw, (byte) 0);
            }
        }

        String read(DataInputStream input) throws IOException, GeneralSecurityException {
            int length = input.readInt();
            if (length < TAG_BYTES) throw new IOException("Invalid backup frame length");
            reserve(length);
            byte[] ciphertext = new byte[length];
            input.readFully(ciphertext);
            byte[] raw = cipher(Cipher.DECRYPT_MODE).doFinal(ciphertext);
            try {
                return new String(raw, StandardCharsets.UTF_8);
            } finally {
                Arrays.fill(raw, (byte) 0);
            }
        }
    }
}
