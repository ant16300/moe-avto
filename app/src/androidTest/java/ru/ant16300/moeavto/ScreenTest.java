package ru.ant16300.moeavto;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;

import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class ScreenTest {
    @Test public void capturesGarageJournalAndSettings() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        GarageStore.Snapshot previous;
        try (GarageStore store = new GarageStore(context)) {
            previous = store.load();
            JSONArray cars = new JSONArray("[{\"id\":\"a\",\"name\":\"LADA Vesta\",\"type\":\"Легковой\","
                    + "\"year\":\"2023\",\"km\":42180},{\"id\":\"b\",\"name\":\"ГАЗель Next\",\"km\":81000}]");
            JSONArray events = new JSONArray("["
                    + "{\"car\":\"a\",\"type\":\"ТО\",\"description\":\"Масло и фильтры\","
                    + "\"time\":1796112000000,\"km\":41350,\"cost\":8600},"
                    + "{\"car\":\"a\",\"type\":\"Заправка\",\"description\":\"АИ-95\","
                    + "\"time\":1796205600000,\"km\":41580,\"cost\":2460,\"fuel\":\"Бензин\","
                    + "\"quantity\":40,\"full\":true},"
                    + "{\"car\":\"a\",\"type\":\"Заправка\",\"description\":\"АИ-95\","
                    + "\"time\":1796378400000,\"km\":41810,\"cost\":923,\"fuel\":\"Бензин\","
                    + "\"quantity\":15,\"full\":false},"
                    + "{\"car\":\"a\",\"type\":\"Заправка\",\"description\":\"АИ-95\","
                    + "\"time\":1796637600000,\"km\":42180,\"cost\":1968,\"fuel\":\"Бензин\","
                    + "\"quantity\":32,\"full\":true}]");
            // Earlier calendar periods show real distribution in the synthetic screenshot fixture.
            events.put(new org.json.JSONObject().put("car","a").put("type","ТО")
                    .put("description","Фильтр").put("time",java.time.Instant.parse("2026-11-12T12:00:00Z").toEpochMilli())
                    .put("km",40200).put("cost",4500));
            events.put(new org.json.JSONObject().put("car","a").put("type","Заправка")
                    .put("description","АИ-95").put("time",java.time.Instant.parse("2026-10-12T12:00:00Z").toEpochMilli())
                    .put("km",39000).put("cost",6900).put("fuel","Бензин").put("quantity",40).put("full",false));
            attachReviewedPhoto(context,cars.getJSONObject(0));
            // Synthetic entries are used only for screenshots and UI checks.
            // A planned estimate is intentionally greater than the actual expenses.
            JSONArray notes=new JSONArray()
                .put(new org.json.JSONObject().put("id","demo-reminder").put("kind","reminder")
                    .put("car","a").put("title","Замена масла").put("km",45000).put("repeatKm",10000))
                .put(new org.json.JSONObject().put("id","demo-plan").put("kind","workPlan")
                    .put("car","a").put("title","Замена тормозных колодок").put("category","Ремонт")
                    .put("km",45000).put("estimate","18000").put("details","Колодки, очиститель").put("notify",false))
                .put(new org.json.JSONObject().put("id","demo-plan-2").put("kind","workPlan")
                    .put("car","a").put("title","Замена масла").put("category","ТО")
                    .put("km",47000).put("estimate","8500").put("notify",false));
            store.save(new GarageStore.Snapshot(cars,events,0,"dark",notes));
        }
        MainActivity activity = null;
        File output = new File(context.getFilesDir(), "screenshots");
        try {
            assertTrue(output.isDirectory() || output.mkdirs());
            activity = launch(instrumentation, context);
            assertVisible(instrumentation, activity, "Добавить автомобиль");
            screenshot(instrumentation, activity, output, "01-garage-dark.png");
            click(instrumentation, activity, "Журнал");
            assertVisible(instrumentation, activity, "Поделиться отчётом");
            screenshot(instrumentation, activity, output, "02-journal-dark.png");
            click(instrumentation, activity, "Предстоящие работы");
            assertVisible(instrumentation, activity, "Запланировать работу");
            assertVisible(instrumentation, activity, "Сметы не входят в фактические расходы.");
            screenshot(instrumentation, activity, output, "09-planned-work-dark.png");
            MainActivity spendingActivity=activity;
            instrumentation.runOnMainSync(()->spendingActivity.spending(false,java.time.YearMonth.of(2026,12)));
            instrumentation.waitForIdleSync();
            String actualTotal=activity.number(13951)+" ₽";
            assertVisible(instrumentation,activity,actualTotal);
            screenshot(instrumentation,activity,output,"10-spending-dark.png");
            click(instrumentation, activity, "Ещё");
            assertVisible(instrumentation, activity, "Резервная копия");
            screenshot(instrumentation, activity, output, "03-settings-dark.png");
            click(instrumentation,activity,"Резервная копия");
            assertBackupScreen(instrumentation,activity);
            screenshot(instrumentation,activity,output,"11-backup-dark.png");
            MainActivity backActivity=activity;
            instrumentation.runOnMainSync(backActivity::onBackPressed);
            instrumentation.waitForIdleSync();
            assertVisible(instrumentation,activity,"Резервная копия");
            assertVisible(instrumentation,activity,"Оформление");
            finish(instrumentation, activity);
            activity = null;

            try (GarageStore store = new GarageStore(context)) {
                GarageStore.Snapshot fixture = store.load();
                store.save(fixture.cars, fixture.events, fixture.selected, "light");
            }
            activity = launch(instrumentation, context);
            assertVisible(instrumentation, activity, "Добавить автомобиль");
            screenshot(instrumentation, activity, output, "04-garage-light.png");
            click(instrumentation, activity, "Журнал");
            screenshot(instrumentation, activity, output, "05-journal-light.png");
            click(instrumentation, activity, "Ещё");
            click(instrumentation,activity,"Резервная копия");
            assertBackupScreen(instrumentation,activity);
            screenshot(instrumentation,activity,output,"12-backup-light.png");
            click(instrumentation,activity,"Назад в раздел «Ещё»");
            assertVisible(instrumentation,activity,"Оформление");
            finish(instrumentation, activity);
            activity = null;
            // Legacy credited photos must remain visible after catalog removal.
            activity=launch(instrumentation,context);
            assertVisible(instrumentation,activity,"Добавить автомобиль");
            screenshot(instrumentation,activity,output,"06-garage-reviewed-photo.png");
            finish(instrumentation,activity);
            activity=null;

            // Capture the real fallback separately, keeping all original screenshots.
            for(String theme:new String[]{"dark","light"}){
                try(GarageStore store=new GarageStore(context)){
                    GarageStore.Snapshot fixture=store.load();
                    org.json.JSONObject car=fixture.cars.getJSONObject(0);
                    car.remove(PhotoSupport.KEY);
                    car.remove(VehiclePhotos.CREDIT);
                    car.remove("headlightRegions");
                    car.put("name","Geely Monjaro");
                    car.put("year","2023");
                    car.put("bodyType","Кроссовер");
                    store.save(fixture.cars,fixture.events,fixture.selected,theme);
                }
                activity=launch(instrumentation,context);
                assertVisible(instrumentation,activity,"Geely Monjaro");
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription("Иллюстрация автомобиля"))
                    .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
                assertVisible(instrumentation,activity,"Добавить фото авто");
                assertShortcutLabelsFit(instrumentation,activity);
                MainActivity current=activity;
                instrumentation.runOnMainSync(()->{
                    assertNull(find(current.getWindow().getDecorView(),"Выбрать фото из каталога"));
                    assertNull(find(current.getWindow().getDecorView(),"Условная иллюстрация · не фото модели"));
                });
                screenshot(instrumentation,activity,output,
                    "dark".equals(theme)?"07-garage-illustration-dark.png":"08-garage-illustration-light.png");
                click(instrumentation,activity,"Добавить фото авто");
                for(String label:new String[]{"Галерея","Камера","Отмена"}){
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(label))
                        .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                        .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
                }
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText("Отмена"))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
                androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withContentDescription("Иллюстрация автомобиля"))
                    .check(androidx.test.espresso.assertion.ViewAssertions.matches(androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
                finish(instrumentation,activity);
                activity=null;
            }
        } finally {
            if (activity != null) finish(instrumentation, activity);
            try (GarageStore store = new GarageStore(context)) {
                store.save(previous);
            }
        }
    }

    private void attachReviewedPhoto(Context context,org.json.JSONObject car) throws Exception {
        org.json.JSONObject photo=LegacyPhotoFixture.credit();
        car.put("name",photo.getString("name"));
        car.put("year",Integer.toString(photo.getInt("yearFrom")));
        car.put("bodyType",photo.getString("bodyType"));
        car.put(PhotoSupport.KEY,LegacyPhotoFixture.encoded());
        car.put(VehiclePhotos.CREDIT,photo);
        car.put("headlightRegions",photo.getJSONArray("headlightRegions"));
    }

    private MainActivity launch(Instrumentation instrumentation, Context context) {
        Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        MainActivity activity = (MainActivity) instrumentation.startActivitySync(intent);
        instrumentation.waitForIdleSync();
        return activity;
    }

    private void finish(Instrumentation instrumentation, MainActivity activity) {
        instrumentation.runOnMainSync(activity::finish);
        instrumentation.waitForIdleSync();
    }

    private void assertVisible(Instrumentation instrumentation, MainActivity activity, String text) {
        instrumentation.runOnMainSync(() -> {
            View found = find(activity.getWindow().getDecorView(), text);
            assertNotNull(text, found);
            assertTrue(found.isShown());
        });
    }

    private void assertBackupScreen(Instrumentation instrumentation, MainActivity activity) {
        for (String label : new String[]{"Последнее сохранение","Создать копию без пароля",
                "Создать копию с паролем","Проверить копию","Восстановить из файла",
                "Назад в раздел «Ещё»"}) assertVisible(instrumentation,activity,label);
        instrumentation.runOnMainSync(()->{
            for(String label:new String[]{"Создать копию без пароля","Создать копию с паролем",
                    "Проверить копию","Восстановить из файла"}){
                Button button=(Button)find(activity.getWindow().getDecorView(),label);
                assertNotNull(label,button.getLayout());
                assertEquals(label,label.length(),button.getLayout().getLineEnd(button.getLayout().getLineCount()-1));
                for(int line=0;line<button.getLayout().getLineCount();line++)
                    assertEquals(label,0,button.getLayout().getEllipsisCount(line));
            }
        });
    }

    private void assertShortcutLabelsFit(Instrumentation instrumentation, MainActivity activity) {
        instrumentation.waitForIdleSync();
        instrumentation.runOnMainSync(() -> {
            for(String label:new String[]{"Заправка","Расход","ТО"}){
                View found=find(activity.getWindow().getDecorView(),label);
                assertTrue(label,found instanceof Button);
                Button button=(Button)found;
                android.text.Layout layout=button.getLayout();
                assertNotNull(label,layout);
                int available=button.getWidth()-button.getCompoundPaddingLeft()-button.getCompoundPaddingRight();
                assertTrue(label+" is clipped",button.getPaint().measureText(label)<=available+1);
                assertEquals(label,label.length(),layout.getLineEnd(layout.getLineCount()-1));
                for(int line=0;line<layout.getLineCount();line++)assertEquals(label,0,layout.getEllipsisCount(line));
            }
        });
    }

    private void click(Instrumentation instrumentation, MainActivity activity, String text) {
        instrumentation.runOnMainSync(() -> {
            View view = find(activity.getWindow().getDecorView(), text);
            assertTrue(text, view instanceof Button);
            assertTrue(view.performClick());
        });
        instrumentation.waitForIdleSync();
    }

    private View find(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = find(group.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private void screenshot(Instrumentation instrumentation, MainActivity activity, File directory,
            String name) throws Exception {
        instrumentation.waitForIdleSync();
        android.os.SystemClock.sleep(350);
        int[] bounds = new int[4];
        instrumentation.runOnMainSync(() -> {
            ViewGroup content = activity.findViewById(android.R.id.content);
            View frame = content.getChildAt(0);
            int[] origin = new int[2];
            frame.getLocationOnScreen(origin);
            bounds[0] = origin[0] + frame.getPaddingLeft();
            bounds[1] = origin[1] + frame.getPaddingTop();
            bounds[2] = frame.getWidth() - frame.getPaddingLeft() - frame.getPaddingRight();
            bounds[3] = frame.getHeight() - frame.getPaddingTop() - frame.getPaddingBottom();
            assertTrue("Status bar inset", frame.getPaddingTop() > 0);
        });
        Bitmap display = instrumentation.getUiAutomation().takeScreenshot();
        Bitmap cropped;
        if (display != null) {
            cropped = Bitmap.createBitmap(display, bounds[0], bounds[1], bounds[2], bounds[3]);
        } else {
            // The headless Android 8 system image can render views without a display capture.
            cropped = Bitmap.createBitmap(bounds[2], bounds[3], Bitmap.Config.ARGB_8888);
            instrumentation.runOnMainSync(() -> {
                ViewGroup content = activity.findViewById(android.R.id.content);
                View frame = content.getChildAt(0);
                android.graphics.Canvas canvas = new android.graphics.Canvas(cropped);
                canvas.translate(-frame.getPaddingLeft(), -frame.getPaddingTop());
                frame.draw(canvas);
            });
        }
        try (FileOutputStream stream = new FileOutputStream(new File(directory, name))) {
            assertTrue(cropped.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            if (cropped != display) cropped.recycle();
            if (display != null) display.recycle();
        }
    }
}
