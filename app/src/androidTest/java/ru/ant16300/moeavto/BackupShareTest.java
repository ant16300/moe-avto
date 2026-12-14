package ru.ant16300.moeavto;

import android.content.Intent;
import android.net.Uri;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class BackupShareTest {
    @Test public void shareGrantsOnlyReadAccessToSelectedEncryptedFile() {
        Uri uri = Uri.parse("content://example.documents/document/backup");
        Intent intent = BackupController.shareIntent(uri);
        assertEquals(Intent.ACTION_SEND, intent.getAction());
        assertEquals("application/octet-stream", intent.getType());
        assertEquals(uri, intent.getParcelableExtra(Intent.EXTRA_STREAM));
        assertEquals(1, intent.getClipData().getItemCount());
        assertEquals(uri, intent.getClipData().getItemAt(0).getUri());
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.getFlags());
        assertFalse(intent.hasExtra(Intent.EXTRA_TEXT));
    }

    @Test public void unsafeFileUriIsRejected() {
        try {
            BackupController.shareIntent(Uri.parse("file:///data/private"));
            fail("File URI accepted");
        } catch (IllegalArgumentException expected) {}
    }

    @Test public void backupNamesContainDateAndTime() {
        String name = BackupController.backupName(1797249600000L);
        assertTrue(name.startsWith("Моё авто — "));
        assertTrue(name.endsWith(".moeavto"));
        assertFalse(name.contains(":"));
        assertNotEquals(name, BackupController.backupName(1797249660000L));
    }
}
