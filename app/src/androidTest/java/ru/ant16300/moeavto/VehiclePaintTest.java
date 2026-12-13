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

    @Test public void brightBodyPaintRetainsSelectedHue(){
        int red=0xffb82232;
        int bright=VehiclePaint.paintPixel(Color.WHITE,red,255);
        int mid=VehiclePaint.paintPixel(0xffe6e6e6,red,255);
        int dark=VehiclePaint.paintPixel(0xff808080,red,255);
        assertTrue(Color.red(bright)>Color.red(mid));
        assertTrue(Color.red(mid)>Color.red(dark));
        assertTrue(Color.red(bright)-Color.green(bright)>=100);
        assertTrue(Color.green(bright)<110);
        assertEquals(Color.WHITE,VehiclePaint.paintPixel(Color.WHITE,red,0));
        assertEquals(128,Color.alpha(VehiclePaint.paintPixel(0x80ffffff,red,255)));
    }

    @Test public void actualArtworkRendersAllColorsAndProtectsUnpaintedPixels() throws Exception {
        android.content.Context context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
        java.util.List<org.json.JSONObject> entries=VehiclePhotos.load(context);
        boolean require="true".equals(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("requireArtworkFixture"));
        int tested=0;
        for(org.json.JSONObject entry:entries){
            byte[] maskBytes=VehiclePaint.loadMask(context,entry);
            if(maskBytes==null)continue;
            byte[] original=VehiclePhotos.read(context,entry.getString("root")+"/"+entry.getString("file"),360*1024);
            Bitmap base=android.graphics.BitmapFactory.decodeByteArray(original,0,original.length);
            Bitmap mask=android.graphics.BitmapFactory.decodeByteArray(maskBytes,0,maskBytes.length);
            assertNotNull(base);assertNotNull(mask);
            if(require)assertEquals("Fixture must have transparent background",0,Color.alpha(base.getPixel(0,0)));
            try{
                for(int color=1;color<VehiclePaint.IDS.length;color++){
                    Bitmap painted=VehiclePaint.render(original,maskBytes,color);
                    try{
                        int changed=0, protectedCount=0;
                        int width=base.getWidth(),height=base.getHeight();
                        int[] sourceRow=new int[width],paintedRow=new int[width],maskRow=new int[width];
                        for(int y=0;y<height;y++){
                            base.getPixels(sourceRow,0,width,0,y,width,1);
                            painted.getPixels(paintedRow,0,width,0,y,width,1);
                            mask.getPixels(maskRow,0,width,0,y,width,1);
                            for(int x=0;x<width;x++){
                                assertEquals(Color.alpha(sourceRow[x]),Color.alpha(paintedRow[x]));
                                if(Color.red(maskRow[x])==0){
                                    if(sourceRow[x]!=paintedRow[x])fail("Protected pixel changed");
                                    protectedCount++;
                                }else if(sourceRow[x]!=paintedRow[x])changed++;
                            }
                        }
                        assertTrue(changed>0);assertTrue(protectedCount>0);
                        String encoded=PhotoSupport.encodeArtwork(painted);
                        Bitmap stored=PhotoSupport.bitmap(new org.json.JSONObject().put(PhotoSupport.KEY,encoded));
                        assertNotNull(stored);
                        try{
                            assertEquals(width,stored.getWidth());assertEquals(height,stored.getHeight());
                            for(int y=0;y<height;y++){
                                base.getPixels(sourceRow,0,width,0,y,width,1);
                                stored.getPixels(paintedRow,0,width,0,y,width,1);
                                for(int x=0;x<width;x++)
                                    if(Color.alpha(sourceRow[x])!=Color.alpha(paintedRow[x]))
                                        fail("Saved artwork transparency changed");
                            }
                        }finally{stored.recycle();}
                    }finally{painted.recycle();}
                }
                tested++;
            }finally{base.recycle();mask.recycle();}
            // Dedicated CI verifies every fixture. General smoke tests remain bounded.
            if(!require)break;
        }
        if(require){
            int expected=Integer.parseInt(androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("expectedArtworkFixtures","1"));
            assertEquals("All debug artwork fixtures must exercise paint masks",expected,tested);
            assertEquals("Unexpected catalog entries",expected,entries.size());
        }
    }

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
