package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.Base64;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PhotoDecodeBoundsTest {
    @Test public void sampleSizeBoundsIntermediateAllocation() {
        assertEquals(1,PhotoSupport.importSampleSize(1440,1080));
        assertEquals(2,PhotoSupport.importSampleSize(2880,2880));
        assertEquals(2,PhotoSupport.importSampleSize(4000,3000));
        assertEquals(4,PhotoSupport.importSampleSize(8000,6000));
        int sample=PhotoSupport.importSampleSize(32000,32000);
        assertTrue((long)(32000/sample)*(32000/sample)<=4194304L);
        try{
            PhotoSupport.importSampleSize(32001,1);
            fail("unsupported image accepted");
        }catch(IllegalArgumentException expected){}
    }

    @Test public void importFallbackPreservesNormalPhotosAndAcceptsDenseImages() throws Exception {
        Bitmap normal=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        try {
            normal.eraseColor(Color.WHITE);
            assertEquals(PhotoSupport.encodeArtwork(normal),PhotoSupport.encodeImportedPhoto(normal));
            assertFalse(normal.isRecycled());
        } finally { normal.recycle(); }

        Bitmap dense=Bitmap.createBitmap(1440,1440,Bitmap.Config.ARGB_8888);
        dense.setHasAlpha(false);
        Bitmap decoded=null;
        try {
            java.util.Random random=new java.util.Random(831L);
            int[] row=new int[1440];
            for(int y=0;y<1440;y++){
                for(int x=0;x<row.length;x++)row[x]=0xff000000|random.nextInt(0x1000000);
                dense.setPixels(row,0,row.length,0,y,row.length,1);
            }
            int sample=dense.getPixel(800,800);
            String encoded=PhotoSupport.encodeImportedPhoto(dense);
            assertTrue(Base64.decode(encoded,Base64.NO_WRAP).length<=360*1024);
            decoded=PhotoSupport.bitmap(new JSONObject().put(PhotoSupport.KEY,encoded));
            assertNotNull(decoded);
            assertEquals(decoded.getWidth(),decoded.getHeight());
            assertTrue(decoded.getWidth()>=720&&decoded.getWidth()<=1440);
            assertFalse(dense.isRecycled());
            assertEquals(sample,dense.getPixel(800,800));
        } finally {
            if(decoded!=null)decoded.recycle();
            dense.recycle();
        }
    }

    @Test public void storedDecoderRejectsMalformedAndOversizedImages() throws Exception {
        assertNull(PhotoSupport.bitmap(new JSONObject().put(PhotoSupport.KEY,"not an image")));
        assertNull(PhotoSupport.bitmap(new JSONObject().put(PhotoSupport.KEY,
                Base64.encodeToString(new byte[360*1024+1],Base64.NO_WRAP))));
        Bitmap oversized=Bitmap.createBitmap(1500,10,Bitmap.Config.ARGB_8888);
        try {
            oversized.eraseColor(Color.WHITE);
            String encoded=PhotoSupport.encodeArtwork(oversized);
            assertNull(PhotoSupport.bitmap(new JSONObject().put(PhotoSupport.KEY,encoded)));
        }finally{oversized.recycle();}
        Bitmap original=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        try {
            original.eraseColor(Color.TRANSPARENT);
            Bitmap decoded=PhotoSupport.bitmap(new JSONObject().put(PhotoSupport.KEY,PhotoSupport.encodeArtwork(original)));
            assertNotNull(decoded);
            try{
                assertEquals(120,decoded.getWidth());
                assertEquals(80,decoded.getHeight());
                assertEquals(0,Color.alpha(decoded.getPixel(0,0)));
            }finally{decoded.recycle();}
        }finally{original.recycle();}
    }
}
