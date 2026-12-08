package ru.ant16300.moeavto;

import android.widget.LinearLayout;
import android.widget.SearchView;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.json.JSONObject;

final class VehicleAssistant {
    private static final Locale RUSSIAN = Locale.forLanguageTag("ru");
    private static final String[][] GUIDE = {
        {"Перед поездкой", "На холодных шинах проверьте давление по табличке автомобиля и осмотрите шины. Проверьте свет, стеклоомыватели, заряд или запас топлива. Убедитесь, что документы действуют. Для дальней поездки проверьте оборудование и запасное колесо или ремкомплект."},
        {"Красная лампа давления масла", "Безопасно остановитесь и заглушите двигатель. Сверьтесь с руководством. Причину и давление масла должен проверить специалист. Продолжение движения при недостаточном давлении может повредить двигатель."},
        {"Перегрев двигателя", "Остановитесь в безопасном месте и следуйте руководству автомобиля. Не открывайте крышку горячей системы охлаждения. При утечке, паре или повторном перегреве обратитесь за помощью."},
        {"Изменилось торможение", "Если торможение ухудшилось или горит красный индикатор тормозной системы, безопасно остановитесь и вызовите помощь. Точную причину определяют после проверки тормозной системы."},
        {"Горит Check Engine", "Проверьте значение индикатора в руководстве. Мигающий индикатор может указывать на пропуски воспламенения. Снизьте нагрузку, безопасно остановитесь, если мотор работает неровно, и обратитесь к специалисту. Сохраните коды и условия появления ошибки."},
        {"Двигатель не запускается", "Отметьте, включается ли панель приборов и вращается ли стартер. Проверьте положение селектора и штатные подсказки иммобилайзера. Если видны дым, повреждения проводки или течь топлива, прекратите попытки запуска."},
        {"Гул или вибрация на скорости", "Запишите скорость и условия появления. Осмотрите шины и колёса на безопасной стоянке. При сильной вибрации, грыже шины или ухудшении управления прекратите движение и вызовите помощь."},
        {"VIN", "Идентификационный номер транспортного средства. У большинства современных автомобилей состоит из 17 символов. Сверяйте его с маркировкой и документами."},
        {"Моточасы", "Время работы двигателя под нагрузкой или на холостом ходу. Используйте данные счётчика и интервалы, указанные производителем техники."},
        {"ABS", "Антиблокировочная система помогает сохранять управляемость при интенсивном торможении. При предупреждении ABS поведение тормозов зависит от модели и характера неисправности."},
        {"ГБО", "Газобаллонное оборудование для работы на газовом топливе. Работы с магистралями и баллонами поручайте профильному сервису."},
        {"OBD-II", "Интерфейс бортовой диагностики. Код описывает обнаруженное отклонение и помогает определить дальнейшие проверки. Расшифровки производителя могут отличаться."},
        {"P0101 · Датчик массового расхода воздуха", "Диапазон сигнала или расчётный поток воздуха вышел из допустимых границ. Диагност проверяет измерения, герметичность впуска и электрические соединения."},
        {"P0130 · Цепь кислородного датчика", "Блок управления обнаружил отклонение в цепи переднего кислородного датчика первого ряда цилиндров. Для проверки нужны данные конкретного двигателя."},
        {"P0171 · Бедная смесь, ряд 1", "Коррекция состава смеси вышла за предел. Возможны подсос воздуха, отклонение давления топлива или неверные измерения. Причину определяют по параметрам и проверкам."},
        {"P0300 · Случайные или множественные пропуски", "Обнаружены пропуски воспламенения в нескольких цилиндрах или без устойчивой привязки к цилиндру. При мигающем индикаторе и неровной работе безопасно остановитесь."},
        {"P0301–P0308 · Пропуски в отдельном цилиндре", "Последняя цифра указывает номер цилиндра в этом диапазоне. Диагностика включает проверку зажигания, подачи топлива и механического состояния."},
        {"P0401 · Недостаточный поток EGR", "Блок управления зарегистрировал недостаточный поток рециркуляции выхлопных газов. Проверяют канал, клапан, управляющие сигналы и датчики."},
        {"P0420 · Эффективность катализатора, ряд 1", "Оценка эффективности каталитического нейтрализатора ниже порога. Прежде чем менять детали, проверяют выпуск, датчики и причины нарушений состава смеси."},
        {"P0442 · Небольшая утечка EVAP", "Самопроверка выявила небольшую негерметичность системы улавливания паров топлива. Проверьте по руководству, закрыта ли крышка бака. При запахе топлива остановитесь и обратитесь за помощью."},
        {"P0562 · Низкое напряжение системы", "Блок управления зарегистрировал низкое питание. Для диагностики проверяют аккумулятор, зарядку и соединения. При ухудшении работы электрооборудования безопасно остановитесь."},
        {"P0700 · Запрос от блока коробки передач", "Система управления трансмиссией запросила включение индикатора. Нужно считать её собственные коды и оценить работу трансмиссии."}
    };

