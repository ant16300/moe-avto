package ru.ant16300.moeavto;

import android.Manifest;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import org.json.JSONObject;

final class ReminderEditor {
    private final MainActivity activity;

    ReminderEditor(MainActivity activity) {
        this.activity = activity;
    }

    void render() {
        activity.button("Добавить напоминание", () -> edit(-1));
        activity.button("Настроить замену масла", () -> oil());
        String carId = activity.car().optString("id");
        boolean found = false;
        long now=System.currentTimeMillis();
        ZoneId zone=ZoneId.systemDefault();
        Double daily=ReminderRules.dailyDistance(activity.events,activity.car(),now,zone);
        for (int i = 0; i < activity.notebook.length(); i++) {
            JSONObject note = activity.notebook.optJSONObject(i);
            if (!"reminder".equals(note.optString("kind")) || !carId.equals(note.optString("car"))) continue;
            found = true;
            int index = i;
            String detail = note.optBoolean("completed") ? "Выполнено" : ReminderRules.summary(note);
            if (ReminderRules.active(note) && ReminderRules.isDue(note, activity.car(), System.currentTimeMillis())) {
                detail = "Пора выполнить · " + detail;
            }
            java.time.LocalDate forecast=ReminderRules.estimate(note,activity.car(),daily,now,zone);
            if(forecast!=null)detail+=" · примерно "+forecast.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.uuuu"));
            activity.button(note.optString("title") + "\n" + detail, () -> actions(index));
        }
        if (!found) activity.label("Запланируйте ТО, страховку или сезонную замену шин.", 16);
    }

