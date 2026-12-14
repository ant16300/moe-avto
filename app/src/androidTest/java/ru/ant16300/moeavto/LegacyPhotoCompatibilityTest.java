package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Color;
import org.junit.Test;
import static org.junit.Assert.*;

/** Old transparent images remain readable after retiring generated car artwork. */
public final class LegacyPhotoCompatibilityTest {
    @Test public void transparentArtworkSurvivesEncoding() throws Exception {
        Bitmap image=Bitmap.createBitmap(20,20,Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.TRANSPARENT);
        image.setPixel(8,8,0x8099bbdd);
        image.setPixel(9,8,Color.RED);
        try{
            String encoded=PhotoSupport.encodeArtwork(image);
            Bitmap decoded=PhotoSupport.bitmap(new org.json.JSONObject().put(PhotoSupport.KEY,encoded));
            assertNotNull(decoded);
            try{
                assertEquals(0,Color.alpha(decoded.getPixel(0,0)));
                assertEquals(128,Color.alpha(decoded.getPixel(8,8)));
                assertEquals(255,Color.alpha(decoded.getPixel(9,8)));
            }finally{decoded.recycle();}
        }finally{image.recycle();}
    }
}
