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
        int exifOrientation = ImageOrientation.read(resolver, source);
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
            android.graphics.Matrix transform=ImageOrientation.transform(exifOrientation);
            if (!transform.isIdentity()) {
                Bitmap rotated=Bitmap.createBitmap(resized,0,0,resized.getWidth(),resized.getHeight(),transform,true);
                if(rotated!=resized&&resized!=sourceBitmap)resized.recycle();
                resized=rotated;
            }
            return encodeImportedPhoto(resized);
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

    // Preserve the usual full-resolution encoding. Only if the existing
    // storage limit would reject the import, retry with bounded smaller copies.
    // This runs before segmentation, so subsequent mask coordinates remain aligned.
    static String encodeImportedPhoto(Bitmap original) throws IOException {
        try {
            return encodeArtwork(original);
        } catch (IOException tooLarge) {
            for (int percent : new int[]{80, 64, 50}) {
                int width = Math.max(1, original.getWidth() * percent / 100);
                int height = Math.max(1, original.getHeight() * percent / 100);
                if (width == original.getWidth() && height == original.getHeight()) continue;
                Bitmap smaller = Bitmap.createScaledBitmap(original, width, height, true);
                try {
                    return encodeArtwork(smaller);
                } catch (IOException stillTooLarge) {
                    // Try the next bounded resolution; never raise the storage cap.
                } finally {
                    if (smaller != original) smaller.recycle();
                }
            }
            throw tooLarge;
        }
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

    // Check the actual output, not merely the bitmap's alpha-capable format.
    // Avoid replacing a photo with an invisible result or an entirely opaque copy.
    static boolean hasUsableCutout(Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled() || !bitmap.hasAlpha()) return false;
        int width=bitmap.getWidth(),height=bitmap.getHeight();
        if(width<1||height<1||width>MAX_EDGE||height>MAX_EDGE)return false;
        int[] row=new int[width];
        boolean foreground=false,background=false;
        for(int y=0;y<height;y++){
            bitmap.getPixels(row,0,width,0,y,width,1);
            for(int pixel:row){
                int alpha=pixel>>>24;
                foreground|=alpha>=128;
                background|=alpha<128;
                if(foreground&&background)return true;
            }
        }
        return false;
    }

    // A semantic rejection is different from a technical failure: do not
    // replace a saved car photo with an image the processor explicitly rejected.
    enum Rejection {
        NO_CAR("Автомобиль не найден. Переснимите фото или выберите другое."),
        MULTIPLE_CARS("В кадре несколько автомобилей. Оставьте только своё авто."),
        PRIVATE_DATA("В кадре есть документы или лишние личные данные. Выберите другое фото."),
        POOR_QUALITY("Снимок нечёткий или пересвеченный. Выберите другое фото."),
        POOR_LIGHT("Снимок слишком тёмный или нечёткий. Выберите хорошее освещение."),
        CROPPED_CAR("Автомобиль не помещается в кадр целиком. Отойдите немного дальше.");
        final String message;
        Rejection(String message){this.message=message;}
    }
    static final class UnsuitablePhoto extends Exception {
        final Rejection reason;
        UnsuitablePhoto(Rejection reason){super(java.util.Objects.requireNonNull(reason).message);this.reason=reason;}
    }

    /** Display the actual imported photo; never require a model or change its background. */
    static void confirmOriginalCarPhoto(MainActivity activity, String encoded,
            java.util.function.Consumer<String> save) {
        Bitmap source = decodeStored(encoded);
        if (source == null) {
            android.widget.Toast.makeText(activity, "Не удалось открыть фото", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        android.widget.LinearLayout form = activity.fields();
        activity.text(form, "Проверьте, что в кадре только ваше авто, снимок чёткий и нет документов или лишних личных данных.",
                14, activity.secondaryColor(), false);
        ImageView view = new ImageView(activity);
        view.setImageBitmap(source);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setContentDescription("Фото автомобиля");
        form.addView(view, new android.widget.LinearLayout.LayoutParams(-1, activity.dp(240)));
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Фото автомобиля")
                .setView(form).setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", (d, w) -> save.accept(encoded)).create();
        dialog.setOnDismissListener(d -> {
            view.setImageDrawable(null);
            source.recycle();
        });
        dialog.show();
        if (dialog.getWindow() != null)
            dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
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
        confirmPersonalPhoto(activity,encoded,save,remover,null);
    }

    static void confirmPersonalPhoto(MainActivity activity,String encoded,java.util.function.Consumer<String> save,
            BackgroundRemover remover,Runnable retry){
        automaticPhoto(activity,encoded,save,remover,retry);
    }


    /** One preview: process automatically; explicit semantic rejection prevents saving. */
    private static void automaticPhoto(MainActivity activity,String encoded,
            java.util.function.Consumer<String> save,BackgroundRemover remover,Runnable retry){
        Bitmap original=decodeStored(encoded);
        if(original==null){
            android.widget.Toast.makeText(activity,"Не удалось открыть фото",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        final Bitmap source=original;
        final Bitmap[] displayed={source};
        final String[] chosen={encoded};
        final boolean[] retryRequired={false};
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
            .setNeutralButton("Исходное фото",(d,w)->{if(!retryRequired[0])save.accept(encoded);})
            .setPositiveButton("Сохранить",(d,w)->{
                if(retryRequired[0]){
                    if(retry!=null)activity.getWindow().getDecorView().post(()->{
                        if(!activity.isFinishing()&&!activity.isDestroyed())retry.run();
                    });
                }else save.accept(chosen[0]);
            }).create();
        final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
        Runnable task=()->{
            if(closed.get())return;
            String processed=null;
            Rejection reason=null;
            Bitmap owned=null,result=null;
            try{
                owned=decodeStored(encoded);
                if(owned!=null&&!closed.get()){
                    result=remover.remove(owned);
                    if(!closed.get()&&result!=null&&result!=owned&&result.hasAlpha()
                        &&result.getWidth()==owned.getWidth()&&result.getHeight()==owned.getHeight()
                        &&hasUsableCutout(result))
                        processed=encodeArtwork(result);
                }
            }catch(UnsuitablePhoto unsuitable){reason=unsuitable.reason;}
            catch(Exception|LinkageError|OutOfMemoryError ignored){}
            finally{
                if(result!=null&&result!=owned&&!result.isRecycled())result.recycle();
                if(owned!=null&&!owned.isRecycled())owned.recycle();
            }
            if(closed.get())return;
            final String ready=processed;
            final Rejection failure=reason;
            activity.runOnUiThread(()->{
                if(closed.get()||activity.isFinishing()||activity.isDestroyed()||!dialog.isShowing())return;
                if(failure!=null){
                    retryRequired[0]=true;
                    offerDifferentPhoto(dialog,status,failure.message,retry!=null);
                    return;
                }
                Bitmap cut=decodeStored(ready);
                if(cut!=null){
                    displayed[0]=cut;
                    chosen[0]=ready;
                    view.setImageBitmap(cut);
                    status.setText("Фото готово");
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
                }else{
                    if(retry!=null){
                        retryRequired[0]=true;
                        offerDifferentPhoto(dialog,status,"Не удалось обработать фото. Попробуйте ещё раз или выберите другое.",true);
                        return;
                    }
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
        if(remover==null){
            if(retry!=null){
                retryRequired[0]=true;
                offerDifferentPhoto(dialog,status,"Проверка фото временно недоступна. Попробуйте ещё раз или выберите другое.",true);
                return;
            }
            status.setText("Используем исходное фото");
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(android.view.View.GONE);
            return;
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        // Do not permit a user-facing import to bypass a pending suitability verdict.
        if(retry!=null)dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
        try{PHOTO_TASKS.execute(task);}
        catch(java.util.concurrent.RejectedExecutionException busy){
            if(retry!=null){
                retryRequired[0]=true;
                offerDifferentPhoto(dialog,status,"Обработка ещё не завершена. Попробуйте чуть позже.",true);
            }else{
                status.setText("Используем исходное фото");
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(android.view.View.GONE);
            }
        }
    }

    private static void offerDifferentPhoto(AlertDialog dialog,android.widget.TextView status,
            String message,boolean canRetry){
        status.setText(message);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(android.view.View.GONE);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText("Другое фото");
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(canRetry);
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
