package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.widget.ImageView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class PhotoSupport {
    static final String KEY = "photo";
    private static final int MAX_BYTES = 360 * 1024;
    private static final int MAX_EDGE = 1440;
    private static final long MAX_IMPORT_PIXELS = 4_194_304L;

    // At most one native inference at a time, even if a preview is cancelled.
    private static final java.util.concurrent.ThreadPoolExecutor PHOTO_TASKS =
        new java.util.concurrent.ThreadPoolExecutor(1,1,30,java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(1),r->new Thread(r,"prepare-car-photo"));
    static { PHOTO_TASKS.allowCoreThreadTimeOut(true); }


    private PhotoSupport() {}

    // Share the bounded worker with background removal so decoding and native
    // inference cannot allocate their largest buffers concurrently.
    static boolean enqueuePhotoTask(Runnable task) {
        try {
            PHOTO_TASKS.execute(task);
            return true;
        }catch(java.util.concurrent.RejectedExecutionException busy){
            return false;
        }
    }

    static String copy(ContentResolver resolver, Uri source) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(source)) {
            if (input == null) throw new IOException("Cannot read selected photo");
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth < 1 || options.outHeight < 1
                || options.outWidth > 32000 || options.outHeight > 32000) {
            throw new IOException("Unsupported image");
        }
        int exifRotation = ImageOrientation.rotation(resolver, source);
        options.inJustDecodeBounds = false;
        options.inSampleSize = importSampleSize(options.outWidth,options.outHeight);
        Bitmap sourceBitmap;
        try (InputStream input = resolver.openInputStream(source)) {
            if (input == null) throw new IOException("Cannot read selected photo");
            sourceBitmap = BitmapFactory.decodeStream(input, null, options);
        }
        if (sourceBitmap == null) throw new IOException("Cannot decode selected photo");
        Bitmap resized = sourceBitmap;
        try {
            int longest = Math.max(sourceBitmap.getWidth(), sourceBitmap.getHeight());
            if (longest > MAX_EDGE) {
                resized = Bitmap.createScaledBitmap(sourceBitmap,
                        Math.max(1, sourceBitmap.getWidth() * MAX_EDGE / longest),
                        Math.max(1, sourceBitmap.getHeight() * MAX_EDGE / longest), true);
            }
            if (exifRotation != 0) {
                android.graphics.Matrix transform = new android.graphics.Matrix();
                transform.postRotate(exifRotation);
                Bitmap rotated = Bitmap.createBitmap(resized, 0, 0,
                        resized.getWidth(), resized.getHeight(), transform, true);
                if (rotated != resized && resized != sourceBitmap) resized.recycle();
                resized = rotated;
            }
            return encodeArtwork(resized);
        } finally {
            if (resized != sourceBitmap) resized.recycle();
            sourceBitmap.recycle();
        }
    }

    // Bound the intermediate decoder allocation as well as the final image dimensions.
    static int importSampleSize(int width,int height) {
        if(width<1||height<1||width>32000||height>32000)
            throw new IllegalArgumentException("Unsupported image");
        int sample=1;
        while((long)((width+sample-1)/sample)*((height+sample-1)/sample)>MAX_IMPORT_PIXELS
                || (Math.max(width,height)+sample-1)/sample>MAX_EDGE*2) sample*=2;
        return sample;
    }

    static String encode(Bitmap bitmap) throws IOException {
        return encodeWithFormat(bitmap, Bitmap.CompressFormat.JPEG);
    }

    /** Personal and catalog cutouts must retain transparency when stored in the garage. */
    @SuppressWarnings("deprecation") // WEBP supports alpha on all supported API levels.
    static String encodeArtwork(Bitmap bitmap) throws IOException {
        return encodeWithFormat(bitmap, bitmap.hasAlpha()
                ? Bitmap.CompressFormat.WEBP : Bitmap.CompressFormat.JPEG);
    }

    private static String encodeWithFormat(Bitmap bitmap, Bitmap.CompressFormat format) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (int quality = 88; quality >= 40; quality -= 12) {
            output.reset();
            if (bitmap.compress(format, quality, output) && output.size() <= MAX_BYTES)
                return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP);
        }
        throw new IOException("Selected photo is too large");
    }

    static Bitmap bitmap(JSONObject record) {
        return decodeStored(record.optString(KEY));
    }

    private static Bitmap decodeStored(String photo) {
        if(photo==null||photo.isEmpty()||photo.length()>MAX_BYTES*4/3+4)return null;
        try {
            byte[] data=Base64.decode(photo,Base64.NO_WRAP);
            if(data.length>MAX_BYTES)return null;
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(data,0,data.length,options);
            if(options.outWidth<1||options.outHeight<1
                    ||options.outWidth>MAX_EDGE||options.outHeight>MAX_EDGE)return null;
            options.inJustDecodeBounds=false;
            return BitmapFactory.decodeByteArray(data,0,data.length,options);
        }catch(RuntimeException|OutOfMemoryError error){
            return null;
        }
    }

    /** Optional local processor. No processor or model is enabled in the release build yet. */
    interface BackgroundRemover {
        Bitmap remove(Bitmap source) throws Exception;
    }

    static void confirmPersonalPhoto(MainActivity activity,String encoded,java.util.function.Consumer<String> save){
        confirmPersonalPhoto(activity,encoded,save,null);
    }

    static void confirmPersonalPhoto(MainActivity activity,String encoded,java.util.function.Consumer<String> save,
            BackgroundRemover remover){
        if(remover!=null){
            automaticPhoto(activity,encoded,save,remover);
            return;
        }
        Bitmap bitmap=decodeStored(encoded);
        if(bitmap==null){
            android.widget.Toast.makeText(activity,"Не удалось открыть фото",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        final Bitmap preview=bitmap;
        android.widget.LinearLayout form=activity.fields();
        activity.text(form,"Выделите нужную область пальцем или оставьте фото целиком.",14,activity.secondaryColor(),false);
        PhotoCropView crop=new PhotoCropView(activity,preview);
        form.addView(crop,new android.widget.LinearLayout.LayoutParams(-1,activity.dp(240)));
        android.widget.Button reset=new android.widget.Button(activity);
        reset.setText("Фото целиком");
        reset.setOnClickListener(v->crop.reset());
        form.addView(reset);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Ваше фото")
            .setView(form).setNegativeButton("Отмена",null)
            .setPositiveButton("Использовать фото",null).create();
        dialog.setOnDismissListener(d->{crop.release();preview.recycle();});
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            android.graphics.Rect area=crop.pixelRect();
            if(area.left==0&&area.top==0&&area.right==preview.getWidth()&&area.bottom==preview.getHeight()){
                save.accept(encoded);dialog.dismiss();return;
            }
            Bitmap cropped;
            try{cropped=Bitmap.createBitmap(preview,area.left,area.top,area.width(),area.height());}
            catch(IllegalArgumentException|OutOfMemoryError error){
                android.widget.Toast.makeText(activity,"Выберите другую область",android.widget.Toast.LENGTH_LONG).show();return;
            }
            // The background encoder owns this separate bitmap, even if the dialog closes.
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            reset.setEnabled(false);crop.setEnabled(false);
            new Thread(()->{
                String result=null;
                try{result=encodeArtwork(cropped);}catch(IOException|RuntimeException|OutOfMemoryError ignored){}
                finally{cropped.recycle();}
                final String ready=result;
                activity.runOnUiThread(()->{
                    if(activity.isFinishing()||activity.isDestroyed()||!dialog.isShowing())return;
                    if(ready!=null){save.accept(ready);dialog.dismiss();}
                    else{
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        reset.setEnabled(true);crop.setEnabled(true);
                        android.widget.Toast.makeText(activity,"Не удалось сохранить обрезку",android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            },"crop-car-photo").start();
        }));
        dialog.show();
    }


    /** One preview: process automatically; original remains available even during inference. */
    private static void automaticPhoto(MainActivity activity,String encoded,
            java.util.function.Consumer<String> save,BackgroundRemover remover){
        Bitmap original=decodeStored(encoded);
        if(original==null){
            android.widget.Toast.makeText(activity,"Не удалось открыть фото",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        final Bitmap source=original;
        final Bitmap[] displayed={source};
        final String[] chosen={encoded};
        android.widget.LinearLayout form=activity.fields();
        android.widget.TextView status=activity.text(form,"Подготавливаем фото…",14,activity.secondaryColor(),false);
        ImageView view=new ImageView(activity);
        view.setImageBitmap(source);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setBackgroundColor(0xff233540);
        view.setContentDescription("Фото автомобиля");
        form.addView(view,new android.widget.LinearLayout.LayoutParams(-1,activity.dp(240)));
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Фото автомобиля").setView(form)
            .setNegativeButton("Отмена",null)
            .setNeutralButton("Исходное фото",(d,w)->save.accept(encoded))
            .setPositiveButton("Сохранить",(d,w)->save.accept(chosen[0])).create();
        final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
        Runnable task=()->{
            if(closed.get())return;
            String processed=null;
            Bitmap owned=null,result=null;
            try{
                owned=decodeStored(encoded);
                if(owned!=null&&!closed.get()){
                    result=remover.remove(owned);
                    if(!closed.get()&&result!=null&&result!=owned&&result.hasAlpha()
                        &&result.getWidth()==owned.getWidth()&&result.getHeight()==owned.getHeight())
                        processed=encodeArtwork(result);
                }
            }catch(Exception|LinkageError|OutOfMemoryError ignored){}
            finally{
                if(result!=null&&result!=owned&&!result.isRecycled())result.recycle();
                if(owned!=null&&!owned.isRecycled())owned.recycle();
            }
            if(closed.get())return;
            final String ready=processed;
            activity.runOnUiThread(()->{
                if(closed.get()||activity.isFinishing()||activity.isDestroyed()||!dialog.isShowing())return;
                Bitmap cut=decodeStored(ready);
                if(cut!=null){
                    displayed[0]=cut;
                    chosen[0]=ready;
                    view.setImageBitmap(cut);
                    status.setText("Фото готово");
                }else{
                    status.setText("Используем исходное фото");
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(android.view.View.GONE);
                }
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            });
        };
        dialog.setOnDismissListener(d->{
            closed.set(true);
            PHOTO_TASKS.remove(task);
            view.setImageDrawable(null);
            if(displayed[0]!=source)displayed[0].recycle();
            source.recycle();
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        try{PHOTO_TASKS.execute(task);}
        catch(java.util.concurrent.RejectedExecutionException busy){
            status.setText("Используем исходное фото");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(android.view.View.GONE);
        }
    }

    static void preview(MainActivity activity, JSONObject record) {
        Bitmap bitmap = bitmap(record);
        if (bitmap == null) return;
        ImageView view = new ImageView(activity);
        view.setImageBitmap(bitmap);
        view.setAdjustViewBounds(true);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setContentDescription("Прикреплённое фото");
        AlertDialog dialog = new AlertDialog.Builder(activity).setView(view)
                .setPositiveButton("Закрыть", null).create();
        dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(ignored -> {
            view.setImageDrawable(null);
            bitmap.recycle();
        });
        dialog.show();
    }
}
