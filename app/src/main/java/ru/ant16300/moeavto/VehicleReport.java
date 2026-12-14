package ru.ant16300.moeavto;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import androidx.core.content.FileProvider;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONObject;

final class VehicleReport {
    private static final Locale RUSSIAN = Locale.forLanguageTag("ru");
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 42;

    enum Scope {
        EXPENSES("Отчёт по расходам", true),
        SERVICE("Сервисная история", true),
        BUYER("Отчёт об обслуживании", false);

        final String title;
        final boolean prices;

        Scope(String title, boolean prices) {
            this.title = title;
            this.prices = prices;
        }
    }

    private final Scope scope;
    private final String car;
    private final long mileage;
    private final List<Row> rows = new ArrayList<>();
    private BigDecimal total = BigDecimal.ZERO;

    VehicleReport(JSONObject vehicle, JSONArray history, boolean redact) {
        this(vehicle, history, Scope.EXPENSES, redact);
    }

    VehicleReport(JSONObject vehicle, JSONArray history, Scope scope, boolean redact) {
        this(vehicle, history, scope, !redact, !redact, !redact);
    }

    VehicleReport(JSONObject vehicle, JSONArray history, Scope scope, boolean includeName,
            boolean includeNotes, boolean includeService) {
        this.scope = scope;
        car = includeName ? vehicle.optString("name") : "Автомобиль";
        mileage = vehicle.optLong("km");
        for (int i = 0; i < history.length(); i++) {
            JSONObject record = history.optJSONObject(i);
            if (record == null || !vehicle.optString("id").equals(record.optString("car"))) {
                continue;
            }
            String category = record.optString("type");
            if (scope != Scope.EXPENSES && !"ТО".equals(category) && !"Ремонт".equals(category)
                    && !"Запчасти".equals(category)) continue;
            Row row = new Row(record, includeNotes, includeService);
            rows.add(row);
            total = total.add(row.cost);
        }
        rows.sort(Comparator.comparingLong((Row row) -> row.time).reversed());
    }

    List<String> reportLines() {
        DateFormat date = DateFormat.getDateInstance(DateFormat.MEDIUM, RUSSIAN);
        List<String> lines = new ArrayList<>();
        lines.add("Моё авто · " + scope.title);
        lines.add(car + " · " + mileage + " км");
        if (scope.prices) lines.add("Всего расходов: " + amount(total) + " ₽");
        if (rows.isEmpty()) lines.add("Записей пока нет");
        for (Row row : rows) {
            lines.add(date.format(new Date(row.time)) + " · " + row.category + " · "
                    + row.mileage + " км" + (scope.prices ? " · " + amount(row.cost) + " ₽" : ""));
            if (!row.service.isEmpty()) lines.add(row.service);
            if (!row.description.isEmpty()) lines.add(row.description);
        }
        if (scope == Scope.BUYER) lines.add("Отчёт составлен по записям владельца и не подтверждает техническое состояние автомобиля.");
        return lines;
    }

