package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Offline crop selector; the original image is never modified. */
final class PhotoCropView extends View {
    private Bitmap image;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF displayed=new RectF();
    private final RectF selection=new RectF(0,0,1,1);
    private final RectF previous=new RectF();
    private float startX,startY;
    private boolean dragging;

    PhotoCropView(Context context,Bitmap bitmap){
        super(context);
        image=bitmap;
        setContentDescription("Область кадрирования фото. По умолчанию фото целиком.");
        setClickable(true);
    }

    void reset(){selection.set(0,0,1,1);dragging=false;invalidate();}
    void release(){image=null;invalidate();}

    static Rect boundedPixels(RectF region,int width,int height){
        if(width<1||height<1)throw new IllegalArgumentException("Invalid image size");
        int l=Math.max(0,Math.min(width-1,(int)Math.floor(region.left*width)));
        int t=Math.max(0,Math.min(height-1,(int)Math.floor(region.top*height)));
        int r=Math.max(l+1,Math.min(width,(int)Math.ceil(region.right*width)));
        int b=Math.max(t+1,Math.min(height,(int)Math.ceil(region.bottom*height)));
        return new Rect(l,t,r,b);
    }

    Rect pixelRect(){return boundedPixels(selection,image.getWidth(),image.getHeight());}

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        canvas.drawColor(0xff14191c);
        if(image==null||getWidth()<=0||getHeight()<=0)return;
        float scale=Math.min(getWidth()/(float)image.getWidth(),getHeight()/(float)image.getHeight());
        float w=image.getWidth()*scale,h=image.getHeight()*scale;
        displayed.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);
        canvas.drawBitmap(image,null,displayed,paint);
        float l=displayed.left+selection.left*w,t=displayed.top+selection.top*h;
        float r=displayed.left+selection.right*w,b=displayed.top+selection.bottom*h;
        paint.setColor(0x99000000);
        canvas.drawRect(displayed.left,displayed.top,displayed.right,t,paint);
        canvas.drawRect(displayed.left,b,displayed.right,displayed.bottom,paint);
        canvas.drawRect(displayed.left,t,l,b,paint);
        canvas.drawRect(r,t,displayed.right,b,paint);
        paint.setColor(0xff81e3cf);paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2*getResources().getDisplayMetrics().density);
        canvas.drawRect(l,t,r,b,paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private static float clamp(float x){return Math.max(0,Math.min(1,x));}
    @Override public boolean onTouchEvent(MotionEvent event){
        if(!isEnabled()||image==null||displayed.isEmpty())return false;
        float x=clamp((event.getX()-displayed.left)/displayed.width());
        float y=clamp((event.getY()-displayed.top)/displayed.height());
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(!displayed.contains(event.getX(),event.getY()))return false;
                previous.set(selection);startX=x;startY=y;dragging=true;
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if(!dragging)return false;
                selection.set(Math.min(x,startX),Math.min(y,startY),Math.max(x,startX),Math.max(y,startY));
                if(event.getActionMasked()==MotionEvent.ACTION_UP){
                    if(selection.width()<0.08f||selection.height()<0.08f)selection.set(previous);
                    dragging=false;
                    if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
                    performClick();
                }
                invalidate();return true;
            case MotionEvent.ACTION_CANCEL:
                selection.set(previous);dragging=false;
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
                invalidate();return true;
            default:return dragging;
        }
    }

    @Override public boolean performClick(){super.performClick();return true;}
}
