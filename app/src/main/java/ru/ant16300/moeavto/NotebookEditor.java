package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import org.json.JSONObject;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

final class NotebookEditor {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);

    enum Section {
        PLANS("plan", "Предстоящие работы", "Запланировать работу", new String[]{"Дата работ", "Пробег, км", "Смета, ₽", "Запчасти и примечания"}),
        PARTS("part", "Запчасти", "Добавить запчасть", new String[]{"Производитель", "Артикул",
                "Цена, ₽", "Дата установки", "Пробег установки, км", "Ресурс, км", "Гарантия до"}),
        TIRES("tires", "Шины", "Добавить комплект", new String[]{"Сезон", "Размер", "Производитель",
                "Пробег комплекта, км", "Дата установки", "Глубина протектора, мм", "Место хранения"}),
        DOCUMENTS("document", "Документы", "Добавить документ", new String[]{"Номер",
                "Действует до", "Кем выдан", "Примечание"}),
        CONTACTS("contact", "Контакты", "Добавить контакт", new String[]{"Организация", "Телефон", "Адрес", "Примечание"});

        final String key;
        final String title;
        final String add;
        final String[] fields;

        Section(String key, String title, String add, String[] fields) {
            this.key = key;
            this.title = title;
            this.add = add;
            this.fields = fields;
        }
    }

    private final MainActivity activity;
    private final Section section;

    NotebookEditor(MainActivity activity, Section section) {
        this.activity = activity;
        this.section = section;
    }

    void render() {
        activity.button(section.add, () -> edit(-1));
        List<Integer> rows = new ArrayList<>();
        for (int i = 0; i < activity.notebook.length(); i++) {
            JSONObject note = activity.notebook.optJSONObject(i);
            if (section.key.equals(note.optString("kind"))
                    && activity.car().optString("id").equals(note.optString("car"))) {
                rows.add(i);
            }
        }
        Collections.reverse(rows);
        if (section == Section.PARTS) {
            rows.sort(java.util.Comparator.comparing(i ->
                    !activity.notebook.optJSONObject(i).optBoolean("shopping")));
        }
        if (rows.isEmpty()) activity.label("Записей пока нет", 17);
        for (int index : rows) {
            JSONObject note = activity.notebook.optJSONObject(index);
            activity.button(description(note), () -> actions(index));
        }
    }

    private String description(JSONObject note) {
        StringBuilder text = new StringBuilder(note.optString("title"));
        if (section == Section.PARTS && note.optBoolean("shopping")) text.append("\nК покупке");
        if (section == Section.PLANS) text.append("\nЗапланировано · не включено в расходы");
        for (int i = 0; i < section.fields.length; i++) {
            String value = note.optString("field" + i);
            if (!value.isEmpty()) text.append("\n").append(section.fields[i]).append(" · ").append(value);
        }
        if (section == Section.PARTS && note.has("field4") && note.has("field5")
                && !note.optBoolean("shopping")) {
            long travelled = Math.max(0, activity.car().optLong("km") - note.optLong("field4"));
            long left = note.optLong("field5") - travelled;
            text.append("\n").append(left > 0 ? "Осталось " + left + " км" : "Ресурс исчерпан");
        }
        if (section == Section.DOCUMENTS || (section == Section.PARTS && !note.optBoolean("shopping"))) {
            boolean warranty = section == Section.PARTS;
            String expiry = expiryStatus(note.optString(warranty ? "field6" : "field1"),
                    LocalDate.now(), warranty);
            if (!expiry.isEmpty()) text.append("\n").append(expiry);
        }
        if (RecordReminder.from(note, java.time.ZoneId.systemDefault()) != null) text.append("\nНапоминание включено");
        if (note.has(PhotoSupport.KEY)) text.append("\nЕсть фото");
        return text.toString();
    }

    void actions(int index) {
        JSONObject note = activity.notebook.optJSONObject(index);
        boolean photos = section != Section.CONTACTS && section != Section.PLANS;
        List<String> options = new ArrayList<>(java.util.Arrays.asList("Редактировать", "Удалить"));
        if (section == Section.PLANS) options.add("Записать выполнение");
        if (photos) {
            options.add(note.has(PhotoSupport.KEY) ? "Заменить фото" : "Добавить фото");
            if (note.has(PhotoSupport.KEY)) {
                options.add("Посмотреть фото");
                options.add("Удалить фото");
            }
        }
        new AlertDialog.Builder(activity).setTitle(note.optString("title"))
                .setItems(options.toArray(new String[0]), (dialog, action) -> {
                    if (action == 0) edit(index);
                    else if (action == 1) delete(index);
                    else if (action == 2 && section == Section.PLANS) activity.completePlannedWork(note);
                    else if (action == 2) activity.pickPhoto("note", note.optString("id"));
                    else if (action == 3) PhotoSupport.preview(activity, note);
                    else if (activity.persist(() -> note.remove(PhotoSupport.KEY))) activity.notebook(section);
                }).show();
    }

    private void delete(int index) {
        new AlertDialog.Builder(activity).setTitle("Удалить запись?").setNegativeButton("Отмена", null)
                .setPositiveButton("Удалить", (dialog, which) -> {
                    if (activity.persist(() -> activity.notebook.remove(index))) activity.notebook(section);
                }).show();
    }

    private void edit(int index) {
        edit(index, null);
    }

    void edit(int index, PhotoRecognition.Result recognized) {
        JSONObject old = activity.notebook.optJSONObject(index);
        LinearLayout form = activity.fields();
        String hint = section == Section.DOCUMENTS ? "Документ (СТС, ПТС, ОСАГО, права)"
                : section == Section.CONTACTS ? "Автосервис или страховая" : "Название";
        EditText title = activity.field(form, hint, false);
        if (old != null) title.setText(old.optString("title"));
        CheckBox shopping = new CheckBox(activity);
        if (section == Section.PARTS) {
            shopping.setText("В список покупок");
            shopping.setChecked(old != null && old.optBoolean("shopping"));
            form.addView(shopping);
        }
        EditText[] fields = new EditText[section.fields.length];
        for (int i = 0; i < fields.length; i++) {
            String field = section.fields[i];
            boolean date = isDate(field);
            fields[i] = activity.field(form, date ? field + ", ДД.ММ.ГГГГ" : field, isNumeric(field));
            if (field.equals("Телефон")) fields[i].setInputType(InputType.TYPE_CLASS_PHONE);
            if (old != null) fields[i].setText(old.optString("field" + i));
        }
        boolean notifySupported = RecordReminder.supported(section.key);
        CheckBox notify = new CheckBox(activity);
        notify.setText("Напомнить о сроке");
        notify.setChecked(old != null && old.optBoolean("notifyRecord"));
        EditText lead = activity.field(form, "За сколько дней (0–365)", true);
        lead.setInputType(InputType.TYPE_CLASS_NUMBER);
        lead.setText(old == null ? "7" : old.optString("notifyLeadDays", "7"));
        if (notifySupported) {
            form.addView(notify);
            lead.setEnabled(notify.isChecked());
            notify.setOnCheckedChangeListener((button, checked) -> lead.setEnabled(checked));
        } else {
            lead.setVisibility(android.view.View.GONE);
        }
        if (recognized != null && section == Section.DOCUMENTS) {
            title.setText(recognized.documentTitle);
            fields[0].setText(recognized.documentNumber);
            fields[1].setText(recognized.documentEnd);
            fields[3].setSingleLine(false);
            fields[3].setMaxLines(8);
            fields[3].setText(recognized.text);
        }
        AlertDialog dialog = activity.editor(index < 0 ? section.add : "Редактировать запись", form);
        if (section == Section.DOCUMENTS) {
            dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        }
        dialog.setOnShowListener(ignored -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String name = title.getText().toString().trim();
                    if (name.isEmpty()) {
                        title.setError("Укажите название");
                        return;
                    }
                    String[] values = new String[fields.length];
                    for (int i = 0; i < fields.length; i++) {
                        String field = section.fields[i];
                        String value = fields[i].getText().toString().trim();
                        if (!value.isEmpty() && isDate(field)) {
                            try {
                                value = LocalDate.parse(value, DATE).format(DATE);
                            } catch (java.time.DateTimeException error) {
                                fields[i].setError("Проверьте дату");
                                return;
                            }
                        } else if (!value.isEmpty() && isNumeric(field)) {
                            String decimal = value.replace(',', '.');
                            if (!decimal.matches("[0-9]{1,14}(\\.[0-9]{1,3})?")
                                    || (field.endsWith("км") && decimal.contains("."))) {
                                fields[i].setError("Проверьте число");
                                return;
                            }
                            value = decimal;
                        }
                        values[i] = value;
                    }
                    int days = 0;
                    if (notifySupported && notify.isChecked()) {
                        try {
                            days = Integer.parseInt(lead.getText().toString().trim());
                            if (days < 0 || days > 365) throw new NumberFormatException();
                        } catch (NumberFormatException invalid) {
                            lead.setError("Укажите число от 0 до 365");
                            return;
                        }
                        int dateIndex = section == Section.PLANS ? 0 : section == Section.DOCUMENTS ? 1 : 6;
                        boolean kmOnly = section == Section.PLANS && !values[1].isEmpty();
                        if (values[dateIndex].isEmpty() && !kmOnly) {
                            fields[dateIndex].setError("Укажите срок для напоминания");
                            return;
                        }
                        if (!values[dateIndex].isEmpty() && LocalDate.parse(values[dateIndex], DATE).getYear() < 2000) {
                            fields[dateIndex].setError("Проверьте год");
                            return;
                        }
                        if (section == Section.PARTS && shopping.isChecked()) {
                            notify.setError("Гарантия доступна для установленных запчастей");
                            return;
                        }
                    }
                    final int leadDays = days;
                    if (activity.persist(() -> {
                        JSONObject note = old == null ? new JSONObject() : new JSONObject(old.toString());
                        note.put("kind", section.key).put("title", name)
                                .put("car", activity.car().optString("id"));
                        if (old == null) note.put("id", UUID.randomUUID().toString());
                        if (recognized != null) note.put(PhotoSupport.KEY, recognized.image);
                        if (section == Section.PARTS) note.put("shopping", shopping.isChecked());
                        if (notifySupported && notify.isChecked()) {
                            note.put("notifyRecord", true).put("notifyLeadDays", leadDays);
                        } else {
                            note.remove("notifyRecord");
                            note.remove("notifyLeadDays");
                        }
                        for (int i = 0; i < values.length; i++) {
                            String key = "field" + i;
                            if (values[i].isEmpty()) note.remove(key);
                            else note.put(key, values[i]);
                        }
                        if (old == null) activity.notebook.put(note);
                        else activity.notebook.put(index, note);
                    })) {
                        dialog.dismiss();
                        activity.notebook(section);
                        if (notifySupported && notify.isChecked() && android.os.Build.VERSION.SDK_INT >= 33
                                && activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 23);
                        }
                    }
                }));
        dialog.show();
    }

    // Calendar days, not elapsed 24-hour periods; no expiry inferred from missing data.
    static String expiryStatus(String value, LocalDate today, boolean warranty) {
        if (value == null || value.trim().isEmpty()) return "";
        final LocalDate expiry;
        try {
            expiry = LocalDate.parse(value.trim(), DATE);
        } catch (java.time.DateTimeException invalid) {
            return warranty ? "Проверьте дату гарантии" : "Проверьте срок действия";
        }
        long days = java.time.temporal.ChronoUnit.DAYS.between(today, expiry);
        if (days < 0) return warranty ? "Гарантия истекла" : "Срок действия истёк";
        if (days == 0) return warranty ? "Гарантия заканчивается сегодня" : "Срок действия заканчивается сегодня";
        return (warranty ? "До окончания гарантии: " : "До окончания срока: ") + days + " дн.";
    }

    private static boolean isDate(String field) {
        return field.startsWith("Дата") || field.endsWith(" до");
    }

    private static boolean isNumeric(String field) {
        return field.endsWith("км") || field.endsWith("мм") || field.endsWith("₽");
    }
}
