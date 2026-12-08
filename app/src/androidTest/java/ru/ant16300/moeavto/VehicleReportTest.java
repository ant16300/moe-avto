package ru.ant16300.moeavto;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.graphics.pdf.PdfRenderer;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class VehicleReportTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void csvOmitsPersonalFieldsAndOtherCars() throws Exception {
        VehicleReport report = report(true);
        Intent share = report.createShareIntent(context, false);
        assertEquals("text/csv", share.getType());
        assertTrue((share.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        Uri uri = share.getParcelableExtra(Intent.EXTRA_STREAM);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getContentResolver().openInputStream(uri), StandardCharsets.UTF_8))) {
            StringBuilder contents = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                contents.append(line);
            }
            assertTrue(contents.toString().contains("2500,00"));
            assertFalse(contents.toString().contains("личные сведения"));
            assertFalse(contents.toString().contains("личный автомобиль"));
            assertFalse(contents.toString().contains("6780,00"));
        }
    }

    @Test public void pdfCanBeOpenedByAndroidRenderer() throws Exception {
        Intent share = report(false).createShareIntent(context, true);
        assertEquals("application/pdf", share.getType());
        Uri uri = share.getParcelableExtra(Intent.EXTRA_STREAM);
        ParcelFileDescriptor descriptor = context.getContentResolver().openFileDescriptor(uri, "r");
        try (PdfRenderer renderer = new PdfRenderer(descriptor)) {
            assertEquals(1, renderer.getPageCount());
        }
    }

    private VehicleReport report(boolean redact) throws Exception {
        JSONObject car = new JSONObject("{\"id\":\"a\",\"name\":\"личный автомобиль\",\"km\":30}");
        JSONArray events = new JSONArray("[{\"car\":\"a\",\"type\":\"ТО\",\"cost\":2500,"
                + "\"time\":1,\"km\":30,\"description\":\"личные сведения\"},"
                + "{\"car\":\"b\",\"type\":\"ТО\",\"cost\":6780,\"time\":1,\"km\":40}]");
        return new VehicleReport(car, events, redact);
    }
}
