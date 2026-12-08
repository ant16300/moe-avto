package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.googlecode.tesseract.android.TessBaseAPI;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONObject;

final class PhotoRecognition {
    private static final Pattern TOTAL = Pattern.compile(
            "(?iu)(?:ИТОГО|ИТОГ|К\\s*ОПЛАТЕ|ВСЕГО)\\s*[:=]*\\s*([0-9][0-9 \\u00a0]*[.,][0-9]{2}|[0-9]+)");
    private static final Pattern DATE = Pattern.compile(
            "(?<![0-9])([0-3][0-9])[./-]([01][0-9])[./-]((?:19|20)[0-9]{2})(?![0-9])");
    private static final Pattern ODOMETER = Pattern.compile("(?<![0-9])([0-9]{1,9})(?![0-9])");
    private static final Pattern DOCUMENT_NUMBER = Pattern.compile(
            "(?iu)(?<![0-9A-ZА-Я])(?:[0-9]{2}[ \u00a0]*[A-ZА-Я]{2}|[0-9]{4})[ \u00a0]*[0-9]{6}(?![0-9])");
    private static final Pattern DOCUMENT_END = Pattern.compile(
            "(?iu)(?:ДЕЙСТВУЕТ|ДЕЙСТВИТЕЛЕН|ДЕЙСТВИТЕЛЬНО|СРОК ДЕЙСТВИЯ)\\s*ДО"
                    + "[ \t:]*([0-3][0-9])[./-]([01][0-9])[./-]((?:19|20)[0-9]{2})");
    static final String[] DOCUMENT_TYPES = {"Чек", "Заказ-наряд", "Одометр", "Автомобильный документ"};

    private PhotoRecognition() {}

    static void recognize(MainActivity activity, Uri uri, int category) {
        Toast.makeText(activity, "Распознаём фото на устройстве", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                String image = PhotoSupport.copy(activity.getContentResolver(), uri);
                JSONObject attachment = new JSONObject().put(PhotoSupport.KEY, image);
                Bitmap bitmap = PhotoSupport.bitmap(attachment);
                if (bitmap == null) throw new IOException("Cannot decode recognition image");
                String text;
                try {
                    text = read(activity.getApplicationContext(), bitmap, category == 2);
                } finally {
                    bitmap.recycle();
                }
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) review(activity, category, text, image);
                });
            } catch (IOException | org.json.JSONException | RuntimeException | LinkageError error) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        Toast.makeText(activity, "Не удалось распознать фото", Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "photo-recognition").start();
    }

    static String read(Context context, Bitmap bitmap, boolean odometer) throws IOException {
        File root = extractModels(context);
        TessBaseAPI api = new TessBaseAPI();
        try {
            if (!api.init(root.getAbsolutePath(), odometer ? "eng" : "rus+eng")) {
                throw new IOException("Cannot initialize recognition");
            }
            if (odometer) {
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_LINE);
                api.setVariable("tessedit_char_whitelist", "0123456789 ");
            } else {
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO);
            }
            api.setImage(bitmap);
            String text = api.getUTF8Text();
            return text == null ? "" : text.trim();
        } finally {
            api.recycle();
        }
    }

    private static synchronized File extractModels(Context context) throws IOException {
        File root = new File(context.getFilesDir(), "ocr-87416418");
        File data = new File(root, "tessdata");
        if (!data.isDirectory() && !data.mkdirs()) throw new IOException("Cannot create language directory");
        for (String name : new String[]{"rus.traineddata", "eng.traineddata"}) {
            File target = new File(data, name);
            if (target.isFile()) continue;
            File staged = File.createTempFile("ocr-", ".part", data);
            try {
                try (InputStream input = context.getAssets().open("tessdata/" + name);
                        FileOutputStream output = new FileOutputStream(staged)) {
                    byte[] buffer = new byte[16384];
                    int size;
                    while ((size = input.read(buffer)) != -1) output.write(buffer, 0, size);
                }
                if (!staged.renameTo(target)) throw new IOException("Cannot install language model");
            } finally {
                if (staged.exists() && !staged.delete()) {
                    android.util.Log.w("MoeAvto", "Could not delete staged OCR data");
                }
            }
        }
        return root;
    }

    private static void review(MainActivity activity, int type, String value, String image) {
        if (value.isEmpty()) {
            Toast.makeText(activity, "Текст на фото не найден. Попробуйте снять крупнее.", Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout form = activity.fields();
        EditText text = activity.field(form, "Проверьте и исправьте распознанный текст", false);
        text.setSingleLine(false);
        text.setMinLines(3);
        text.setMaxLines(12);
        text.setText(value);
        AlertDialog dialog = activity.editor(DOCUMENT_TYPES[type] + " · проверка текста", form);
        dialog.getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnShowListener(ignored -> {
            android.widget.Button confirm = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
            confirm.setText("Продолжить");
            confirm.setOnClickListener(v -> {
                String reviewed = text.getText().toString().trim();
                if (reviewed.isEmpty()) {
                    text.setError("Проверьте текст");
                    return;
                }
                Result result = new Result(reviewed, image);
                if (type == 2 && result.mileage.isEmpty()) {
                    text.setError("Укажите показания одометра цифрами");
                    return;
                }
                dialog.dismiss();
                activity.reviewedRecognition(type, result);
            });
        });
        dialog.show();
    }

    static final class Result {
        final String text;
        final String image;
        final String amount;
        final String date;
        final String mileage;
        final String documentTitle;
        final String documentNumber;
        final String documentEnd;

        Result(String text, String image) {
            this.text = text;
            this.image = image;
            Matcher total = TOTAL.matcher(text);
            amount = total.find() ? total.group(1).replace(" ", "").replace("\u00a0", "") : "";
            Matcher detectedDate = DATE.matcher(text);
            date = detectedDate.find() ? String.format(Locale.ROOT, "%s.%s.%s",
                    detectedDate.group(1), detectedDate.group(2), detectedDate.group(3)) : "";
            Matcher detectedMileage = ODOMETER.matcher(text.replaceAll("(?<=[0-9])[ \\u00a0](?=[0-9])", ""));
            mileage = detectedMileage.find() ? detectedMileage.group(1) : "";
            String normalized = text.toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (normalized.contains("СВИДЕТЕЛЬСТВО О РЕГИСТРАЦИИ")) documentTitle = "СТС";
            else if (normalized.contains("ПАСПОРТ ТРАНСПОРТНОГО СРЕДСТВА")) documentTitle = "ПТС";
            else if (normalized.contains("ВОДИТЕЛЬСКОЕ УДОСТОВЕРЕНИЕ")) documentTitle = "Водительское удостоверение";
            else if (normalized.contains("ОСАГО")) documentTitle = "ОСАГО";
            else documentTitle = "";
            Matcher detectedNumber = DOCUMENT_NUMBER.matcher(text);
            documentNumber = detectedNumber.find() ? detectedNumber.group() : "";
            Matcher detectedEnd = DOCUMENT_END.matcher(normalized);
            documentEnd = detectedEnd.find() ? detectedEnd.group(1) + "." + detectedEnd.group(2)
                    + "." + detectedEnd.group(3) : "";
        }
    }
}
