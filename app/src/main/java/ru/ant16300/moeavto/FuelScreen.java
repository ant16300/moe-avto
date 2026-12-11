package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.widget.LinearLayout;
import android.widget.ProgressBar;

import org.json.JSONObject;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class FuelScreen {
    private final MainActivity activity;
    private final String fuel;

    FuelScreen(MainActivity activity, String fuel) {
        this.activity = activity;
        this.fuel = fuel;
    }

    void render() {
        activity.label("Топливо и зарядка", 30);
        activity.button(fuel, () -> new AlertDialog.Builder(activity).setTitle("Вид топлива")
                .setItems(FuelStatistics.FUELS, (dialog, index) -> activity.fuel(FuelStatistics.FUELS[index]))
                .show());
        boolean electric = "Электричество".equals(fuel);
        String unit = electric ? "кВт·ч" : "л";
        JSONObject vehicle = activity.car();
        String id = vehicle.optString("id");
        FuelStatistics.Result result = FuelStatistics.recent(activity.events, id).get(fuel);
        if (result != null) {
            LinearLayout metrics = activity.card();
            activity.text(metrics, activity.number(result.quantityPer100Km) + " " + unit + "/100 км",
                    23, activity.foregroundColor(), true);
            activity.text(metrics, activity.number(result.costPerKm) + " ₽/км · циклов: " + result.count + " из 3",
                    16, activity.secondaryColor(), false);
        } else {
            activity.label("Для среднего расхода нужны две полные заправки или зарядки одного вида.", 16);
        }

        List<FuelStatistics.Cycle> cycles=FuelStatistics.cycles(activity.events,id).get(fuel);
        if(cycles!=null && !cycles.isEmpty()){
            LinearLayout trend=activity.card();
            activity.text(trend,"Динамика расхода, "+unit+"/100 км",20,activity.foregroundColor(),true);
            int first=Math.max(0,cycles.size()-8);
            BigDecimal max=BigDecimal.ZERO;
            for(int i=first;i<cycles.size();i++)max=max.max(cycles.get(i).rate());
            for(int i=first;i<cycles.size();i++){
                FuelStatistics.Cycle cycle=cycles.get(i);
                activity.text(trend,activity.number(cycle.endKm)+" км · "+activity.number(cycle.rate()),15,activity.foregroundColor(),false);
                ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                if(max.signum()>0)bar.setProgress(cycle.rate().scaleByPowerOfTen(2).divide(max,0,RoundingMode.HALF_UP).intValue());
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(activity.accentColor()));
                bar.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                trend.addView(bar);
            }
            Integer change=FuelStatistics.changePercent(cycles);
            if(change!=null && change>=15)activity.text(trend,"Расход вырос на "+change+"%: сравнение последних трёх циклов с предыдущими тремя. Условия поездок могут различаться.",14,activity.secondaryColor(),false);
        }

        List<Fill> fills = new ArrayList<>();
        for (int i = 0; i < activity.events.length(); i++) {
            JSONObject record = activity.events.optJSONObject(i);
            if (!id.equals(record.optString("car")) || !"Заправка".equals(record.optString("type"))
                    || !fuel.equals(record.optString("fuel"))) continue;
            try {
                BigDecimal quantity = new BigDecimal(record.optString("quantity"));
                BigDecimal cost = new BigDecimal(record.optString("cost"));
                if (quantity.signum() > 0 && cost.signum() >= 0) {
                    fills.add(new Fill(record, cost.divide(quantity, 2, RoundingMode.HALF_UP)));
                }
            } catch (NumberFormatException ignored) {
                // Older journal records can have a cost without measured volume.
            }
        }
        fills.sort(Comparator.comparingLong((Fill fill) -> fill.record.optLong("time")).reversed());
        if (fills.isEmpty()) {
            activity.label("Цен пока нет", 17);
            return;
        }

        DateFormat dates = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.forLanguageTag("ru"));
        LinearLayout graph = activity.card();
        activity.text(graph, "Последние цены, ₽/" + unit, 20, activity.foregroundColor(), true);
        int period = Math.min(8, fills.size());
        BigDecimal largest = BigDecimal.ZERO;
        for (int i = 0; i < period; i++) largest = largest.max(fills.get(i).price);
        for (int i = period - 1; i >= 0; i--) {
            Fill fill = fills.get(i);
            activity.text(graph, dates.format(new Date(fill.record.optLong("time"))) + " · "
                    + activity.number(fill.price), 15, activity.foregroundColor(), false);
            ProgressBar bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(100);
            if (largest.signum() > 0) {
                bar.setProgress(fill.price.scaleByPowerOfTen(2).divide(largest, 0, RoundingMode.HALF_UP).intValue());
            }
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(activity.accentColor()));
            bar.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            graph.addView(bar);
        }
        activity.label("История цен", 21);
        for (Fill fill : fills) {
            JSONObject record = fill.record;
            LinearLayout row = activity.card();
            activity.text(row, dates.format(new Date(record.optLong("time"))) + " · "
                    + activity.number(fill.price) + " ₽/" + unit, 17, activity.foregroundColor(), true);
            activity.text(row, record.optString("quantity") + " " + unit + " · "
                    + activity.number(record.optDouble("cost")) + " ₽", 15, activity.secondaryColor(), false);
        }
    }

    private static final class Fill {
        final JSONObject record;
        final BigDecimal price;

        Fill(JSONObject record, BigDecimal price) {
            this.record = record;
            this.price = price;
        }
    }
}
