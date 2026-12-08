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

    @Test public void readsRenderedCyrillicReceipt() throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(900, 600, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.WHITE);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.MONOSPACE);
            paint.setTextSize(66);
            paint.setColor(Color.BLACK);
            canvas.drawText("КАССОВЫЙ ЧЕК", 55, 140, paint);
            canvas.drawText("Топливо АИ-95", 55, 245, paint);
            canvas.drawText("ИТОГО 1470,50", 55, 350, paint);
            String text = PhotoRecognition.read(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), bitmap, false);
            assertTrue(text, text.contains("ЧЕК"));
            assertTrue(text, text.contains("1470"));
        } finally {
            bitmap.recycle();
        }
    }

    @Test public void fillsOnlyLabeledExpiryForVehicleDocument() {
        PhotoRecognition.Result result = new PhotoRecognition.Result(
                "Свидетельство о регистрации\n99 АВ 123456\nВыдано 08.12.2021\nДействительно до 08.12.2031", "");
        assertEquals("СТС", result.documentTitle);
        assertEquals("99 АВ 123456", result.documentNumber);
        assertEquals("08.12.2031", result.documentEnd);
        assertEquals("", new PhotoRecognition.Result("Выдано 08.12.2021", "").documentEnd);
    }

    @Test public void parsesRussianReceiptAmountAndDate() {
        PhotoRecognition.Result result = new PhotoRecognition.Result(
                "КАССОВЫЙ ЧЕК\n08.12.2026\nИТОГО 1 420,50 руб.", "");
        assertEquals("1420,50", result.amount);
        assertEquals("08.12.2026", result.date);
    }
}
