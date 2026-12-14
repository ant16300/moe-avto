package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class RepairPdfViewerTest {
    private byte[] document() throws IOException {
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        PdfDocument pdf=new PdfDocument();
        try{
            for(int i=1;i<=2;i++){
                PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(300,600,i).create());
                Paint paint=new Paint();
                paint.setColor(Color.BLACK);
                paint.setTextSize(20);
                page.getCanvas().drawText("Service "+i,20,40,paint);
                pdf.finishPage(page);
            }
            pdf.writeTo(output);
        }finally{pdf.close();}
        return output.toByteArray();
    }

    @Test public void actualPdfCanBeOpenedPageByPageAfterEncryptedRestore() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        byte[] source=document();
        JSONArray cars=new JSONArray().put(new JSONObject().put("id","a").put("name","Auto").put("km",42));
        JSONArray events=new JSONArray().put(new JSONObject().put("id","e").put("car","a")
                .put("type","ТО").put("cost",50).put("km",42).put("time",1));
        JSONArray notes=new JSONArray().put(RepairAttachment.newPdf("a","e","service.pdf",source));
        GarageStore.Snapshot snapshot=new GarageStore.Snapshot(cars,events,0,"dark",notes);
        ByteArrayOutputStream encrypted=new ByteArrayOutputStream();
        BackupArchive.write(encrypted,snapshot,"password-123".toCharArray());
        GarageStore.Snapshot restored=BackupArchive.read(new ByteArrayInputStream(encrypted.toByteArray()),
                "password-123".toCharArray());
        byte[] bytes=RepairAttachment.decode(restored.notebook.getJSONObject(0));
        assertArrayEquals(source,bytes);
        for(int i=0;i<2;i++){
            RepairPdfViewer.Rendered page=RepairPdfViewer.render(context,bytes,i);
            try{
                assertEquals(2,page.count);
                assertTrue(page.image.getWidth()<=1440);
                assertTrue(page.image.getHeight()<=1440);
            }finally{page.image.recycle();}
        }
    }

    @Test public void rejectsBrokenDocumentEvenWithPdfHeader() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        byte[] invalid="%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        try{
            RepairPdfViewer.checkReadable(context,invalid);
            fail("Invalid PDF rendered");
        }catch(IOException|RuntimeException expected){}
    }
}
