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
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            for (int quality = 88; quality >= 40; quality -= 12) {
                output.reset();
                if (resized.compress(Bitmap.CompressFormat.JPEG, quality, output) && output.size() <= MAX_BYTES) {
                    return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP);
                }
            }
            throw new IOException("Selected photo is too large");
        } finally {
            if (resized != sourceBitmap) resized.recycle();
            sourceBitmap.recycle();
        }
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

    static void confirmPersonalPhoto(MainActivity activity,String encoded,Runnable save){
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
        ImageView view=new ImageView(activity);
        view.setImageBitmap(preview);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setAdjustViewBounds(true);
        view.setMaxHeight(activity.dp(320));
        view.setContentDescription("Предпросмотр своего фото");
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Ваше фото")
            .setView(view).setNegativeButton("Отмена",null)
            .setPositiveButton("Использовать фото",(d,i)->save.run()).create();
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
