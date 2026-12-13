package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Color;
import org.junit.Test;
import static org.junit.Assert.*;

public final class VehiclePaintTest {
    @Test public void onlyPaintedPixelsChangeAndSourceIsPreserved() throws Exception {
        Bitmap base=Bitmap.createBitmap(3,1,Bitmap.Config.ARGB_8888);
        Bitmap mask=Bitmap.createBitmap(3,1,Bitmap.Config.ARGB_8888);
        base.setPixels(new int[]{0xffaabbcc,0xffdddddd,0xff666666},0,3,0,0,3,1);
        mask.setPixels(new int[]{Color.BLACK,Color.WHITE,0xff808080},0,3,0,0,3,1);
        Bitmap painted=VehiclePaint.recolor(base,mask,0xffb82232);
        try{
            assertEquals(0xffaabbcc,painted.getPixel(0,0));
            assertEquals(0xffdddddd,base.getPixel(1,0));
            assertNotEquals(base.getPixel(1,0),painted.getPixel(1,0));
            assertTrue(Color.red(painted.getPixel(1,0))>Color.green(painted.getPixel(1,0)));
            assertNotEquals(base.getPixel(2,0),painted.getPixel(2,0));
        }finally{painted.recycle();mask.recycle();base.recycle();}
    }

    @Test public void maskDimensionsAndCoverageAreRequired() throws Exception {
        Bitmap base=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888);
        Bitmap wrong=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        Bitmap empty=Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888);
        empty.eraseColor(Color.BLACK);
        try{
            try{VehiclePaint.recolor(base,wrong,Color.RED);fail("size mismatch");}
            catch(java.io.IOException expected){}
            try{VehiclePaint.recolor(base,empty,Color.RED);fail("empty mask");}
            catch(java.io.IOException expected){}
        }finally{base.recycle();wrong.recycle();empty.recycle();}
    }
}
