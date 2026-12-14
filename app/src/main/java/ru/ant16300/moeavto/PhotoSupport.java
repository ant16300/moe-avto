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

    // Bound concurrent photo decoding to protect memory.
    private static final java.util.concurrent.ThreadPoolExecutor PHOTO_TASKS =
        new java.util.concurrent.ThreadPoolExecutor(1,1,30,java.util.concurrent.TimeUnit.SECONDS,
            new java.util.concurrent.ArrayBlockingQueue<>(1),r->new Thread(r,"prepare-car-photo"));
    static { PHOTO_TASKS.allowCoreThreadTimeOut(true); }


    private PhotoSupport() {}

    // Keep photo decoding off the UI thread, with a bounded queue.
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

    /** Preserve transparency in imported and previously saved images. */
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

    /** Display the actual imported photo; never require a model or change its background. */
    static void confirmOriginalCarPhoto(MainActivity activity, String encoded,
            java.util.function.Consumer<String> save) {
        Bitmap source = decodeStored(encoded);
        if (source == null) {
            android.widget.Toast.makeText(activity, "Не удалось открыть фото", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        android.widget.LinearLayout form = activity.fields();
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
