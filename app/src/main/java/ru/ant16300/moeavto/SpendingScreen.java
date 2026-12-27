package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.json.JSONObject;

final class SpendingScreen {
    private static final Locale RUSSIAN = Locale.forLanguageTag("ru");
    private final MainActivity activity;
    private final boolean yearly;
    private final YearMonth period;

    SpendingScreen(MainActivity activity, boolean yearly, YearMonth period) {
        this.activity = activity;
        this.yearly = yearly;
        this.period = period;
    }

    void render() {
        LocalDate start = yearly ? period.atDay(1).withDayOfYear(1) : period.atDay(1);
        LocalDate end = yearly ? start.plusYears(1) : start.plusMonths(1);
        LocalDate lastStart = yearly ? start.minusYears(1) : start.minusMonths(1);
        activity.label("Расходы", 28);
        String title = yearly ? Integer.toString(period.getYear())
                : period.format(DateTimeFormatter.ofPattern("LLLL yyyy", RUSSIAN));
        activity.label(title.substring(0,1).toUpperCase(RUSSIAN)+title.substring(1),19);
        LinearLayout controls=new LinearLayout(activity);
        activity.root.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        activity.dashboardShortcut(controls,yearly?"По годам":"По месяцам",this::choosePeriod,false,0);
        activity.dashboardShortcut(controls,"Предыдущий период",()->shift(-1),false,0);
        activity.fitDashboardShortcuts(controls);
        if (start.isBefore(yearly ? LocalDate.now().withDayOfYear(1) : LocalDate.now().withDayOfMonth(1))) {
            activity.button("Следующий период", () -> shift(1));
        }

        Summary recent = new Summary();
        Summary previous = new Summary();
        BigDecimal lifetime = BigDecimal.ZERO;
        long firstRecordedKm=Long.MAX_VALUE,lastRecordedKm=Long.MIN_VALUE;
        String id = activity.car().optString("id");
        for (int i = 0; i < activity.events.length(); i++) {
            JSONObject record = activity.events.optJSONObject(i);
            if (!id.equals(record.optString("car"))) continue;
            BigDecimal cost = BigDecimal.valueOf(record.optDouble("cost", 0));
            lifetime = lifetime.add(cost);
            long mileage=record.optLong("km",-1);
            if(mileage>=0){firstRecordedKm=Math.min(firstRecordedKm,mileage);lastRecordedKm=Math.max(lastRecordedKm,mileage);}
            LocalDate date = Instant.ofEpochMilli(record.optLong("time"))
                    .atZone(ZoneId.systemDefault()).toLocalDate();
            if (!date.isBefore(start) && date.isBefore(end)) recent.add(record, cost);
            else if (!date.isBefore(lastStart) && date.isBefore(start)) previous.add(record, cost);
        }

        LinearLayout totals = activity.card();
        activity.text(totals, "За период", 14, activity.secondaryColor(), false);
        activity.text(totals, rubles(recent.total), 30, activity.foregroundColor(), true);
        if (recent.maxKm > recent.minKm) {
            BigDecimal perKm=recent.total.divide(BigDecimal.valueOf(recent.maxKm-recent.minKm),
                    2,RoundingMode.HALF_UP);
            activity.text(totals,"По пробегу между записями периода · "+rubles(perKm)+"/км",
                    13,activity.secondaryColor(),false);
        }
        renderTrend(trend(activity.events,id,yearly,period,ZoneId.systemDefault()));
        if (recent.categories.isEmpty()) {
            activity.label("В этом периоде расходов нет", 17);
        } else {
            List<Map.Entry<String, BigDecimal>> rows = new ArrayList<>(recent.categories.entrySet());
            rows.sort(Map.Entry.comparingByValue(Comparator.reverseOrder()));
            LinearLayout chart = activity.card();
            activity.text(chart, "По категориям", 20, activity.foregroundColor(), true);
            for (Map.Entry<String, BigDecimal> row : rows) {
                activity.text(chart, row.getKey() + " · " + rubles(row.getValue()), 15,
                        activity.foregroundColor(), false);
                android.widget.ProgressBar bar = new android.widget.ProgressBar(activity, null,
                        android.R.attr.progressBarStyleHorizontal);
                bar.setMax(100);
                bar.setProgressTintList(android.content.res.ColorStateList.valueOf(activity.accentColor()));
                BigDecimal ratio = recent.total.signum() == 0 ? BigDecimal.ZERO
                        : row.getValue().scaleByPowerOfTen(2).divide(recent.total, 0, RoundingMode.HALF_UP);
                bar.setProgress(ratio.intValue());
                bar.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                chart.addView(bar);
            }
        }
        LinearLayout detail=activity.card();
        activity.text(detail,"Подробнее",19,activity.foregroundColor(),true);
        activity.text(detail,"За предыдущий период · "+rubles(previous.total),14,activity.secondaryColor(),false);
        if(recent.count>0)
            activity.text(detail,"Изменение · "+rubles(recent.total.subtract(previous.total)),14,activity.secondaryColor(),false);
        activity.text(detail,"За всё время · "+rubles(lifetime),14,activity.secondaryColor(),false);
        if(lastRecordedKm>firstRecordedKm) {
            BigDecimal lifetimeRate=lifetime.divide(BigDecimal.valueOf(lastRecordedKm-firstRecordedKm),2,RoundingMode.HALF_UP);
            activity.text(detail,"По всему пробегу между записями · "+rubles(lifetimeRate)+"/км",14,activity.secondaryColor(),false);
        }
        activity.text(detail,"Учитываются только внесённые расходы; стоимость покупки и амортизация автоматически не рассчитываются.",13,activity.secondaryColor(),false);
        activity.button("Калькулятор поездки", this::trip);
    }

