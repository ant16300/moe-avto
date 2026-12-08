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
        JSONArray events = new JSONArray("[{\"car\":\"a\",\"type\":\"ТО\",\"cost\":2500,\"time\":1,\"km\":42}]");
        GarageStore.Snapshot source = new GarageStore.Snapshot(cars, events, 0);
        char[] password = "тестовый пароль".toCharArray();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        EncryptedBackup.write(output, BackupSnapshot.encode(source), password);
        GarageStore.Snapshot decoded = BackupSnapshot.decode(EncryptedBackup.read(
                new ByteArrayInputStream(output.toByteArray()), password));

        try (GarageStore destination = new GarageStore(context, name, name)) {
            destination.save(decoded.cars, decoded.events, decoded.selected);
            GarageStore.Snapshot restored = destination.load();
            assertEquals(cars.toString(), restored.cars.toString());
            assertEquals(events.toString(), restored.events.toString());
        } finally {
            context.deleteDatabase(name);
        }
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

    private void expectRejected(byte[] encoded, char[] password) throws Exception {
        try {
            EncryptedBackup.read(new ByteArrayInputStream(encoded), password);
            fail("Invalid backup should be rejected");
        } catch (GeneralSecurityException expected) {
            // Authentication is checked before any data is returned.
        }
    }
}
