package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ImageOrientationTest {
    @Test public void allExifOrientationsPreserveCorrectCornerOrder() {
        Bitmap source=Bitmap.createBitmap(6,4,Bitmap.Config.ARGB_8888);
        int[] colors={Color.RED,Color.GREEN,Color.BLUE,Color.YELLOW};
        for(int y=0;y<4;y++)for(int x=0;x<6;x++)
            source.setPixel(x,y,colors[(y>=2?2:0)+(x>=3?1:0)]);
        int[][] expected={{0,1,2,3},{1,0,3,2},{3,2,1,0},{2,3,0,1},
                          {0,2,1,3},{2,0,3,1},{3,1,2,0},{1,3,0,2}};
        try{
            for(int i=1;i<=8;i++){
                Matrix matrix=ImageOrientation.transform(i);
                Bitmap result=Bitmap.createBitmap(source,0,0,6,4,matrix,false);
                try{
                    int w=result.getWidth(),h=result.getHeight();
                    assertEquals(i>=5?4:6,w);
                    assertEquals(i>=5?6:4,h);
                    int[] actual={result.getPixel(0,0),result.getPixel(w-1,0),
                                  result.getPixel(0,h-1),result.getPixel(w-1,h-1)};
                    for(int k=0;k<4;k++)assertEquals("Orientation "+i+" corner "+k,colors[expected[i-1][k]],actual[k]);
                }finally{if(result!=source)result.recycle();}
            }
            assertTrue(ImageOrientation.transform(0).isIdentity());
            assertTrue(ImageOrientation.transform(99).isIdentity());
        }finally{source.recycle();}
    }
}
