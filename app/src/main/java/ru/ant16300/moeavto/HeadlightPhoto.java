package ru.ant16300.moeavto;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Photo-backed greeting; light locations are calibrated independently for each vehicle. */
final class HeadlightPhoto extends View {
    static final String KEY = "headlightRegions";
    static final int MAX = 6;
    private Bitmap bitmap;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final List<RectF> regions;
    private final boolean editing;
    private final RectF image = new RectF();
    private RectF pending;
    private float startX, startY, glow;
    private ValueAnimator animator;
    private RectF cutoutBounds;
    private boolean presentationEnabled;
    private final Paint shadowPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Shader floorShadow=new RadialGradient(0,0,1,
        new int[]{0x66000000,0x22000000,0x00000000},
        new float[]{0f,.55f,1f},Shader.TileMode.CLAMP);

    HeadlightPhoto(Context context, Bitmap bitmap, List<RectF> regions, boolean editing) {
        super(context);
        this.bitmap = bitmap;
        this.regions = new ArrayList<>(regions);
        this.editing = editing;
        if (editing) setClickable(true);
    }

    void replaceBitmap(Bitmap replacement){
        if(replacement==null||replacement.isRecycled())return;
        if(animator!=null)animator.cancel();
        glow=0;bitmap=replacement;
        cutoutBounds=presentationEnabled?transparentBounds(bitmap):null;
        image.set(fit(getWidth(),getHeight(),bitmap.getWidth(),bitmap.getHeight()));
        invalidate();
    }

    static boolean valid(RectF r) {
        return r.left >= 0 && r.top >= 0 && r.right <= 1 && r.bottom <= 1
            && r.width() >= .008f && r.height() >= .008f;
    }

    static List<RectF> read(JSONObject record) {
        List<RectF> result = new ArrayList<>();
        JSONArray data = record.optJSONArray(KEY);
        if (data == null) return result;
        for (int i=0;i<Math.min(MAX,data.length());i++) {
            JSONArray a=data.optJSONArray(i);
            if(a==null || a.length()!=4) continue;
            RectF r=new RectF((float)a.optDouble(0),(float)a.optDouble(1),(float)a.optDouble(2),(float)a.optDouble(3));
            if(valid(r)) result.add(r);
        }
        return result;
    }

    static JSONArray encode(List<RectF> list) {
        JSONArray result=new JSONArray();
        for(RectF r:list) {
            if(result.length()>=MAX) break;
            if(!valid(r)) continue;
            try { result.put(new JSONArray().put((double)r.left).put((double)r.top)
                .put((double)r.right).put((double)r.bottom)); }
            catch(org.json.JSONException ignored) { }
        }
        return result;
    }
    JSONArray encode() { return encode(regions); }

    static RectF fit(int w,int h,int iw,int ih) {
        float s=Math.min(w/(float)iw,h/(float)ih);
        return new RectF((w-iw*s)/2,(h-ih*s)/2,(w+iw*s)/2,(h+ih*s)/2);
    }
    static RectF map(RectF r,RectF image) {
        return new RectF(image.left+r.left*image.width(),image.top+r.top*image.height(),
            image.left+r.right*image.width(),image.top+r.bottom*image.height());
    }
    static float intensity(float p) {
        if(p<0 || p>=1) return 0;
        if(p<.12f) return p/.12f;
        if(p<.22f) return 1;
        if(p<.36f) return (.36f-p)/.14f;
        if(p<.50f) return 0;
        if(p<.62f) return (p-.50f)/.12f;
        if(p<.72f) return 1;
        if(p<.86f) return (.86f-p)/.14f;
        return 0;
    }
    static void greet(View v) {
        if(!ValueAnimator.areAnimatorsEnabled()) return;
        if(v instanceof GarageArtwork && ((GarageArtwork)v).hasLamps()) {
            ((GarageArtwork)v).flash();
        } else if(v instanceof HeadlightPhoto && !((HeadlightPhoto)v).regions.isEmpty()) {
            ((HeadlightPhoto)v).flash();
        }
        // No calibrated optics: leave the picture still.
    }
    void enablePresentation(){
        presentationEnabled=true;
        cutoutBounds=transparentBounds(bitmap);
        invalidate();
    }