    private final MainActivity activity;

    VehicleAssistant(MainActivity activity) {
        this.activity = activity;
    }

    void render() {
        activity.label("Помощник", 31);
        activity.label("Справочник и подсказки по журналу. Причину неисправности определяет диагностика.", 16);
        JSONObject car = activity.car();
        if (car != null) renderHistory(car);
        SearchView search = new SearchView(activity);
        search.setIconifiedByDefault(false);
        search.setQueryHint("Термин, симптом или код OBD-II");
        activity.root.addView(search);
        LinearLayout results = new LinearLayout(activity);
        results.setOrientation(LinearLayout.VERTICAL);
        activity.root.addView(results);
        showEntries(results, "");
        search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String query) {
                search.clearFocus();
                showEntries(results, query);
                return true;
            }

            @Override public boolean onQueryTextChange(String query) {
                showEntries(results, query);
                return true;
            }
        });
    }

    private void renderHistory(JSONObject car) {
        List<JSONObject> service = new ArrayList<>();
        String id = car.optString("id");
        for (int i = 0; i < activity.events.length(); i++) {
            JSONObject record = activity.events.optJSONObject(i);
            String type = record.optString("type");
            if (id.equals(record.optString("car")) && ("ТО".equals(type) || "Ремонт".equals(type))) {
                service.add(record);
            }
        }
        service.sort(java.util.Comparator.comparingLong((JSONObject record) -> record.optLong("time")).reversed());
        LinearLayout insights = activity.card();
        activity.text(insights, car.optString("name"), 20, activity.foregroundColor(), true);
        if (service.isEmpty()) {
            activity.text(insights, "Добавьте последнее ТО и задайте интервал по руководству автомобиля.",
                    16, activity.secondaryColor(), false);
        } else {
            JSONObject last = service.get(0);
            long distance = Math.max(0, car.optLong("km") - last.optLong("km"));
            String date = DateFormat.getDateInstance(DateFormat.MEDIUM, RUSSIAN)
                    .format(new Date(last.optLong("time")));
            activity.text(insights, "Последняя запись в сервисной истории · " + date
                    + "\nС момента записи · " + distance + " км", 16, activity.secondaryColor(), false);
        }
        JSONObject next = ReminderRules.next(activity.notebook, car);
        if (next != null) {
            String prefix = ReminderRules.isDue(next, car, System.currentTimeMillis())
                    ? "Пора выполнить · " : "Запланировано · ";
            activity.text(insights, prefix + next.optString("title") + "\n" + ReminderRules.summary(next),
                    16, activity.foregroundColor(), true);
        }
        for (int i = 0; i < activity.notebook.length(); i++) {
            JSONObject part = activity.notebook.optJSONObject(i);
            if ("part".equals(part.optString("kind")) && id.equals(part.optString("car"))
                    && !part.optBoolean("shopping") && part.has("field4") && part.has("field5")
                    && car.optLong("km") - part.optLong("field4") >= part.optLong("field5")) {
                activity.text(insights, "Проверьте по заданному ресурсу · " + part.optString("title"),
                        16, activity.foregroundColor(), false);
            }
        }
    }

    private void showEntries(LinearLayout parent, String query) {
        parent.removeAllViews();
        String needle = query.trim().toLowerCase(RUSSIAN).replace('ё', 'е');
        for (String[] entry : GUIDE) {
            String haystack = (entry[0] + " " + entry[1]).toLowerCase(RUSSIAN).replace('ё', 'е');
            if (!haystack.contains(needle) && !indexedCylinder(entry[0], needle)) continue;
            android.widget.Button item = new android.widget.Button(activity);
            item.setAllCaps(false);
            item.setText(entry[0]);
            item.setOnClickListener(v -> new android.app.AlertDialog.Builder(activity)
                    .setTitle(entry[0]).setMessage(entry[1]).setPositiveButton("Закрыть", null).show());
            parent.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
        if (parent.getChildCount() == 0) activity.text(parent, "Совпадений нет", 16, activity.secondaryColor(), false);
    }

    private static boolean indexedCylinder(String title, String query) {
        return title.startsWith("P0301") && query.matches("p030[1-8]");
    }
}
