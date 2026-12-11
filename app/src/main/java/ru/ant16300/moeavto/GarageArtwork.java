package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

import java.util.Locale;

/** Original, bundled silhouettes. No pictures, names, or lookups leave the device. */
final class GarageArtwork extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int profile;
    private final boolean dark;
    private float glow;
    private android.animation.ValueAnimator animator;
    boolean hasLamps() { return profile != 8; }
    void flash() {
        if(!hasLamps() || !android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        if(animator != null) animator.cancel();
        animator=android.animation.ValueAnimator.ofFloat(0f,1f);
        animator.setDuration(1100);
        animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(a->{glow=HeadlightPhoto.intensity((Float)a.getAnimatedValue());invalidate();});
        animator.start();
    }
    @Override protected void onDetachedFromWindow(){if(animator!=null){animator.cancel();animator=null;}glow=0;super.onDetachedFromWindow();}

    GarageArtwork(Context context, String name, int year, String type, boolean dark) {
        super(context);
        this.dark = dark;
        this.profile = profile(name, year, type);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    // Profiles preserve existing numbers; new shapes are shared by related model families.
    // 0 sedan, 1 Vesta, 2 Granta, 3 classic off-road, 4 estate, 5 Vesta NG,
    // 6 truck, 7 motorcycle, 8 trailer, 9 hatchback, 10 crossover, 11 box SUV,
    // 12 pickup, 13 minivan, 14 coupe, 15 Kalina, 16 Monjaro, 17 fastback, 18 van.
    private static boolean words(String n,String... names) {
        for(String name:names)if(n.contains(" "+name+" "))return true;
        return false;
    }
    static int profile(String name, int year, String type) {
        if ("Грузовой".equals(type)) return 6;
        if ("Мотоцикл".equals(type)) return 7;
        if ("Прицеп".equals(type)) return 8;
        String n=" "+VehiclePhotos.normalize(name==null?"":name)+" ";
        boolean lada=words(n,"lada");
        if(lada && words(n,"vesta"))
            return words(n,"sw","универсал","wagon")?4:(year>=2023||words(n,"ng","нг")?5:1);
        if(lada && words(n,"granta"))return words(n,"liftback","лифтбек")?17:words(n,"универсал","wagon")?4:2;
        if(lada && words(n,"kalina"))return words(n,"универсал","wagon")?4:15;
        if(lada && words(n,"niva","нива","4x4","2121","2131"))return words(n,"travel","тревел")?10:3;
        if(words(n,"chevrolet niva","chevrolet нива","шевроле нива"))return 3;
        if(words(n,"geely monjaro"))return 16;
        if(words(n,"pickup","пикап","hilux","amarok","navara","l200","ranger","tundra","f 150","ram 1500","d max","poer","tacoma"))return 12;
        if(words(n,"minivan","минивэн","alphard","sienna","odyssey","carnival","sharan","touran","zafira","serena","v class","stepwgn"))return 13;
        if(words(n,"фургон","van","sprinter","transit","ducato","crafter","gazelle","газель","соболь","boxer","jumper","hiace","kangoo"))return 18;
        if(words(n,"land cruiser","landcruiser","prado","patrol","defender","g class","g wagen","wrangler","jimny","patriot","патриот","hunter","хантер","tank 300","tank 500","uaz","уаз"))return 11;
        if(words(n,"универсал","wagon","estate","variant","avant","touring","sw","combi","kombi","outback"))return 4;
        if(words(n,"купе","coupe","cabriolet","кабриолет","911","cayman","mustang","camaro","mx 5","brz","supra","tt","corvette"))return 14;
        if(words(n,"liftback","лифтбек","fastback","octavia","superb","arteon","stinger","model 3","model s","a7"))return 17;
        if(words(n,"кроссовер","suv","внедорожник","tiguan","touareg","duster","jolion","джолион","sportage","спортаж","tucson","tucson","туссан","creta","крета","seltos","sorento","santa fe","rav4","rav 4","cr v","crv","hr v","cx 5","cx 3","cx 30","cx 9","qashqai","x trail","juke","x1","x2","x3","x4","x5","x6","x7","q2","q3","q5","q7","q8","kodiaq","karoq","tiggo","atlas","coolray","tugella","haval f7","haval h6","outlander","asx","forester","crosstrek","vitara","kaptur","captur","arkana","model y","model x","atto 3"))return 10;
        if(words(n,"хэтчбек","hatchback","golf","polo","fabia","ibiza","clio","sandero","yaris","fit","jazz","swift","micra","note","picanto","ceed","i20","i30","a class","mini","208","308","corsa","fiesta","matiz","spark","lada 2108","lada 2109","lada 2114","lada 2113"))return 9;
        // Ambiguous names default to sedan rather than guessing an exact body.
        return 0;
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float scale = Math.min(getWidth() / 284f, getHeight() / 106f);
        c.save();
        c.translate((getWidth() - 284f * scale) / 2f, (getHeight() - 106f * scale) / 2f);
        c.scale(scale, scale);
        paint.setColor(dark ? 0xff172732 : 0xffbfd4d5);
        c.drawOval(9, 87, 275, 101, paint);
        int color = profile == 0 ? 0xff668689 : 0xff8ea9ba;
        Path body = new Path();
        Path glass = new Path();
        if (profile == 7) {
            wheel(c, 79, 76); wheel(c, 205, 76);
            paint.setColor(color);
            paint.setStrokeWidth(5);
            c.drawLine(79, 76, 126, 46, paint); c.drawLine(126, 46, 161, 76, paint);
            c.drawLine(79, 76, 161, 76, paint); c.drawLine(161, 76, 191, 39, paint);
            c.drawLine(190, 39, 205, 76, paint); c.drawLine(181, 35, 202, 35, paint);
            c.drawRoundRect(112, 42, 168, 55, 5, 5, paint);
        } else if (profile == 8) {
            paint.setColor(color);
            c.drawRoundRect(42, 38, 209, 77, 5, 5, paint);
            paint.setStrokeWidth(4); c.drawLine(208, 73, 247, 80, paint);
            wheel(c, 120, 78);
        } else {
            body.moveTo(12, 72);
            if (profile == 6) {
                body.lineTo(13, 46); body.lineTo(34, 20); body.lineTo(93, 20);
                body.lineTo(93, 9); body.lineTo(253, 9); body.lineTo(263, 79);
                glass.moveTo(27, 47); glass.lineTo(45, 25); glass.lineTo(80, 25); glass.lineTo(80, 47);
            } else {
                float roof=profile==14?35:profile==11||profile==18?9:profile==13?13:profile==3?20:profile==10||profile==16?17:profile==12?19:profile==2||profile==15?30:25;
                float back=profile==12?155:profile==11||profile==18?246:profile==13?235:profile==3||profile==4||profile==10||profile==16?210:profile==9||profile==15?202:profile==2?170:181;
                float lip=profile==5?41:profile==11||profile==12?39:profile==16?40:profile==10?43:profile==18||profile==13?45:49;
                float rear=profile==11||profile==18?266:profile==13?258:profile==3||profile==4||profile==10||profile==16?243:profile==9||profile==15?240:222;
                float frontGlass=profile==18||profile==13?60:74;
                body.quadTo(13,56,32,lip);
                body.lineTo(frontGlass-10,46);
                body.quadTo(frontGlass+17,roof,120,roof);
                body.lineTo(back,roof);
                if(profile==12){body.lineTo(169,50);body.lineTo(268,50);body.lineTo(276,74);}
                else if(profile==17||profile==14){body.quadTo(back+15,roof+4,251,54);body.quadTo(274,57,276,74);}
                else{body.quadTo(back+13,roof,rear,47);body.quadTo(274,49,276,74);}
                body.lineTo(268,82);
                glass.moveTo(frontGlass,45);glass.quadTo(frontGlass+25,roof+4,121,roof+4);
                glass.lineTo(back,roof+4);
                if(profile==12)glass.lineTo(162,45);
                else glass.quadTo(back+8,roof+4,rear-8,45);
            }
            body.lineTo(19, 82); body.close(); glass.close();
            paint.setShader(new LinearGradient(0, 20, 0, 85, 0xffbfd0dc, color, Shader.TileMode.CLAMP));
            c.drawPath(body, paint);
            paint.setShader(null);
            paint.setColor(0xff263c49);
            c.drawPath(glass, paint);
            if (profile != 6) {
                paint.setColor(0xffb8ccd4); paint.setStrokeWidth(3);
                c.drawLine(139, profile == 11 || profile == 18 ? 13 : profile == 13 ? 17 : profile == 10 || profile == 16 ? 21 : profile == 3 ? 24 : 34, 136, 45, paint);
                paint.setColor(0xfff0f9fc);
                c.drawRoundRect(18, lampY()-2, 18+lampWidth(), lampY()+2, 2, 2, paint);
                paint.setColor(0xffb33e3d);
                c.drawRoundRect(250, 56, 270, 61, 2, 2, paint);
            }
            wheel(c, 60, 79); wheel(c, 223, 79);
        }
        // Illustrative lights on the drawing, not claimed as the real model geometry.
        if (hasLamps()) {
            float x=profile==7?202:profile==6?23:18+lampWidth()/2;
            float y=profile==7?36:profile==6?56:lampY();
            if(profile==6||profile==7){paint.setColor(0xffdce7e9);c.drawRoundRect(x-5,y-3,x+5,y+3,2,2,paint);}
            if(glow>0){
                float radius=28;
                paint.setColor(0xffffffff);
                paint.setShader(new android.graphics.RadialGradient(x,y,radius,new int[]{0xfffff9e9,0x55e6f4ff,0x00e6f4ff},new float[]{0f,.35f,1f},Shader.TileMode.CLAMP));
                paint.setAlpha(Math.round(glow*220));c.drawCircle(x,y,radius,paint);
                paint.setShader(null);paint.setColor(0xfffff9e9);paint.setAlpha(Math.round(glow*225));
                float half=profile==6||profile==7?5:lampWidth()/2;
                c.drawRoundRect(x-half,y-2,x+half,y+2,2,2,paint);paint.setAlpha(255);
            }
        }
        c.restore();
    }

    private float lampY(){return profile==5||profile==16||profile==11||profile==12?49:profile==10?51:56;}
    private float lampWidth(){return profile==3||profile==11?11:profile==5||profile==16?30:profile==15?18:23;}

    private void wheel(Canvas canvas, float x, float y) {
        paint.setColor(0xff152027);
        canvas.drawCircle(x, y, 17, paint);
        paint.setColor(0xff9eafb9);
        canvas.drawCircle(x, y, 10, paint);
        paint.setColor(0xff405966);
        canvas.drawCircle(x, y, 6, paint);
    }
}