    /** Six consecutive calendar periods ending at the selected period, not today. */
    static BigDecimal[] trend(org.json.JSONArray records,String carId,boolean yearly,YearMonth period,ZoneId zone) {
        BigDecimal[] totals = new BigDecimal[6];
        java.util.Arrays.fill(totals,BigDecimal.ZERO);
        YearMonth first=yearly?period.minusYears(5):period.minusMonths(5);
        for(int i=0;i<records.length();i++) {
            JSONObject record=records.optJSONObject(i);
            if(record==null||!carId.equals(record.optString("car"))||!record.has("time"))continue;
            YearMonth month=YearMonth.from(Instant.ofEpochMilli(record.optLong("time")).atZone(zone));
            long offset=yearly?(long)month.getYear()-first.getYear()
                    :java.time.temporal.ChronoUnit.MONTHS.between(first,month);
            if(offset>=0&&offset<totals.length)
                totals[(int)offset]=totals[(int)offset].add(BigDecimal.valueOf(record.optDouble("cost",0)));
        }
        return totals;
    }

    private void renderTrend(BigDecimal[] totals) {
        LinearLayout graph=activity.card();
        activity.text(graph,yearly?"Расходы за 6 лет":"Расходы за 6 месяцев",19,activity.foregroundColor(),true);
        BigDecimal max=BigDecimal.ZERO;
        for(BigDecimal total:totals)max=max.max(total);
        if(max.signum()==0) {
            activity.text(graph,"За эти периоды нет внесённых расходов",14,activity.secondaryColor(),false);
            return;
        }
        boolean list=activity.getResources().getConfiguration().fontScale>1.2f
                || activity.getResources().getConfiguration().screenWidthDp<360;
        LinearLayout bars=new LinearLayout(activity);
        bars.setOrientation(LinearLayout.HORIZONTAL);
        if(!list)graph.addView(bars,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<totals.length;i++){
            YearMonth point=yearly?period.minusYears(5-i):period.minusMonths(5-i);
            String label=yearly?Integer.toString(point.getYear()):point.format(DateTimeFormatter.ofPattern("LLL",RUSSIAN));
            String fullLabel=yearly?label:point.format(DateTimeFormatter.ofPattern("LLLL yyyy",RUSSIAN));
            String amount=rubles(totals[i]);
            if(list) {
                activity.text(graph,fullLabel+" · "+amount,14,activity.foregroundColor(),false);
                continue;
            }
            LinearLayout column=new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            column.setContentDescription(fullLabel+": "+amount);
            column.setOnClickListener(v->android.widget.Toast.makeText(activity,fullLabel+" · "+amount,android.widget.Toast.LENGTH_SHORT).show());
            column.setFocusable(true);
            android.widget.FrameLayout barSlot=new android.widget.FrameLayout(activity);
            column.addView(barSlot,new LinearLayout.LayoutParams(-1,activity.dp(100)));
            int height=totals[i].signum()==0?2:Math.max(3,totals[i].multiply(BigDecimal.valueOf(92))
                    .divide(max,0,RoundingMode.HALF_UP).intValue());
            android.view.View bar=new android.view.View(activity);
            android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
            shape.setColor(i==5?activity.accentColor():android.graphics.Color.argb(120,
                    android.graphics.Color.red(activity.accentColor()),android.graphics.Color.green(activity.accentColor()),
                    android.graphics.Color.blue(activity.accentColor())));
            shape.setCornerRadius(activity.dp(5));
            bar.setBackground(shape);
            android.widget.FrameLayout.LayoutParams params=new android.widget.FrameLayout.LayoutParams(
                    activity.dp(20),activity.dp(height),android.view.Gravity.BOTTOM|android.view.Gravity.CENTER_HORIZONTAL);
            barSlot.addView(bar,params);
            TextView caption=activity.text(column,label,11,activity.secondaryColor(),false);
            caption.setGravity(android.view.Gravity.CENTER);
            caption.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            bars.addView(column,new LinearLayout.LayoutParams(0,-2,1));
        }
        if(!list)activity.text(graph,"Нажмите на столбец, чтобы увидеть сумму",12,activity.secondaryColor(),false);
    }

