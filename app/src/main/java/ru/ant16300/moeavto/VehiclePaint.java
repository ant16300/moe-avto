package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.content.Context;
import org.json.JSONObject;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Locale;

/** Recolors only reviewed paint-mask pixels; source artwork is immutable. */
final class VehiclePaint {
    static final String[] NAMES={"Белый","Чёрный","Серый","Серебристый","Красный","Синий","Зелёный"};
    static final String[] IDS={"white","black","gray","silver","red","blue","green"};
    private static final int[] COLORS={0xffeeeeee,0xff292b2e,0xff787d83,0xffbec4ca,0xffb82232,0xff2356a2,0xff38674b};
    private VehiclePaint(){}

    static byte[] loadMask(Context context,JSONObject entry){
        JSONObject mask=entry.optJSONObject("paintMask");
        if(mask==null||!mask.optBoolean("reviewed")||
            !mask.optString("file").matches("[A-Za-z0-9_-]+\\.png")||
            !mask.optString("sha256").matches("[a-f0-9]{64}"))return null;
        try{
            byte[] data=VehiclePhotos.read(context,entry.optString("root")+"/"+mask.optString("file"),192*1024);
            StringBuilder hash=new StringBuilder();
            for(byte b:MessageDigest.getInstance("SHA-256").digest(data))
                hash.append(String.format(Locale.ROOT,"%02x",b&255));
            return hash.toString().equals(mask.optString("sha256"))?data:null;
        }catch(Exception error){return null;}
    }

    private static Bitmap decode(byte[] bytes) throws IOException {
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>1440||opts.outHeight>1440)
            throw new IOException("Invalid artwork dimensions");
        opts.inJustDecodeBounds=false;
        opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if(bitmap==null)throw new IOException("Could not decode artwork");
        return bitmap;
    }

    static Bitmap render(byte[] original,byte[] maskBytes,int color) throws IOException {
        if(color<=0||color>=COLORS.length)throw new IllegalArgumentException("Invalid body color");
        Bitmap base=decode(original);
        Bitmap mask=null;
        try{
            mask=decode(maskBytes);
            if(base.getWidth()!=mask.getWidth()||base.getHeight()!=mask.getHeight())
                throw new IOException("Mask size differs from artwork");
            return recolor(base,mask,COLORS[color]);
        }finally{
            base.recycle();
            if(mask!=null)mask.recycle();
        }
    }

    static Bitmap recolor(Bitmap source,Bitmap mask,int rgb) throws IOException {
        if(source.getWidth()!=mask.getWidth()||source.getHeight()!=mask.getHeight())
            throw new IOException("Mask size differs from artwork");
        Bitmap result=source.copy(Bitmap.Config.ARGB_8888,true);
        if(result==null)throw new IOException("Cannot copy artwork");
        int width=source.getWidth();
        int[] row=new int[width],weights=new int[width];
        boolean any=false,untouched=false;
        try{
            for(int y=0;y<source.getHeight();y++){
                source.getPixels(row,0,width,0,y,width,1);
                mask.getPixels(weights,0,width,0,y,width,1);
                for(int x=0;x<width;x++){
                    int m=weights[x];
                    int weight=Color.red(m);
                    if(Color.alpha(m)!=255||weight!=Color.green(m)||weight!=Color.blue(m))
                        throw new IOException("Paint mask must be opaque grayscale");
                    if(weight==0){untouched=true;continue;}
                    any=true;
                    row[x]=paintPixel(row[x],rgb,weight);
                }
                result.setPixels(row,0,width,0,y,width,1);
            }
            if(!any||!untouched)throw new IOException("Mask is empty or covers entire image");
            return result;
        }catch(IOException|RuntimeException error){result.recycle();throw error;}
    }

    private static int mix(int a,int b,float amount){return Math.max(0,Math.min(255,Math.round(a+(b-a)*amount)));}
    static int paintPixel(int original,int target,int weight){
        if(weight<=0)return original;
        float coverage=Math.min(255,weight)/255f;
        float light=(.2126f*Color.red(original)+.7152f*Color.green(original)+.0722f*Color.blue(original))/255f;
        // White base provides luminance; retain dark contours and bright specular reflections.
        float shading=Math.min(1f,light/.90f);
        // Limit neutral mixing so bright paint remains the selected body color.
        float highlight=Math.max(0f,(light-.90f)/.10f)*.28f;
        int r=mix(Math.round(Color.red(target)*shading),255,highlight);
        int g=mix(Math.round(Color.green(target)*shading),255,highlight);
        int b=mix(Math.round(Color.blue(target)*shading),255,highlight);
        return Color.argb(Color.alpha(original),mix(Color.red(original),r,coverage),
            mix(Color.green(original),g,coverage),mix(Color.blue(original),b,coverage));
    }
}
