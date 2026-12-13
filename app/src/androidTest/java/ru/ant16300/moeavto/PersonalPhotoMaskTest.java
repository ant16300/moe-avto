package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Color;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PersonalPhotoMaskTest {
    @Test public void normalizationAndMaskPreserveOriginal(){
        Bitmap image=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);
        image.eraseColor(0xffc0a080);
        Bitmap cut=null;
        try{
            java.nio.FloatBuffer input=PersonalPhotoMask.input(image);
            assertEquals(320*320*3,input.remaining());
            assertEquals((1f-.485f)/.229f,input.get(0),.0001f);
            float[] mask=new float[320*320];
            for(int y=60;y<260;y++)for(int x=60;x<260;x++)mask[y*320+x]=1;
            cut=PersonalPhotoMask.apply(image,mask);
            assertNotSame(image,cut);
            assertEquals(0,Color.alpha(cut.getPixel(0,0)));
            assertEquals(0xffc0a080,cut.getPixel(160,160));
            assertEquals(0xffc0a080,image.getPixel(0,0));
            assertFalse(image.isRecycled());
        }finally{if(cut!=null)cut.recycle();image.recycle();}
    }

    @Test public void rejectsUnreliableMasksWithoutModifyingPhoto(){
        Bitmap image=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.WHITE);
        try{
            for(float[] mask:new float[][]{new float[1],new float[320*320],invalidMask()}){
                try{
                    Bitmap unexpected=PersonalPhotoMask.apply(image,mask);
                    unexpected.recycle();
                    fail("Mask must be rejected");
                }catch(IllegalArgumentException expected){}
            }
            assertEquals(Color.WHITE,image.getPixel(0,0));
        }finally{image.recycle();}
    }
    @Test public void foregroundPlateDetailsSurviveMaskAndStorage() throws Exception {
        Bitmap image=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);
        Bitmap cut=null,stored=null;
        try{
            image.eraseColor(0xff406040);
            android.graphics.Canvas canvas=new android.graphics.Canvas(image);
            android.graphics.Paint paint=new android.graphics.Paint();
            paint.setColor(0xff284050);
            canvas.drawRect(60,90,260,230,paint);
            paint.setColor(Color.WHITE);
            canvas.drawRect(112,164,208,190,paint);
            paint.setColor(Color.BLACK);
            // Synthetic high-contrast plate characters: no real registration data.
            for(int x=120;x<=192;x+=12)canvas.drawRect(x,169,x+5,185,paint);
            float[] mask=new float[320*320];
            for(int y=90;y<230;y++)for(int x=60;x<260;x++)mask[y*320+x]=1;
            cut=PersonalPhotoMask.apply(image,mask);
            for(int y=164;y<190;y++)for(int x=112;x<208;x++)
                assertEquals("Foreground detail changed",image.getPixel(x,y),cut.getPixel(x,y));
            assertEquals(0,Color.alpha(cut.getPixel(0,0)));
            org.json.JSONObject car=new org.json.JSONObject().put(PhotoSupport.KEY,PhotoSupport.encodeArtwork(cut));
            stored=PhotoSupport.bitmap(car);
            assertNotNull(stored);
            assertEquals(0,Color.alpha(stored.getPixel(0,0)));
            // Lossy storage can change RGB slightly, but must preserve legible contrast.
            for(int x=120;x<=192;x+=12){
                int ink=stored.getPixel(x+2,177),paper=stored.getPixel(x+8,177);
                assertEquals(255,Color.alpha(ink));
                assertEquals(255,Color.alpha(paper));
                assertTrue(Color.red(paper)-Color.red(ink)>140);
                assertTrue(Color.green(paper)-Color.green(ink)>140);
                assertTrue(Color.blue(paper)-Color.blue(ink)>140);
            }
        }finally{
            if(stored!=null)stored.recycle();
            if(cut!=null)cut.recycle();
            image.recycle();
        }
    }

    @Test public void refinementRemovesFaintSpeckButPreservesVehicleDetails(){
        int[] mask=new int[320*320];
        for(int y=100;y<220;y++)for(int x=100;x<220;x++)mask[y*320+x]=Color.WHITE;
        // Detached faint debris, far from the car.
        mask[20*320+20]=Color.argb(80,255,255,255);
        mask[20*320+21]=Color.argb(80,255,255,255);
        // Faint detail close to the car and a confident thin antenna.
        mask[97*320+150]=Color.argb(80,255,255,255);
        mask[40*320+160]=Color.argb(200,255,255,255);
        // Larger uncertain object is not automatically removed.
        for(int x=20;x<34;x++)mask[40*320+x]=Color.argb(80,255,255,255);
        PersonalPhotoMask.refineFaintIslands(mask);
        assertEquals(0,Color.alpha(mask[20*320+20]));
        assertEquals(0,Color.alpha(mask[20*320+21]));
        assertEquals(80,Color.alpha(mask[97*320+150]));
        assertEquals(200,Color.alpha(mask[40*320+160]));
        assertEquals(80,Color.alpha(mask[40*320+20]));
        assertEquals(255,Color.alpha(mask[100*320+100]));
    }
    private static float[] invalidMask(){
        float[] mask=new float[320*320];
        mask[0]=Float.NaN;
        return mask;
    }
}