    private void choosePeriod() {
        new AlertDialog.Builder(activity).setTitle("Период")
                .setItems(new String[]{"По месяцам", "По годам"}, (dialog, index) ->
                        activity.spending(index == 1, period)).show();
    }

    private void shift(int amount) {
        activity.spending(yearly, yearly ? period.plusYears(amount) : period.plusMonths(amount));
    }

    private void trip() {
        LinearLayout fields = activity.fields();
        EditText distance = activity.field(fields, "Расстояние, км", true);
        EditText consumption = activity.field(fields, "Расход, л или кВт·ч на 100 км", true);
        EditText price = activity.field(fields, "Цена литра или кВт·ч, ₽", true);
        TextView result = new TextView(activity);
        fields.addView(result);
        AlertDialog dialog = activity.editor("Калькулятор поездки", fields);
        dialog.setOnShowListener(ignored -> {
            android.widget.Button calculate = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
            calculate.setText("Рассчитать");
            calculate.setOnClickListener(v -> {
                EditText[] inputs = {distance, consumption, price};
                BigDecimal[] values = new BigDecimal[inputs.length];
                for (int i = 0; i < inputs.length; i++) {
                    try {
                        values[i] = activity.asDecimal(inputs[i]);
                    } catch (NumberFormatException error) {
                        inputs[i].setError("Введите число");
                        result.setText("");
                        return;
                    }
                }
                result.setText("Стоимость топлива или зарядки · "
                        + rubles(values[0].multiply(values[1]).multiply(values[2]).scaleByPowerOfTen(-2)));
            });
        });
        dialog.show();
    }

    private String rubles(BigDecimal cost) {
        NumberFormat number = NumberFormat.getNumberInstance(RUSSIAN);
        number.setMaximumFractionDigits(2);
        return number.format(cost) + " ₽";
    }

    private static final class Summary {
        BigDecimal total = BigDecimal.ZERO;
        long minKm = Long.MAX_VALUE;
        long maxKm = Long.MIN_VALUE;
        int count;
        final Map<String, BigDecimal> categories = new LinkedHashMap<>();

        void add(JSONObject record, BigDecimal cost) {
            total = total.add(cost);
            if(!MileageRules.isReading(record)) categories.merge(record.optString("type"), cost, BigDecimal::add);
            minKm = Math.min(minKm, record.optLong("km"));
            maxKm = Math.max(maxKm, record.optLong("km"));
            count++;
        }
    }
}