    Intent createShareIntent(Context context, boolean pdf) throws IOException {
        File directory = new File(context.getCacheDir(), "reports");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IOException("Report folder unavailable");
        }
        File[] oldReports = directory.listFiles();
        if (oldReports != null) {
            long cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L;
            for (File old : oldReports) {
                if (old.lastModified() < cutoff && !old.delete()) {
                    android.util.Log.w("MoeAvto", "Could not delete an expired report");
                }
            }
        }
        File file = File.createTempFile("moe-avto-", pdf ? ".pdf" : ".csv", directory);
        try {
            if (pdf) {
                writePdf(file);
            } else {
                writeCsv(file);
            }
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".reports", file);
            return new Intent(Intent.ACTION_SEND).setType(pdf ? "application/pdf" : "text/csv")
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (IOException | RuntimeException error) {
            if (!file.delete()) {
                android.util.Log.w("MoeAvto", "Could not delete an incomplete report");
            }
            throw error;
        }
    }

    private void writeCsv(File file) throws IOException {
        DateFormat date = DateFormat.getDateInstance(DateFormat.MEDIUM, RUSSIAN);
        try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                new FileOutputStream(file), StandardCharsets.UTF_8))) {
            writer.write('\ufeff');
            csvRow(writer, "Автомобиль", "Дата", "Категория", "Пробег, км",
                    scope.prices ? "Стоимость, ₽" : "", "Описание", "Автосервис");
            for (Row row : rows) {
                csvRow(writer, car, date.format(new Date(row.time)), row.category,
                        Long.toString(row.mileage), scope.prices ? amount(row.cost) : "",
                        row.description, row.service);
            }
            csvRow(writer, car, "", scope.prices ? "Всего" : "Текущий пробег",
                    Long.toString(mileage), scope.prices ? amount(total) : "", "", "");
        }
    }

    private static void csvRow(BufferedWriter writer, String... columns) throws IOException {
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) writer.write(';');
            String value = columns[i];
            String trimmed = value.trim();
            if ((!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0)
                    || value.startsWith("\t") || value.startsWith("\r") || value.startsWith("\n")) {
                value = "'" + value;
            }
            writer.write('"');
            writer.write(value.replace("\"", "\"\""));
            writer.write('"');
        }
        writer.write("\r\n");
    }

    private void writePdf(File file) throws IOException {
        writePdf(file,false);
        // API 26's PDF font writer can produce files its own renderer rejects.
        // Keep searchable text whenever the ordinary output is readable.
        if (android.os.Build.VERSION.SDK_INT <= 27) {
            try { verifyPdf(file); }
            catch (IOException | RuntimeException incompatible) {
                writePdf(file,true);
                verifyPdf(file);
            }
        }
    }

    private static void verifyPdf(File file) throws IOException {
        android.os.ParcelFileDescriptor fd=android.os.ParcelFileDescriptor.open(file,
                android.os.ParcelFileDescriptor.MODE_READ_ONLY);
        android.graphics.pdf.PdfRenderer renderer;
        try { renderer=new android.graphics.pdf.PdfRenderer(fd); }
        catch (IOException | RuntimeException error) { fd.close(); throw error; }
        try (android.graphics.pdf.PdfRenderer pdf=renderer) {
            if(pdf.getPageCount()<1)throw new IOException("Empty PDF");
        }
    }

    private void writePdf(File file,boolean raster) throws IOException {
        TextPaint body = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        body.setColor(Color.BLACK);
        body.setTextSize(12);
        TextPaint header = new TextPaint(body);
        header.setTextSize(19);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        PdfDocument document = new PdfDocument();
        try (FileOutputStream output = new FileOutputStream(file)) {
            PageWriter writer = new PageWriter(document,raster);
            try {
                List<String> lines = reportLines();
                for (int i = 0; i < lines.size(); i++) writer.write(lines.get(i), i == 0 ? header : body);
            } finally {
                writer.finishPage();
            }
            document.writeTo(output);
        } finally {
            document.close();
        }
    }

    private static String amount(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static final class PageWriter {
        private final PdfDocument document;
        private PdfDocument.Page page;
        private int number;
        private int y;
        private final boolean raster;
        private android.graphics.Bitmap sheet;
        private android.graphics.Canvas target;

        PageWriter(PdfDocument document, boolean raster) {
            this.document = document;
            this.raster = raster;
            startPage();
        }

        private void startPage() {
            // Approximately 216 dpi: preserve clear Cyrillic glyphs, wrapping
            // and layout without relying on the legacy embedded-font writer.
            if(raster){
                sheet=android.graphics.Bitmap.createBitmap(PAGE_WIDTH*3,PAGE_HEIGHT*3,
                        android.graphics.Bitmap.Config.RGB_565);
                sheet.eraseColor(Color.WHITE);
                target=new android.graphics.Canvas(sheet);
                target.scale(3,3);
            }
            try{
                page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, ++number).create());
                if(!raster)target=page.getCanvas();
                y = MARGIN;
            }catch(RuntimeException error){
                if(sheet!=null){sheet.recycle();sheet=null;}
                throw error;
            }
        }

        void finishPage() {
            if(page==null)return;
            try {
                if(raster){
                    android.graphics.Paint imagePaint=new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
                    page.getCanvas().drawBitmap(sheet,null,new android.graphics.Rect(0,0,PAGE_WIDTH,PAGE_HEIGHT),imagePaint);
                }
            }finally{
                try{document.finishPage(page);}
                finally{
                    page=null;target=null;
                    if(sheet!=null){sheet.recycle();sheet=null;}
                }
            }
        }

        void write(String text, TextPaint paint) {
            StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(),
                            paint, PAGE_WIDTH - MARGIN * 2)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
            for (int line = 0; line < layout.getLineCount(); line++) {
                int top = layout.getLineTop(line);
                int height = layout.getLineBottom(line) - top;
                if (y + height > PAGE_HEIGHT - MARGIN) {
                    finishPage();
                    startPage();
                }
                android.graphics.Canvas canvas = target;
                canvas.save();
                canvas.clipRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + height);
                canvas.translate(MARGIN, y - top);
                layout.draw(canvas);
                canvas.restore();
                y += height;
            }
            y += 6;
        }
    }

    private static final class Row {
        final long time;
        final String category;
        final String description;
        final String service;
        final long mileage;
        final BigDecimal cost;

        Row(JSONObject record, boolean includeNotes, boolean includeService) {
            time = record.optLong("time");
            category = record.optString("type");
            description = includeNotes ? record.optString("description") : "";
            service = includeService ? record.optString("service") : "";
            mileage = record.optLong("km");
            cost = BigDecimal.valueOf(record.optDouble("cost", 0));
        }
    }
}
