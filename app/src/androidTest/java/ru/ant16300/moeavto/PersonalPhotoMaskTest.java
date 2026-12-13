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
    private static float[] invalidMask(){
        float[] mask=new float[320*320];
        mask[0]=Float.NaN;
        return mask;
    }
}
