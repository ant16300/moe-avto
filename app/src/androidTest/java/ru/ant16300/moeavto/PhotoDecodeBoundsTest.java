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