    private void oil(){
        JSONObject car=activity.car();
        for(int i=0;i<activity.notebook.length();i++){
            JSONObject note=activity.notebook.optJSONObject(i);
            if(ReminderRules.active(note)&&car.optString("id").equals(note.optString("car"))
                    &&"Замена масла".equalsIgnoreCase(note.optString("title").trim())){
                edit(i);return;
            }
        }
        LinearLayout form=activity.fields();
        EditText last=integer(form,"Пробег последней замены, км");
        last.setText(Long.toString(car.optLong("km")));
        EditText interval=integer(form,"Интервал замены, км");
        AlertDialog dialog=activity.editor("Замена масла",form);
        dialog.setOnShowListener(ignored->dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            long at,step;
            try{
                at=Long.parseLong(last.getText().toString().trim());
                if(at<0||at>car.optLong("km"))throw new NumberFormatException();
            }catch(NumberFormatException e){last.setError("Проверьте пробег последней замены");return;}
            try{
                step=Long.parseLong(interval.getText().toString().trim());
                if(step<=0||step>1_000_000_000L||at>Long.MAX_VALUE-step)throw new NumberFormatException();
            }catch(NumberFormatException e){interval.setError("Укажите положительный интервал");return;}
            if(activity.persist(()->activity.notebook.put(new JSONObject().put("kind","reminder")
                    .put("id",UUID.randomUUID().toString()).put("car",car.optString("id"))
                    .put("title","Замена масла").put("km",at+step).put("repeatKm",step)))){
                dialog.dismiss();activity.reminders();
                ReminderPermissions.afterSave(activity, false);
            }
        }));dialog.show();
    }

    void actions(int index) {
        JSONObject note = activity.notebook.optJSONObject(index);
        String[] items = note.optBoolean("completed")
                ? new String[]{"Редактировать", "Удалить"}
                : new String[]{"Редактировать", "Удалить", "Отметить выполненным"};
        new AlertDialog.Builder(activity).setTitle(note.optString("title")).setItems(items, (dialog, action) -> {
            if (action == 0) {
                edit(index);
            } else if (action == 1) {
                new AlertDialog.Builder(activity).setTitle("Удалить напоминание?")
                        .setNegativeButton("Отмена", null)
                        .setPositiveButton("Удалить", (confirm, which) -> {
                            if (activity.persist(() -> activity.notebook.remove(index))) activity.reminders();
                        }).show();
            } else {
                if (activity.persist(() -> activity.notebook.put(index,
                        ReminderRules.complete(note, activity.car(), System.currentTimeMillis())))) {
                    activity.reminders();
                }
            }
        }).show();
    }

    private void edit(int index) {
        JSONObject old = activity.notebook.optJSONObject(index);
        LinearLayout form = activity.fields();
        EditText title = activity.field(form, "Название", false);
        EditText date = activity.field(form, "Дата и время, ДД.ММ.ГГГГ ЧЧ:ММ", false);
        android.widget.Button chooseDate = new android.widget.Button(activity);
        chooseDate.setAllCaps(false);
        chooseDate.setText("Выбрать дату и время");
        chooseDate.setMinHeight(activity.dp(48));
        chooseDate.setOnClickListener(v -> chooseDateTime(date));
        form.addView(chooseDate);
        EditText km = integer(form, "Пробег, км");
        EditText hours = integer(form, "Моточасы");
        EditText days = integer(form, "Повторять через дней");
        EditText everyKm = integer(form, "Повторять через км");
        EditText everyHours = integer(form, "Повторять через моточасов");
        ZoneId zone = ZoneId.systemDefault();
        if (old != null) {
            title.setText(old.optString("title"));
            if (old.has("date")) date.setText(Instant.ofEpochMilli(old.optLong("date")).atZone(zone)
                    .format(ReminderRules.DATE));
            km.setText(old.optString("km"));
            hours.setText(old.optString("hours"));
            days.setText(old.optString("repeatDays"));
            everyKm.setText(old.optString("repeatKm"));
            everyHours.setText(old.optString("repeatHours"));
        }
        AlertDialog dialog = activity.editor(index < 0 ? "Новое напоминание" : "Напоминание", form);
        dialog.setOnShowListener(ignored -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = title.getText().toString().trim();
                    if (name.isEmpty()) {
                        title.setError("Укажите название");
                        return;
                    }
                    long due = -1;
                    if (date.length() > 0) {
                        try {
                            LocalDateTime value = LocalDateTime.parse(date.getText().toString(), ReminderRules.DATE);
                            if (value.getYear() < 2000 || value.getYear() > 9999) {
                                throw new java.time.DateTimeException("Invalid year");
                            }
                            due = value.atZone(zone).toInstant().toEpochMilli();
                        } catch (java.time.DateTimeException error) {
                            date.setError("Проверьте дату и время");
                            return;
                        }
                    }
                    long[] values = new long[5];
                    EditText[] fields = {km, hours, days, everyKm, everyHours};
                    for (int i = 0; i < fields.length; i++) {
                        try {
                            String raw = fields[i].getText().toString().trim();
                            values[i] = raw.isEmpty() ? -1 : Long.parseLong(raw);
                            if (!raw.isEmpty() && (values[i] < (i < 2 ? 0 : 1)
                                    || values[i] > (i == 2 ? 36500 : 1_000_000_000L))) {
                                throw new NumberFormatException();
                            }
                        } catch (NumberFormatException error) {
                            fields[i].setError("Проверьте число");
                            return;
                        }
                    }
                    if (due < 0 && values[0] < 0 && values[1] < 0) {
                        date.setError("Задайте дату, пробег или моточасы");
                        return;
                    }
                    long[] thresholds = {due, values[0], values[1]};
                    for (int i = 0; i < thresholds.length; i++) {
                        if (thresholds[i] < 0 && values[i + 2] > 0) {
                            fields[i + 2].setError("Сначала укажите соответствующий срок");
                            return;
                        }
                    }
                    if (activity.persist(() -> {
                        JSONObject note = new JSONObject().put("kind", "reminder")
                                .put("id", old == null ? UUID.randomUUID().toString() : old.optString("id"))
                                .put("car", activity.car().optString("id")).put("title", name);
                        String[] keys = {"date", "km", "hours", "repeatDays", "repeatKm", "repeatHours"};
                        for (int i = 0; i < keys.length; i++) {
                            long value = i < 3 ? thresholds[i] : values[i - 1];
                            if (value >= 0) note.put(keys[i], value);
                        }
                        if (index < 0) activity.notebook.put(note);
                        else activity.notebook.put(index, note);
                    })) {
                        dialog.dismiss();
                        activity.reminders();
                        ReminderPermissions.afterSave(activity, thresholds[0] >= 0);
                    }
                }));
        dialog.show();
    }

    private void chooseDateTime(EditText dateField) {
        LocalDateTime initial;
        try {
            initial = LocalDateTime.parse(dateField.getText().toString().trim(), ReminderRules.DATE);
        } catch (java.time.DateTimeException invalid) {
            initial = LocalDateTime.now().withSecond(0).withNano(0);
        }
        final LocalDateTime selected = initial;
        new android.app.DatePickerDialog(activity, (picker, year, month, day) ->
                new android.app.TimePickerDialog(activity, (time, hour, minute) ->
                        dateField.setText(LocalDateTime.of(year, month + 1, day, hour, minute).format(ReminderRules.DATE)),
                        selected.getHour(), selected.getMinute(), true).show(),
                selected.getYear(), selected.getMonthValue() - 1, selected.getDayOfMonth()).show();
    }

    private EditText integer(LinearLayout form, String hint) {
        EditText edit = activity.field(form, hint, true);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        return edit;
    }
}
