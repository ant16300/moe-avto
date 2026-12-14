package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class PdfCompatibilityTest {
    private final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static void write(ByteArrayOutputStream out,String value) throws IOException {
        out.write(value.getBytes(StandardCharsets.US_ASCII));
    }

    // Independent minimal PDF 1.4 fixture: no Android PdfDocument writer,
    // fonts, compression or external resources.
    static byte[] independentPdf(int pages,boolean text) throws IOException {
        if(pages<1||pages>2)throw new IllegalArgumentException("fixture page count");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        write(out,"%PDF-1.4\n");
        java.util.ArrayList<String> objects=new java.util.ArrayList<>();
        objects.add("<< /Type /Catalog /Pages 2 0 R >>");
        String kids=pages==1?"3 0 R":"3 0 R 5 0 R";
        objects.add("<< /Type /Pages /Kids ["+kids+"] /Count "+pages+" >>");
        int fontId=3+pages*2;
        for(int i=0;i<pages;i++){
            int streamId=4+i*2;
            String resources=text?"<< /Font << /F1 "+fontId+" 0 R >> >>":"<< >>";
            String stream=text?"BT /F1 14 Tf 10 40 Td (Service "+(i+1)+") Tj ET\n":"0 0 0 rg\n10 10 50 50 re f\n";
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 100 100] /Resources "
                    +resources+" /Contents "+streamId+" 0 R >>");
            objects.add("<< /Length "+stream.length()+" >>\nstream\n"+stream+"endstream");
        }
        if(text)objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>");
        int[] offsets=new int[objects.size()];
        for(int i=0;i<objects.size();i++){
            offsets[i]=out.size();
            write(out,(i+1)+" 0 obj\n"+objects.get(i)+"\nendobj\n");
        }
        int xref=out.size();
        write(out,"xref\n0 "+(objects.size()+1)+"\n0000000000 65535 f \n");
        for(int offset:offsets)write(out,String.format(Locale.ROOT,"%010d 00000 n \n",offset));
        write(out,"trailer\n<< /Size "+(objects.size()+1)+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
        return out.toByteArray();
    }

    private static byte[] minimalPdf() throws IOException { return independentPdf(1,false); }

    private void openDirect(byte[] bytes,String label) throws IOException {
        File file=File.createTempFile("pdf-compat-",".pdf",context.getCacheDir());
        try {
            try(FileOutputStream output=new FileOutputStream(file)){
                output.write(bytes);
            }
            assertEquals(bytes.length,file.length());
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer;
            try {renderer=new PdfRenderer(fd);}
            catch(IOException|RuntimeException failure){
                fd.close();
                throw new IOException(label+"; SDK="+android.os.Build.VERSION.SDK_INT+"; size="+bytes.length,failure);
            }
            try(PdfRenderer pdf=renderer){assertEquals(1,pdf.getPageCount());}
        } finally {assertTrue(!file.exists()||file.delete());}
    }

    @Test public void independentMinimalPdfOpensDirectly() throws Exception {
        openDirect(minimalPdf(),"Independent PDF 1.4");
    }

    @Test public void independentTextPdfOpensDirectly() throws Exception {
        openDirect(independentPdf(1,true),"Independent text PDF");
    }

    @Test public void androidGeneratedGraphicsPdfOpensDirectly() throws Exception {
        PdfDocument doc=new PdfDocument();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try {
            PdfDocument.Page page=doc.startPage(new PdfDocument.PageInfo.Builder(100,100,1).create());
            Paint paint=new Paint();
            paint.setColor(Color.BLACK);
            page.getCanvas().drawRect(10,10,50,50,paint);
            doc.finishPage(page);
            doc.writeTo(out);
        } finally {doc.close();}
        openDirect(out.toByteArray(),"Android generated graphics PDF");
    }

    @Test public void independentMinimalPdfRendersInAttachmentViewer() throws Exception {
        RepairPdfViewer.Rendered rendered=RepairPdfViewer.render(context,minimalPdf(),0);
        try {
            assertEquals(1,rendered.count);
            assertNotNull(rendered.image);
        }finally{rendered.image.recycle();}
    }
}
