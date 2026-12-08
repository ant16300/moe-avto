package ru.ant16300.moeavto;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class PhotoRecognitionTest {
    @Test public void recognizesOdometerDigitsWithoutNetwork() throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(640, 200, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.WHITE);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.MONOSPACE);
            paint.setTextSize(115);
            paint.setColor(Color.BLACK);
            canvas.drawText("42180", 75, 145, paint);
            String text = PhotoRecognition.read(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), bitmap, true);
            assertEquals("42180", new PhotoRecognition.Result(text, "").mileage);
        } finally {
            bitmap.recycle();
        }
    }

    @Test public void parsesRussianReceiptAmountAndDate() {
        PhotoRecognition.Result result = new PhotoRecognition.Result(
                "КАССОВЫЙ ЧЕК\n08.12.2026\nИТОГО 1 420,50 руб.", "");
        assertEquals("1420,50", result.amount);
        assertEquals("08.12.2026", result.date);
    }
}
