package ru.ant16300.moeavto;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class RepairAttachmentTest {
    private byte[] sample() { return "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.US_ASCII); }

    @Test public void boundedImportChecksSignatureAndSize() throws Exception {
        assertArrayEquals(sample(), RepairAttachment.readPdf(new ByteArrayInputStream(sample())));
        for (byte[] bytes : new byte[][]{new byte[16],new byte[RepairAttachment.MAX_BYTES+1]}) {
            try {
                RepairAttachment.readPdf(new ByteArrayInputStream(bytes));
                fail("Invalid or oversized attachment accepted");
            } catch (java.io.IOException expected) {}
        }
    }

    @Test public void attachmentRequiresMatchingRepairAndIsSeparateFromEvent() throws Exception {
        JSONArray cars = new JSONArray().put(new JSONObject().put("id","a").put("name","Auto").put("km",1));
        JSONArray events = new JSONArray().put(new JSONObject().put("id","e").put("car","a")
                .put("type","Ремонт").put("cost",1).put("km",1).put("time",1));
        JSONObject attachment = RepairAttachment.newPdf("a","e","check.pdf",sample());
        JSONArray notes = new JSONArray().put(attachment);
        BackupSnapshot.validate(cars,events,notes,0,"dark");
        assertArrayEquals(sample(),RepairAttachment.decode(attachment));
        assertFalse(events.getJSONObject(0).has("payload"));
        attachment.put("event","missing");
        try {
            BackupSnapshot.validate(cars,events,notes,0,"dark");
            fail("Orphan attachment accepted");
        } catch (org.json.JSONException expected) {}
        attachment.put("event","e");
        RepairAttachment.removeForEvent(notes,"b","e");
        assertEquals(1,notes.length());
        RepairAttachment.removeForEvent(notes,"a","e");
        assertEquals(0,notes.length());
    }
}
