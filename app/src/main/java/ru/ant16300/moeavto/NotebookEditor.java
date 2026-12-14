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
        LocalDate expiry = ExpiryRules.expiry(note);
        if (expiry != null) {
            if (expiry.isBefore(LocalDate.now())) text.append("\nСрок истёк");
            if (ExpiryRules.enabled(note)) text.append("\nНапоминание · за ")
                    .append(note.optInt("expiryLead")).append(" дн.");
        }
        if (note.has(PhotoSupport.KEY)) text.append("\nЕсть фото");
        return text.toString();
    }

    void actions(int index) {
        JSONObject note = activity.notebook.optJSONObject(index);
        boolean photos = section != Section.CONTACTS;
        List<String> options = new ArrayList<>(java.util.Arrays.asList("Редактировать", "Удалить"));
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
        String hint = section == Section.DOCUMENTS ? "Документ (ОСАГО, КАСКО, диагностическая карта, СТС, ПТС)"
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
        if (recognized != null && section == Section.DOCUMENTS) {
            title.setText(recognized.documentTitle);
            fields[0].setText(recognized.documentNumber);
            fields[1].setText(recognized.documentEnd);
            fields[3].setSingleLine(false);
            fields[3].setMaxLines(8);
            fields[3].setText(recognized.text);
        }
        final boolean hasExpiry = section == Section.DOCUMENTS || section == Section.PARTS;
        final android.widget.Spinner reminder = new android.widget.Spinner(activity);
        final int[] leads = {-1, 0, 3, 7, 14, 30};
        if (hasExpiry) {
            activity.text(form,"Напоминание об окончании срока",14,activity.secondaryColor(),false);
            reminder.setAdapter(new android.widget.ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Не напоминать","В день окончания","За 3 дня","За 7 дней","За 14 дней","За 30 дней"}));
            int selected = old == null ? -1 : old.optInt("expiryLead",-1);
            for (int j=0;j<leads.length;j++) if(leads[j]==selected) reminder.setSelection(j);
            form.addView(reminder);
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
                    int lead = hasExpiry ? leads[reminder.getSelectedItemPosition()] : -1;
                    int expiryIndex = section == Section.PARTS ? 6 : 1;
                    if (lead >= 0 && values[expiryIndex].isEmpty()) {
                        fields[expiryIndex].setError("Укажите дату окончания срока");
                        return;
                    }
                    if (activity.persist(() -> {
                        JSONObject note = old == null ? new JSONObject() : new JSONObject(old.toString());
                        note.put("kind", section.key).put("title", name)
                                .put("car", activity.car().optString("id"));
                        if (old == null) note.put("id", UUID.randomUUID().toString());
                        if (recognized != null) note.put(PhotoSupport.KEY, recognized.image);
                        if (section == Section.PARTS) note.put("shopping", shopping.isChecked());
                        for (int i = 0; i < values.length; i++) {
                            String key = "field" + i;
                            if (values[i].isEmpty()) note.remove(key);
                            else note.put(key, values[i]);
                        }
                        if (hasExpiry) {
                            if (lead >= 0) note.put("expiryLead",lead);
                            else note.remove("expiryLead");
                        }
                        if (old == null) activity.notebook.put(note);
                        else activity.notebook.put(index, note);
                    })) {
                        dialog.dismiss();
                        activity.notebook(section);
                        if(lead>=0 && android.os.Build.VERSION.SDK_INT>=33
                            && activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                                != android.content.pm.PackageManager.PERMISSION_GRANTED)
                            activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},23);
                    }
                }));
        dialog.show();
    }

    private static boolean isDate(String field) {
        return field.startsWith("Дата") || field.endsWith(" до");
    }

    private static boolean isNumeric(String field) {
        return field.endsWith("км") || field.endsWith("мм") || field.endsWith("₽");
    }
}
