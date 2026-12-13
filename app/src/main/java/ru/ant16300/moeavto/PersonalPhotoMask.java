package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Color;
import java.nio.FloatBuffer;

/** Pure image preparation and conservative mask application; no network or persistence. */
final class PersonalPhotoMask {
    static final int SIDE=320;
    private static final int N=SIDE*SIDE;
    private PersonalPhotoMask(){}

    static FloatBuffer input(Bitmap source){
        Bitmap scaled=Bitmap.createScaledBitmap(source,SIDE,SIDE,true);
        try{
            int[] pixels=new int[N];
            scaled.getPixels(pixels,0,SIDE,0,0,SIDE,SIDE);
            int max=0;
            for(int p:pixels)max=Math.max(max,Math.max(Color.red(p),Math.max(Color.green(p),Color.blue(p))));
            if(max==0)throw new IllegalArgumentException("Blank image");
            FloatBuffer tensor=FloatBuffer.allocate(N*3);
            for(int channel=0;channel<3;channel++){
                float mean=new float[]{.485f,.456f,.406f}[channel];
                float std=new float[]{.229f,.224f,.225f}[channel];
                int shift=16-channel*8;
                for(int p:pixels)tensor.put((((p>>shift)&255)/(float)max-mean)/std);
            }
            tensor.flip();
            return tensor;
        }finally{if(scaled!=source)scaled.recycle();}
    }

    /** Returns a separate bitmap or rejects a degenerate/implausible mask. */
    static Bitmap apply(Bitmap original,float[] prediction){
        if(prediction.length!=N)throw new IllegalArgumentException("Invalid mask dimensions");
        float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
        for(float v:prediction){
            if(!Float.isFinite(v))throw new IllegalArgumentException("Invalid mask");
            min=Math.min(min,v);max=Math.max(max,v);
        }
        if(max-min<1e-6f)throw new IllegalArgumentException("Empty mask");
        int[] mask=new int[N];int foreground=0;
        for(int i=0;i<N;i++){
            int a=Math.max(0,Math.min(255,Math.round(255*(prediction[i]-min)/(max-min))));
            if(a>=128)foreground++;
            mask[i]=Color.argb(a,255,255,255);
        }
        if(foreground<N*.05||foreground>N*.97)throw new IllegalArgumentException("Uncertain mask");
        refineFaintIslands(mask);
        Bitmap small=Bitmap.createBitmap(mask,SIDE,SIDE,Bitmap.Config.ARGB_8888);
        Bitmap resized=null;
        try{
            int w=original.getWidth(),h=original.getHeight();
            if(w<1||h<1||w>1440||h>1440)throw new IllegalArgumentException("Unsupported image size");
            resized=Bitmap.createScaledBitmap(small,w,h,true);
            int[] pixels=new int[w*h],alpha=new int[w*h];
            original.getPixels(pixels,0,w,0,0,w,h);
            resized.getPixels(alpha,0,w,0,0,w,h);
            for(int i=0;i<pixels.length;i++){
                int a=(Color.alpha(pixels[i])*Color.alpha(alpha[i])+127)/255;
                pixels[i]=(pixels[i]&0x00ffffff)|(a<<24);
            }
            return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        }finally{
            if(resized!=null&&resized!=small)resized.recycle();
            small.recycle();
        }
    }

    /**
     * Remove only tiny, faint islands separated from reliable foreground.
     * Do not erode the main contour, opaque islands or nearby thin details.
     */
    static void refineFaintIslands(int[] mask){
        if(mask.length!=N)throw new IllegalArgumentException("Invalid mask dimensions");
        boolean[] seen=new boolean[N];
        int[] queue=new int[N];
        for(int start=0;start<N;start++){
            if(seen[start]||Color.alpha(mask[start])<8)continue;
            int head=0,tail=1,peak=0;
            queue[0]=start;seen[start]=true;
            while(head<tail){
                int p=queue[head++],x=p%SIDE,y=p/SIDE;
                peak=Math.max(peak,Color.alpha(mask[p]));
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                    if(dx==0&&dy==0)continue;
                    int nx=x+dx,ny=y+dy;
                    if(nx<0||nx>=SIDE||ny<0||ny>=SIDE)continue;
                    int next=ny*SIDE+nx;
                    if(!seen[next]&&Color.alpha(mask[next])>=8){
                        seen[next]=true;queue[tail++]=next;
                    }
                }
            }
            if(tail>12||peak>=128)continue;
            boolean nearby=false;
            for(int i=0;i<tail&&!nearby;i++){
                int x=queue[i]%SIDE,y=queue[i]/SIDE;
                for(int dy=-4;dy<=4&&!nearby;dy++)for(int dx=-4;dx<=4;dx++){
                    int nx=x+dx,ny=y+dy;
                    if(nx>=0&&nx<SIDE&&ny>=0&&ny<SIDE&&Color.alpha(mask[ny*SIDE+nx])>=128){
                        nearby=true;break;
                    }
                }
            }
            if(!nearby)for(int i=0;i<tail;i++)mask[queue[i]]=0x00ffffff;
        }
    }
}
