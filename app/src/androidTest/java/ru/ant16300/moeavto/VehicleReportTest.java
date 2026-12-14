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

    @Test public void buyerDefaultsAndExplicitFieldsMatchPreviewAndExport()throws Exception{
        JSONObject car=new JSONObject().put("id","a").put("name","Test private car").put("km",34567)
            .put("vin","SECRET_VIN").put("plate","SECRET_PLATE");
        JSONArray history=new JSONArray().put(new JSONObject().put("car","a").put("type","Ремонт")
            .put("time",1000).put("km",34000).put("cost",4321).put("description","PRIVATE_NOTE")
            .put("service","PRIVATE_SERVICE").put("serviceContact","SECRET_PHONE").put("photo","SECRET_PHOTO"))
            .put(new JSONObject().put("car","b").put("type","ТО").put("time",1000).put("km",88888)
                .put("cost",8765).put("description","OTHER_CAR"))
            .put(new JSONObject().put("car","a").put("type","Заправка").put("time",1000).put("km",33333).put("cost",123));
        VehicleReport safe=new VehicleReport(car,history,VehicleReport.BuyerFields.defaults());
        String preview=safe.preview();
        assertTrue(preview.contains("34000"));
        assertTrue(preview.contains(VehicleReport.BUYER_NOTICE));
        for(String secret:new String[]{"Test private car","4321","PRIVATE_NOTE","PRIVATE_SERVICE","SECRET_","OTHER_CAR","88888","Заправка"})
            assertFalse(secret,preview.contains(secret));
        VehicleReport custom=new VehicleReport(car,history,new VehicleReport.BuyerFields(true,false,true,false,true));
        preview=custom.preview();
        assertTrue(preview.contains("Test private car"));
        assertTrue(preview.contains("PRIVATE_NOTE"));
        assertTrue(preview.contains("4321,00"));
        for(String secret:new String[]{"34567","34000","PRIVATE_SERVICE","SECRET_","OTHER_CAR"})
            assertFalse(secret,preview.contains(secret));
        Intent share=custom.createShareIntent(context,false);
        Uri uri=share.getParcelableExtra(Intent.EXTRA_STREAM);
        assertEquals(uri,share.getClipData().getItemAt(0).getUri());
        StringBuilder csv=new StringBuilder();
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(context.getContentResolver().openInputStream(uri),StandardCharsets.UTF_8))){
            String line;while((line=reader.readLine())!=null)csv.append(line).append('\n');
        }
        assertTrue(csv.toString().contains("PRIVATE_NOTE"));
        assertTrue(csv.toString().contains(VehicleReport.BUYER_NOTICE));
        for(String secret:new String[]{"34567","34000","PRIVATE_SERVICE","SECRET_","OTHER_CAR"})
            assertFalse(secret,csv.toString().contains(secret));
        Uri pdf=safe.createShareIntent(context,true).getParcelableExtra(Intent.EXTRA_STREAM);
        try(PdfRenderer renderer=new PdfRenderer(context.getContentResolver().openFileDescriptor(pdf,"r"))){
            assertEquals(1,renderer.getPageCount());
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
