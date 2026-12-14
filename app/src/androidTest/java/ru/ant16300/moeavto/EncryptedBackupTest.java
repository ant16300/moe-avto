package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.security.GeneralSecurityException;
import java.util.UUID;

import androidx.test.platform.app.InstrumentationRegistry;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
public final class EncryptedBackupTest {
    @Test public void restoresIntoAnotherDatabase() throws Exception {
        String name = "restore-" + UUID.randomUUID();
        android.content.Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        JSONArray cars = new JSONArray("[{\"id\":\"a\",\"name\":\"Лада\",\"km\":42}]");
        cars.getJSONObject(0).put("headlightRegions", new JSONArray("[[0.1,0.2,0.3,0.4],[0.6,0.2,0.8,0.4]]"));
        cars.getJSONObject(0).put(PhotoSupport.KEY, "test-photo-data");
        JSONArray events = new JSONArray("[{\"car\":\"a\",\"type\":\"ТО\",\"cost\":2500,\"time\":1,\"km\":42}]");
        JSONArray notebook = new JSONArray("[{\"id\":\"n1\",\"car\":\"a\",\"kind\":\"document\","
                + "\"title\":\"СТС\",\"photo\":\"test-data\"}]");
        GarageStore.Snapshot source = new GarageStore.Snapshot(cars, events, 0, "dark", notebook);
        char[] password = "тестовый пароль".toCharArray();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        BackupArchive.write(output, source, password);
        GarageStore.Snapshot decoded = BackupArchive.read(
                new ByteArrayInputStream(output.toByteArray()), password);

        try (GarageStore destination = new GarageStore(context, name, name)) {
            destination.save(decoded);
            GarageStore.Snapshot restored = destination.load();
            assertEquals(cars.toString(), restored.cars.toString());
            assertEquals(2, restored.cars.getJSONObject(0).getJSONArray("headlightRegions").length());
            assertEquals(events.toString(), restored.events.toString());
            assertEquals(notebook.toString(), restored.notebook.toString());
            assertEquals("dark", restored.theme);
        } finally {
            context.deleteDatabase(name);
        }
    }

    @Test public void backupFilenameAndShareGrantAreSafe() {
        assertEquals("Моё авто — 2026-12-14_09-08-07.moeavto",
                BackupController.backupName(java.time.LocalDateTime.of(2026,12,14,9,8,7)));
        android.net.Uri uri=android.net.Uri.parse("content://test.documents/document/backup");
        android.content.Intent share=BackupController.shareIntent(uri);
        assertEquals(android.content.Intent.ACTION_SEND, share.getAction());
        assertEquals(uri, share.getParcelableExtra(android.content.Intent.EXTRA_STREAM));
        assertEquals(uri, share.getClipData().getItemAt(0).getUri());
        assertEquals(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION, share.getFlags());
        assertEquals(1, share.getExtras().size());
    }

    @Test public void rejectsWrongPasswordAndTampering() throws Exception {
        char[] password = "тестовый пароль".toCharArray();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        EncryptedBackup.write(output, "Проверка", password);
        byte[] encoded = output.toByteArray();
        expectRejected(encoded, "другой пароль".toCharArray());
        encoded[encoded.length - 1] ^= 1;
        expectRejected(encoded, password);
    }

    @Test public void streamingBackupRejectsMissingEndAndReadsLegacy() throws Exception {
        char[] password = "тестовый пароль".toCharArray();
        GarageStore.Snapshot source = new GarageStore.Snapshot(new JSONArray(), new JSONArray(), 0);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        BackupArchive.write(output, source, password);
        byte[] bytes = output.toByteArray();
        try {
            BackupArchive.read(new ByteArrayInputStream(bytes, 0, bytes.length - 1), password);
            fail("Truncated streaming archive was accepted");
        } catch (java.io.IOException expected) {
            // Expected incomplete authentication frame.
        }

        output.reset();
        EncryptedBackup.write(output, BackupSnapshot.encode(source), password);
        assertEquals(0, BackupArchive.read(
                new ByteArrayInputStream(output.toByteArray()), password).cars.length());
    }

    @Test public void rejectsOversizedRecordWhenWritingArchive() throws Exception {
        char[] password = "тестовый пароль".toCharArray();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        char[] description = new char[1024 * 1024];
        java.util.Arrays.fill(description, 'x');
        org.json.JSONObject vehicle = new org.json.JSONObject()
                .put("id", "a").put("name", "Лада").put("km", 42)
                .put("notes", new String(description));
        GarageStore.Snapshot source = new GarageStore.Snapshot(
                new JSONArray().put(vehicle), new JSONArray(), 0);

        try {
            BackupArchive.write(output, source, password);
            fail("A record too large for restore was exported");
        } catch (BackupArchive.ArchiveTooLargeException expected) {
            // Export must surface the same limit as restore.
        }
    }

    private void expectRejected(byte[] encoded, char[] password) throws Exception {
        try {
            EncryptedBackup.read(new ByteArrayInputStream(encoded), password);
            fail("Invalid backup should be rejected");
        } catch (GeneralSecurityException expected) {
            // Authentication is checked before any data is returned.
        }
    }
}
