package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.RectF;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PhotoCropTest {
    @Test public void fullImageAndSelectedAreaHaveCorrectPixelBounds(){
        assertEquals(new Rect(0,0,1000,800),PhotoCropView.boundedPixels(new RectF(0,0,1,1),1000,800));
        assertEquals(new Rect(250,200,750,600),PhotoCropView.boundedPixels(new RectF(.25f,.25f,.75f,.75f),1000,800));
        assertEquals(new Rect(0,0,1000,800),PhotoCropView.boundedPixels(new RectF(-1,-1,2,2),1000,800));
        assertEquals(new Rect(999,799,1000,800),PhotoCropView.boundedPixels(new RectF(1,1,1,1),1000,800));
    }
    @Test public void croppedImageRoundTripsThroughExistingStorageFormat() throws Exception {
        Bitmap source=Bitmap.createBitmap(400,200,Bitmap.Config.ARGB_8888);
        Bitmap cropped=Bitmap.createBitmap(source,100,50,200,100);
        try{
            String encoded=PhotoSupport.encode(cropped);
            Bitmap restored=PhotoSupport.bitmap(new JSONObject().put(PhotoSupport.KEY,encoded));
            assertNotNull(restored);
            try{assertEquals(200,restored.getWidth());assertEquals(100,restored.getHeight());}
            finally{restored.recycle();}
            assertFalse(source.isRecycled());
        }finally{cropped.recycle();source.recycle();}
    }
}
