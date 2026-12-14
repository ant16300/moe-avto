package ru.ant16300.moeavto;

import android.content.ContentResolver;
import android.graphics.Matrix;
import android.net.Uri;
import androidx.exifinterface.media.ExifInterface;
import java.io.IOException;
import java.io.InputStream;

final class ImageOrientation {
    private ImageOrientation() {}

    static int read(ContentResolver resolver, Uri uri) {
        try (InputStream input=resolver.openInputStream(uri)) {
            return input==null?ExifInterface.ORIENTATION_NORMAL:
                new ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
        }catch(IOException|RuntimeException error){
            return ExifInterface.ORIENTATION_NORMAL;
        }
    }

    // Retain the rotation-only helper for existing consumers.
    static int rotation(ContentResolver resolver, Uri uri) {
        switch(read(resolver,uri)){
            case ExifInterface.ORIENTATION_ROTATE_180:
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:return 180;
            case ExifInterface.ORIENTATION_ROTATE_90:
            case ExifInterface.ORIENTATION_TRANSVERSE:return 90;
            case ExifInterface.ORIENTATION_ROTATE_270:
            case ExifInterface.ORIENTATION_TRANSPOSE:return 270;
            default:return 0;
        }
    }

    /** Map encoded pixels to display orientation, including all mirrored cases. */
    static Matrix transform(int orientation) {
        Matrix m=new Matrix();
        switch(orientation){
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.setScale(-1,1);break;
            case ExifInterface.ORIENTATION_ROTATE_180:m.setRotate(180);break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:m.setScale(1,-1);break;
            case ExifInterface.ORIENTATION_TRANSPOSE:m.setValues(new float[]{0,1,0,1,0,0,0,0,1});break;
            case ExifInterface.ORIENTATION_ROTATE_90:m.setRotate(90);break;
            case ExifInterface.ORIENTATION_TRANSVERSE:m.setValues(new float[]{0,-1,0,-1,0,0,0,0,1});break;
            case ExifInterface.ORIENTATION_ROTATE_270:m.setRotate(270);break;
            default:break;
        }
        return m;
    }
}
