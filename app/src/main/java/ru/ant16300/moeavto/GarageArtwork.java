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

    static int profile(String name, int year, String type) {
        String n = " " + name.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim() + " ";
        boolean lada = n.contains(" lada ") || n.contains(" лада ") || n.contains(" ваз ");
        if (lada && (n.contains(" vesta ") || n.contains(" веста ")) && (year == 0 || year >= 2015))
            return n.contains(" sw ") || n.contains(" универсал ") ? 4 : (year >= 2023 ? 5 : 1);
        if (lada && (n.contains(" granta ") || n.contains(" гранта ")) && (year == 0 || year >= 2011))
            return 2;
        if ((lada && (n.contains(" niva ") || n.contains(" нива "))) || n.contains(" chevrolet niva ")
                || n.contains(" шевроле нива ")) return 3;
        if ("Грузовой".equals(type)) return 6;
        if ("Мотоцикл".equals(type)) return 7;
        if ("Прицеп".equals(type)) return 8;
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
                float roof = profile == 3 ? 20 : profile == 2 ? 30 : 25;
                float back = profile == 3 || profile == 4 ? 205 : profile == 2 ? 170 : 181;
                float lip = profile == 5 ? 41 : 49;
                body.quadTo(13, 56, 32, lip);
                body.lineTo(64, 46);
                body.quadTo(91, roof, 120, roof);
                body.lineTo(back, roof);
                body.quadTo(back + 13, roof, profile == 3 || profile == 4 ? 235 : 222, 47);
                body.quadTo(274, 49, 276, 74);
                body.lineTo(268, 82);
                glass.moveTo(74, 45); glass.quadTo(99, roof + 4, 121, roof + 4);
                glass.lineTo(back, roof + 4);
                glass.quadTo(back + 8, roof + 4, profile == 3 || profile == 4 ? 227 : 215, 45);
            }
            body.lineTo(19, 82); body.close(); glass.close();
            paint.setShader(new LinearGradient(0, 20, 0, 85, 0xffbfd0dc, color, Shader.TileMode.CLAMP));
            c.drawPath(body, paint);
            paint.setShader(null);
            paint.setColor(0xff263c49);
            c.drawPath(glass, paint);
            if (profile != 6) {
                paint.setColor(0xffb8ccd4); paint.setStrokeWidth(3);
                c.drawLine(139, profile == 3 ? 24 : 30, 136, 45, paint);
                paint.setColor(0xfff0f9fc);
                c.drawRoundRect(18, 54, 41, 58, 2, 2, paint);
                paint.setColor(0xffb33e3d);
                c.drawRoundRect(250, 56, 270, 61, 2, 2, paint);
            }
            wheel(c, 60, 79); wheel(c, 223, 79);
        }
        // Illustrative lights on the drawing, not claimed as the real model geometry.
        if (hasLamps()) {
            float x=profile==7?202:profile==6?23:29;
            float y=profile==7?36:profile==6?56:56;
            if(profile==6||profile==7){paint.setColor(0xffdce7e9);c.drawRoundRect(x-5,y-3,x+5,y+3,2,2,paint);}
            if(glow>0){
                float radius=28;
                paint.setColor(0xffffffff);
                paint.setShader(new android.graphics.RadialGradient(x,y,radius,new int[]{0xfffff9e9,0x55e6f4ff,0x00e6f4ff},new float[]{0f,.35f,1f},Shader.TileMode.CLAMP));
                paint.setAlpha(Math.round(glow*220));c.drawCircle(x,y,radius,paint);
                paint.setShader(null);paint.setColor(0xfffff9e9);paint.setAlpha(Math.round(glow*225));
                c.drawRoundRect(x-8,y-3,x+8,y+3,2,2,paint);paint.setAlpha(255);
            }
        }
        c.restore();
    }

    private void wheel(Canvas canvas, float x, float y) {
        paint.setColor(0xff152027);
        canvas.drawCircle(x, y, 17, paint);
        paint.setColor(0xff9eafb9);
        canvas.drawCircle(x, y, 10, paint);
        paint.setColor(0xff405966);
        canvas.drawCircle(x, y, 6, paint);
    }
}
