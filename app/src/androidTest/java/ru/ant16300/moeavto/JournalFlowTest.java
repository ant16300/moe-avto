package ru.ant16300.moeavto;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.*;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.junit.Assert.assertEquals;

@RunWith(AndroidJUnit4.class)
public final class JournalFlowTest {
    @Test public void addEditDeleteBackdatedRecordForSelectedVehicle() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        GarageStore.Snapshot previous;
        try (GarageStore store = new GarageStore(context)) {
            previous = store.load();
            store.save(new GarageStore.Snapshot(new JSONArray(), new JSONArray(), 0, "system"));
        }
        MainActivity activity = null;
        try {
            activity = (MainActivity) instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            addCar("Лада", "81200");
            try (GarageStore store = new GarageStore(context)) {
                assertEquals("First vehicle must be saved before adding the next", 1, store.load().cars.length());
            }
            addCar("ГАЗ", "12220");
            try (GarageStore store = new GarageStore(context)) {
                assertEquals("Second vehicle must be saved", 2, store.load().cars.length());
            }
            onView(withText("Добавить событие")).perform(scrollTo(), click());
            onView(withHint("Описание")).inRoot(isDialog()).perform(scrollTo(), replaceText("Проверка ТО"));
            onView(withHint("Пробег, км")).inRoot(isDialog()).perform(scrollTo(), replaceText("12000"));
            onView(withHint("Общая стоимость, ₽")).inRoot(isDialog()).perform(scrollTo(), replaceText("1300"));
            onView(withHint("Дата, ДД.ММ.ГГГГ")).inRoot(isDialog()).perform(scrollTo(),
                    replaceText("01.12.2026"), closeSoftKeyboard());
            onView(withText("Сохранить")).inRoot(isDialog()).perform(click());
            onView(withText("Журнал")).perform(click());

            onView(withText(containsString("Проверка ТО"))).perform(scrollTo(), click());
            onView(withText("Редактировать")).inRoot(isDialog()).perform(click());
            onView(withHint("Описание")).inRoot(isDialog()).perform(scrollTo(),
                    replaceText("Замена масла"), closeSoftKeyboard());
            onView(withText("Сохранить")).inRoot(isDialog()).perform(click());
            try (GarageStore store = new GarageStore(context)) {
                GarageStore.Snapshot saved = store.load();
                assertEquals(2, saved.cars.length());
                assertEquals(12220, saved.cars.getJSONObject(1).getInt("km"));
                assertEquals("Замена масла", saved.events.getJSONObject(0).getString("description"));
                assertEquals("ГАЗ", saved.cars.getJSONObject(saved.selected).getString("name"));
            }
            onView(withText(containsString("Замена масла"))).perform(scrollTo(), click());
            onView(withText("Удалить")).inRoot(isDialog()).perform(click());
            onView(withText("Удалить")).inRoot(isDialog()).perform(click());
            onView(withText("История пока пуста")).perform(scrollTo()).check(matches(isDisplayed()));
            try (GarageStore store = new GarageStore(context)) {
                assertEquals(0, store.load().events.length());
            }
            onView(withText("Гараж")).perform(click());
            onView(withText("Зарядка")).perform(scrollTo(), click());
            onView(withHint("Количество, л или кВт·ч")).inRoot(isDialog()).perform(scrollTo(), replaceText("28"));
            onView(withHint("Цена за литр или кВт·ч (необязательно)")).inRoot(isDialog()).perform(scrollTo(),
                    replaceText("15"), closeSoftKeyboard());
            onView(withText("Сохранить")).inRoot(isDialog()).perform(click());
            try (GarageStore store = new GarageStore(context)) {
                org.json.JSONObject saved = store.load().events.getJSONObject(0);
                assertEquals("Заправка", saved.getString("type"));
                assertEquals("Электричество", saved.getString("fuel"));
                assertEquals("28", saved.getString("quantity"));
                assertEquals(420.0, saved.getDouble("cost"), 0.001);
            }
        } finally {
            if (activity != null) {
                MainActivity closing = activity;
                instrumentation.runOnMainSync(closing::finish);
                instrumentation.waitForIdleSync();
            }
            try (GarageStore store = new GarageStore(context)) {
                store.save(previous);
            }
        }
    }

    private void addCar(String name, String mileage) {
        onView(withText("Добавить автомобиль")).perform(scrollTo(), click());
        onView(withHint("Марка и модель")).inRoot(isDialog()).perform(scrollTo(), click(), replaceText(name),
                new androidx.test.espresso.ViewAction() {
                    public org.hamcrest.Matcher<android.view.View> getConstraints() {
                        return isAssignableFrom(android.widget.AutoCompleteTextView.class);
                    }
                    public String getDescription() { return "Dismiss suggestions after free-text entry"; }
                    public void perform(androidx.test.espresso.UiController ui, android.view.View view) {
                        ((android.widget.AutoCompleteTextView) view).dismissDropDown();
                        ui.loopMainThreadUntilIdle();
                    }
                });
        onView(withHint("Пробег, км")).inRoot(isDialog()).perform(scrollTo(),
                click(), replaceText(mileage), closeSoftKeyboard());
        onView(withText("Сохранить")).inRoot(isDialog()).perform(click());
    }
}