    // Only a genuinely transparent cutout gets a floor shadow. Original
    // photographs retain their rectangle and are never artificially masked.
    static RectF transparentBounds(Bitmap source){
        if(!source.hasAlpha())return null;
        int w=source.getWidth(),h=source.getHeight(),step=Math.max(1,Math.max(w,h)/160);
        int left=w,top=h,right=-1,bottom=-1,clear=0,total=0;
        // Read a sampled row at once rather than crossing JNI for every pixel.
        int[] row=new int[w];
        for(int y=0;y<h;y+=step){
            source.getPixels(row,0,w,0,y,w,1);
            for(int x=0;x<w;x+=step){
                int a=Color.alpha(row[x]);total++;
                if(a<=8)clear++;
                if(a>=128){left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x);bottom=Math.max(bottom,y);}
            }
        }
        if(clear<total*.05f||right<=left||bottom<=top)return null;
        return new RectF(left/(float)w,top/(float)h,
            Math.min(w,right+step)/(float)w,Math.min(h,bottom+step)/(float)h);
    }

    /** Short arrival movement, independent of the two calibrated lamp pulses. */
    void present(){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        animate().cancel();
        setTranslationY(6*getResources().getDisplayMetrics().density);
        setScaleX(.97f);setScaleY(.97f);setAlpha(.82f);
        animate().translationY(0).scaleX(1).scaleY(1).alpha(1)
            .setDuration(320).setInterpolator(new android.view.animation.DecelerateInterpolator())
            .withEndAction(()->{if(isAttachedToWindow()&&!regions.isEmpty()&&ValueAnimator.areAnimatorsEnabled())flash();}).start();
    }

    private void flash() {
        if(animator!=null) animator.cancel();
        animator=ValueAnimator.ofFloat(0f,1f);
        animator.setDuration(1100);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a->{glow=intensity((Float)a.getAnimatedValue());invalidate();});
        animator.start();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        image.set(fit(w,h,bitmap.getWidth(),bitmap.getHeight()));
    }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if(bitmap.isRecycled()) return;
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
        if(cutoutBounds!=null){
            RectF car=map(cutoutBounds,image);
            float rx=car.width()*.48f,ry=Math.min(image.height()*.055f,car.height()*.10f);
            if(rx>0&&ry>0){
                c.save();c.clipRect(image);c.translate(car.centerX(),car.bottom-ry*.25f);c.scale(rx,ry);
                shadowPaint.setShader(floorShadow);
                c.drawCircle(0,0,1,shadowPaint);shadowPaint.setShader(null);c.restore();
            }
        }
        c.drawBitmap(bitmap,null,image,paint);
        c.save();c.clipRect(image);
        if(editing && glow<=0) {
            for(RectF r:regions) outline(c,r);
            if(pending!=null) outline(c,pending);
        } else if(glow>0) {
            for(RectF r:regions) illuminate(c,map(r,image),paint,glow);
        }
        c.restore();
    }
    private void outline(Canvas c,RectF r) {
        RectF target=map(r,image);
        paint.setColor(0x4478ffbc);paint.setStyle(Paint.Style.FILL);c.drawRect(target,paint);
        paint.setColor(0xff78ffbc);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);
        c.drawRect(target,paint);paint.setStyle(Paint.Style.FILL);
    }
    static void illuminate(Canvas c,RectF r,Paint paint,float glow) {
        // Keep the soft highlight strictly within the calibrated lens rectangle.
        // Clipping also covers the core and protects adjacent bodywork.
        if(glow<=0)return;
        glow=Math.min(1f,glow);
        float rx=r.width()*.50f, ry=r.height()*.50f;
        if(rx<=0||ry<=0)return;
        c.save();
        c.clipRect(r);
        c.save();
        c.translate(r.centerX(),r.centerY());
        c.scale(rx,ry);
        paint.setColor(Color.WHITE);
        paint.setShader(new RadialGradient(0f,0f,1f,
            new int[]{0xeafff9e9,0x88e6f4ff,0x00e6f4ff},new float[]{0f,.48f,1f},Shader.TileMode.CLAMP));
        paint.setAlpha(Math.round(glow*210));c.drawCircle(0f,0f,1f,paint);
        paint.setShader(null);
        c.restore();
        // Keep the photo's original lamp details visible through the core.
        paint.setColor(0xfffff8eb);paint.setAlpha(Math.round(glow*95));
        c.drawOval(r,paint);paint.setAlpha(255);
        c.restore();
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if(!editing)return super.onTouchEvent(e);
        if(image.width()<=0||image.height()<=0)return false;
        float x=Math.max(0,Math.min(1,(e.getX()-image.left)/image.width()));
        float y=Math.max(0,Math.min(1,(e.getY()-image.top)/image.height()));
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if(!image.contains(e.getX(),e.getY())||regions.size()>=MAX)return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                startX=x;startY=y;pending=new RectF(x,y,x,y);invalidate();return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if(pending==null)return false;
                pending.set(Math.min(startX,x),Math.min(startY,y),Math.max(startX,x),Math.max(startY,y));
                if(e.getActionMasked()==MotionEvent.ACTION_UP) {
                    if(valid(pending))regions.add(new RectF(pending));
                    pending=null;performClick();getParent().requestDisallowInterceptTouchEvent(false);
                }
                invalidate();return true;
            case MotionEvent.ACTION_CANCEL:
                pending=null;getParent().requestDisallowInterceptTouchEvent(false);invalidate();return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
    void preview(){if(!regions.isEmpty()&&ValueAnimator.areAnimatorsEnabled())flash();}
    void undoRegion(){
        if(animator!=null)animator.cancel();
        glow=0;pending=null;
        if(!regions.isEmpty())regions.remove(regions.size()-1);
        invalidate();
    }
    void clearRegions(){if(animator!=null)animator.cancel();glow=0;regions.clear();pending=null;invalidate();}
    @Override protected void onDetachedFromWindow(){
        if(animator!=null){animator.cancel();animator=null;}
        glow=0;animate().withEndAction(null).cancel();
        setTranslationY(0);setScaleX(1);setScaleY(1);setAlpha(1);
        super.onDetachedFromWindow();
    }
}
