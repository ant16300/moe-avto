package ru.ant16300.moeavto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class BackupProtectionTest {
    private GarageStore.Snapshot fixture() throws Exception {
        JSONArray cars = new JSONArray()
                .put(new JSONObject().put("id","a").put("name","Лада").put("km",42)
                        .put(PhotoSupport.KEY,"synthetic-photo"))
                .put(new JSONObject().put("id","b").put("name","Вторая машина").put("km",500));
        JSONArray events = new JSONArray().put(new JSONObject().put("id","e")
                .put("car","a").put("type","ТО").put("cost",2500).put("time",1).put("km",42));
        byte[] pdf = "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        JSONArray notebook = PdfAttachments.encode("a","e","чек.pdf",pdf);
        notebook.put(new JSONObject().put("id","r").put("kind","reminder").put("car","b")
                .put("title","Замена масла").put("km",1000).put("repeatKm",500));
        return new GarageStore.Snapshot(cars, events, 1, "dark", notebook);
    }

    private byte[] write(GarageStore.Snapshot source, char[] password) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        BackupArchive.write(out, source, password);
        return out.toByteArray();
    }

    @Test public void plainCopyNeedsNoPasswordAndRestoresAllRecords() throws Exception {
        GarageStore.Snapshot source = fixture();
        byte[] bytes = write(source, null);
        assertFalse(BackupArchive.requiresPassword(new ByteArrayInputStream(bytes)));
        GarageStore.Snapshot restored = BackupArchive.read(new ByteArrayInputStream(bytes), null);
        assertEquals(source.cars.toString(), restored.cars.toString());
        assertEquals(source.events.toString(), restored.events.toString());
        assertEquals(source.notebook.toString(), restored.notebook.toString());
        assertEquals(1, restored.selected);
        assertEquals("dark", restored.theme);
        JSONObject pdf = PdfAttachments.list(restored.notebook, "a", "e").get(0);
        assertArrayEquals("%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                PdfAttachments.decode(PdfAttachments.parts(restored.notebook, "a", "e",
                        pdf.getString("attachmentId"))));
    }

    @Test public void plainCopyRejectsDamagedTruncatedOrExtendedArchives() throws Exception {
        byte[] valid = write(fixture(), null);
        byte[] damaged = valid.clone();
        damaged[damaged.length - 1] ^= 1;
        for (byte[] invalid : new byte[][]{ damaged,
                Arrays.copyOf(valid, valid.length - 1), Arrays.copyOf(valid, valid.length + 1) }) {
            try {
                BackupArchive.read(new ByteArrayInputStream(invalid), null);
                fail("Invalid plain archive accepted");
            } catch (IOException expected) {}
        }
    }

    @Test public void optionalPasswordAndOldEncryptedCopiesAreStillSupported() throws Exception {
        char[] password = "тестовый пароль".toCharArray();
        GarageStore.Snapshot source = fixture();
        byte[] modern = write(source, password);
        assertTrue(BackupArchive.requiresPassword(new ByteArrayInputStream(modern)));
        ByteArrayOutputStream legacy = new ByteArrayOutputStream();
        EncryptedBackup.write(legacy, BackupSnapshot.encode(source), password);
        assertTrue(BackupArchive.requiresPassword(new ByteArrayInputStream(legacy.toByteArray())));
        for (byte[] encrypted : new byte[][]{modern, legacy.toByteArray()}) {
            assertEquals(source.notebook.toString(),
                    BackupArchive.read(new ByteArrayInputStream(encrypted), password).notebook.toString());
            try {
                BackupArchive.read(new ByteArrayInputStream(encrypted), null);
                fail("Protected backup opened without password");
            } catch (java.security.GeneralSecurityException expected) {}
            try {
                BackupArchive.read(new ByteArrayInputStream(encrypted), "wrong-password".toCharArray());
                fail("Protected backup opened with wrong password");
            } catch (java.security.GeneralSecurityException expected) {}
        }
    }
}
