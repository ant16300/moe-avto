package ru.ant16300.moeavto;

import android.content.ContentResolver;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.io.InputStream;

final class ImageOrientation {
    private ImageOrientation() {}

    static int rotation(ContentResolver resolver, Uri uri) {
        try (InputStream input = resolver.openInputStream(uri)) {
            return input == null ? 0 : new ExifInterface(input).getRotationDegrees();
        } catch (IOException | RuntimeException error) {
            return 0;
        }
    }
}
