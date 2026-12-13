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

    private PhotoSupport() {}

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
        int edge = Math.max(options.outWidth, options.outHeight);
        options.inSampleSize = 1;
        while (edge / options.inSampleSize > MAX_EDGE * 2) options.inSampleSize *= 2;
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
        String photo = record.optString(KEY);
        if (photo.isEmpty() || photo.length() > MAX_BYTES * 4 / 3 + 4) return null;
        try {
            byte[] data = Base64.decode(photo, Base64.NO_WRAP);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, options);
            if (options.outWidth < 1 || options.outHeight < 1
                    || options.outWidth > MAX_EDGE || options.outHeight > MAX_EDGE) return null;
            options.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, options);
        } catch (IllegalArgumentException error) {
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
        Bitmap bitmap;
        try{
            byte[] data=Base64.decode(encoded,Base64.NO_WRAP);
            bitmap=BitmapFactory.decodeByteArray(data,0,data.length);
        }catch(IllegalArgumentException error){bitmap=null;}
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
        android.widget.Button remove=new android.widget.Button(activity);
        remove.setText("Удалить фон");
        if(remover!=null)form.addView(remove);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Ваше фото")
            .setView(form).setNegativeButton("Отмена",null)
            .setPositiveButton("Использовать фото",null).create();
        dialog.setOnDismissListener(d->{crop.release();preview.recycle();});
        if(remover!=null)remove.setOnClickListener(v->{
            android.graphics.Rect area=crop.pixelRect();
            Bitmap selected=null;
            Bitmap work;
            try{
                selected=Bitmap.createBitmap(preview,area.left,area.top,area.width(),area.height());
                work=selected.copy(Bitmap.Config.ARGB_8888,false);
                if(work==null)throw new IllegalArgumentException("Cannot copy image");
            }catch(RuntimeException|OutOfMemoryError error){
                android.widget.Toast.makeText(activity,"Не удалось подготовить фото",android.widget.Toast.LENGTH_LONG).show();
                return;
            }finally{
                if(selected!=null&&selected!=preview)selected.recycle();
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            reset.setEnabled(false);crop.setEnabled(false);remove.setEnabled(false);
            remove.setText("Обработка…");
            new Thread(()->{
                String processed=null;
                Bitmap result=null;
                try{
                    result=remover.remove(work);
                    if(result!=null&&result!=work&&result.hasAlpha()
                            &&result.getWidth()==work.getWidth()&&result.getHeight()==work.getHeight()){
                        processed=encodeArtwork(result);
                    }
                }catch(Exception|LinkageError|OutOfMemoryError ignored){}
                finally{
                    if(result!=null&&result!=work&&!result.isRecycled())result.recycle();
                    work.recycle();
                }
                final String ready=processed;
                activity.runOnUiThread(()->{
                    if(activity.isFinishing()||activity.isDestroyed()||!dialog.isShowing())return;
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                    reset.setEnabled(true);crop.setEnabled(true);remove.setEnabled(true);
                    remove.setText("Удалить фон");
                    if(ready==null){
                        android.widget.Toast.makeText(activity,"Не удалось удалить фон. Исходное фото сохранено.",android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    previewProcessed(activity,ready,()->{
                        if(!dialog.isShowing()||activity.isFinishing()||activity.isDestroyed())return;
                        save.accept(ready);
                        dialog.dismiss();
                    });
                });
            },"remove-car-photo-background").start();
        });
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            android.graphics.Rect area=crop.pixelRect();
            if(area.left==0&&area.top==0&&area.right==preview.getWidth()&&area.bottom==preview.getHeight()){
                save.accept(encoded);dialog.dismiss();return;
            }
            Bitmap cropped;
            try{cropped=Bitmap.createBitmap(preview,area.left,area.top,area.width(),area.height());}
            catch(IllegalArgumentException error){
                android.widget.Toast.makeText(activity,"Выберите другую область",android.widget.Toast.LENGTH_LONG).show();return;
            }
            // The background encoder owns this separate bitmap, even if the dialog closes.
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            reset.setEnabled(false);crop.setEnabled(false);remove.setEnabled(false);
            new Thread(()->{
                String result=null;
                try{result=encodeArtwork(cropped);}catch(IOException|RuntimeException ignored){}
                finally{cropped.recycle();}
                final String ready=result;
                activity.runOnUiThread(()->{
                    if(activity.isFinishing()||activity.isDestroyed()||!dialog.isShowing())return;
                    if(ready!=null){save.accept(ready);dialog.dismiss();}
                    else{
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        reset.setEnabled(true);crop.setEnabled(true);remove.setEnabled(true);
                        android.widget.Toast.makeText(activity,"Не удалось сохранить обрезку",android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            },"crop-car-photo").start();
        }));
        dialog.show();
    }

    private static void previewProcessed(MainActivity activity,String encoded,Runnable accept){
        byte[] bytes;
        Bitmap image;
        try{
            bytes=Base64.decode(encoded,Base64.NO_WRAP);
            image=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        }catch(RuntimeException|OutOfMemoryError error){image=null;}
        if(image==null){
            android.widget.Toast.makeText(activity,"Не удалось открыть результат",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        final Bitmap preview=image;
        android.widget.LinearLayout form=activity.fields();
        activity.text(form,"Проверьте контуры автомобиля. Если фон удалён неточно, вернитесь к исходному фото.",14,activity.secondaryColor(),false);
        ImageView view=new ImageView(activity);
        view.setImageBitmap(preview);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setBackgroundColor(0xff233540);
        view.setContentDescription("Фото после удаления фона");
        form.addView(view,new android.widget.LinearLayout.LayoutParams(-1,activity.dp(240)));
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Предпросмотр без фона")
            .setView(form).setNegativeButton("К исходному фото",null)
            .setPositiveButton("Использовать результат",(d,w)->accept.run()).create();
        dialog.setOnDismissListener(d->{view.setImageDrawable(null);preview.recycle();});
        dialog.show();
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
