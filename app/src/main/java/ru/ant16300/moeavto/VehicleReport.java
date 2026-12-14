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
        BUYER("История для покупателя", false);

        final String title;
        final boolean prices;

        Scope(String title, boolean prices) {
            this.title = title;
            this.prices = prices;
        }
    }

    static final String BUYER_NOTICE = "Отчёт составлен по записям владельца. Не является подтверждением технического состояния или диагностики автомобиля.";
    static final class BuyerFields {
        final boolean name, mileage, description, service, prices;
        BuyerFields(boolean name,boolean mileage,boolean description,boolean service,boolean prices){
            this.name=name;this.mileage=mileage;this.description=description;this.service=service;this.prices=prices;
        }
        static BuyerFields defaults(){return new BuyerFields(false,true,false,false,false);}
    }
    private final Scope scope;
    private final String car;
    private final long mileage;
    private final boolean prices, showMileage;
    private final List<Row> rows = new ArrayList<>();
    private BigDecimal total = BigDecimal.ZERO;

    VehicleReport(JSONObject vehicle, JSONArray history, boolean redact) {
        this(vehicle, history, Scope.EXPENSES, redact);
    }

    VehicleReport(JSONObject vehicle, JSONArray history, Scope scope, boolean redact) {
        this(vehicle,history,scope,new BuyerFields(!redact,true,!redact,!redact,scope.prices));
    }

    VehicleReport(JSONObject vehicle,JSONArray history,BuyerFields fields){
        this(vehicle,history,Scope.BUYER,fields);
    }

    private VehicleReport(JSONObject vehicle,JSONArray history,Scope scope,BuyerFields fields){
        this.scope = scope;
        car = fields.name ? vehicle.optString("name") : "Автомобиль";
        mileage = vehicle.optLong("km");
        prices=fields.prices;
        showMileage=fields.mileage;
        for (int i = 0; i < history.length(); i++) {
            JSONObject record = history.optJSONObject(i);
            if (record == null || !vehicle.optString("id").equals(record.optString("car"))) {
                continue;
            }
            if(MileageRules.isReading(record)) continue;
            String category = record.optString("type");
            if (scope != Scope.EXPENSES && !"ТО".equals(category) && !"Ремонт".equals(category)
                    && !"Запчасти".equals(category)) continue;
            Row row = new Row(record, fields.description, fields.service);
            rows.add(row);
            total = total.add(row.cost);
        }
        rows.sort(Comparator.comparingLong((Row row) -> row.time).reversed());
    }

    private String heading(){
        return car+(showMileage?" · "+mileage+" км":"");
    }

    private String line(Row row,DateFormat date){
        return date.format(new Date(row.time))+" · "+row.category
            +(showMileage?" · "+row.mileage+" км":"")+(prices?" · "+amount(row.cost)+" ₽":"");
    }

    // Preview and PDF share exactly the same captured rows and field switches.
    String preview(){
        DateFormat date=DateFormat.getDateInstance(DateFormat.MEDIUM,RUSSIAN);
        StringBuilder text=new StringBuilder("Моё авто · ").append(scope.title).append("\n").append(heading());
        if(scope==Scope.BUYER)text.append("\n\n").append(BUYER_NOTICE);
        if(prices)text.append("\nВсего расходов: ").append(amount(total)).append(" ₽");
        if(rows.isEmpty())text.append("\n\nЗаписей пока нет");
        for(Row row:rows){
            text.append("\n\n").append(line(row,date));
            if(!row.service.isEmpty())text.append("\n").append(row.service);
            if(!row.description.isEmpty())text.append("\n").append(row.description);
        }
        return text.toString();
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
            Intent intent=new Intent(Intent.ACTION_SEND).setType(pdf ? "application/pdf" : "text/csv")
                    .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(android.content.ClipData.newRawUri("Отчёт",uri));
            return intent;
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
            csvRow(writer, "Автомобиль", "Дата", "Категория", showMileage?"Пробег, км":"",
                    prices ? "Стоимость, ₽" : "", "Описание", "Автосервис");
            for (Row row : rows) {
                csvRow(writer, car, date.format(new Date(row.time)), row.category,
                        showMileage?Long.toString(row.mileage):"", prices ? amount(row.cost) : "",
                        row.description, row.service);
            }
            csvRow(writer, car, "", prices ? "Всего" : showMileage?"Текущий пробег":"",
                    showMileage?Long.toString(mileage):"", prices ? amount(total) : "", "", "");
            if(scope==Scope.BUYER)csvRow(writer,BUYER_NOTICE,"","","","","","");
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
        DateFormat date = DateFormat.getDateInstance(DateFormat.MEDIUM, RUSSIAN);
        TextPaint body = new TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        body.setColor(Color.BLACK);
        body.setTextSize(12);
        TextPaint header = new TextPaint(body);
        header.setTextSize(19);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        PdfDocument document = new PdfDocument();
        try (FileOutputStream output = new FileOutputStream(file)) {
            PageWriter writer = new PageWriter(document);
            try {
                writer.write("Моё авто · " + scope.title, header);
                writer.write(heading(), body);
                if(scope==Scope.BUYER)writer.write(BUYER_NOTICE,body);
                if (prices) writer.write("Всего расходов: " + amount(total) + " ₽", body);
                if(rows.isEmpty())writer.write("Записей пока нет",body);
                for (Row row : rows) {
                    writer.write(line(row,date), body);
                    if (!row.service.isEmpty()) writer.write(row.service, body);
                    if (!row.description.isEmpty()) writer.write(row.description, body);
                }
            } finally {
                document.finishPage(writer.page);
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

        PageWriter(PdfDocument document) {
            this.document = document;
            startPage();
        }

        private void startPage() {
            page = document.startPage(new PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, ++number).create());
            y = MARGIN;
        }

        void write(String text, TextPaint paint) {
            StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(),
                            paint, PAGE_WIDTH - MARGIN * 2)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
            for (int line = 0; line < layout.getLineCount(); line++) {
                int top = layout.getLineTop(line);
                int height = layout.getLineBottom(line) - top;
                if (y + height > PAGE_HEIGHT - MARGIN) {
                    document.finishPage(page);
                    startPage();
                }
                android.graphics.Canvas canvas = page.getCanvas();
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

        Row(JSONObject record, boolean showDescription, boolean showService) {
            time = record.optLong("time");
            category = record.optString("type");
            description = showDescription ? record.optString("description") : "";
            service = showService ? record.optString("service") : "";
            mileage = record.optLong("km");
            cost = BigDecimal.valueOf(record.optDouble("cost", 0));
        }
    }
}
