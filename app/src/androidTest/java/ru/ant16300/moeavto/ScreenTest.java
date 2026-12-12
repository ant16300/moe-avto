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
            attachReviewedPhoto(context,cars.getJSONObject(0));
            store.save(cars, events, 0, "dark");
        }
        MainActivity activity = null;
        File output = new File(context.getFilesDir(), "screenshots");
        try {
            assertTrue(output.isDirectory() || output.mkdirs());
            activity = launch(instrumentation, context);
            assertVisible(instrumentation, activity, photoLabel(context));
            screenshot(instrumentation, activity, output, "01-garage-dark.png");
            click(instrumentation, activity, "Журнал");
            assertVisible(instrumentation, activity, "Поделиться отчётом");
            screenshot(instrumentation, activity, output, "02-journal-dark.png");
            click(instrumentation, activity, "Ещё");
            assertVisible(instrumentation, activity, "Резервная копия");
            screenshot(instrumentation, activity, output, "03-settings-dark.png");
            finish(instrumentation, activity);
            activity = null;

            try (GarageStore store = new GarageStore(context)) {
                GarageStore.Snapshot fixture = store.load();
                store.save(fixture.cars, fixture.events, fixture.selected, "light");
            }
            activity = launch(instrumentation, context);
            assertVisible(instrumentation, activity, photoLabel(context));
            screenshot(instrumentation, activity, output, "04-garage-light.png");
            click(instrumentation, activity, "Журнал");
            screenshot(instrumentation, activity, output, "05-journal-light.png");
            finish(instrumentation, activity);
            activity = null;
            // The main store screenshots already use the same verified photo.
            activity=launch(instrumentation,context);
            assertVisible(instrumentation,activity,photoLabel(context));
            screenshot(instrumentation,activity,output,"06-garage-reviewed-photo.png");
            captureSilhouetteSheet(instrumentation,context,output);
        } finally {
            if (activity != null) finish(instrumentation, activity);
            try (GarageStore store = new GarageStore(context)) {
                store.save(previous);
            }
        }
    }

    private org.json.JSONObject reviewedPhoto(Context context) {
        org.json.JSONObject fallback=null;
        for(org.json.JSONObject candidate:VehiclePhotos.load(context)){
            if("lada-vesta-ng-2023".equals(candidate.optString("id")))return candidate;
            if("Q104541218".equals(candidate.optString("id")))fallback=candidate;
        }
        assertNotNull("Reviewed vehicle photo",fallback);
        return fallback;
    }

    private String photoLabel(Context context) {
        return "Фото из каталога · "+reviewedPhoto(context).optString("name");
    }

    private void attachReviewedPhoto(Context context,org.json.JSONObject car) throws Exception {
        org.json.JSONObject photo=reviewedPhoto(context);
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        try(java.io.InputStream input=context.getAssets().open(photo.optString("root")+"/"+photo.optString("file"))){
            byte[] buffer=new byte[4096];int n;while((n=input.read(buffer))!=-1)bytes.write(buffer,0,n);
        }
        car.put("name",photo.optString("name"));
        car.put("year",photo.optString("year"));
        car.put(PhotoSupport.KEY,android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP));
        car.put(VehiclePhotos.CREDIT,photo);
        car.put(HeadlightPhoto.KEY,HeadlightPhoto.encode(HeadlightPhoto.read(photo)));
    }

    private void captureSilhouetteSheet(Instrumentation instrumentation,Context context,File directory) throws Exception {
        final String[] names={"Лада Калина 2","Geely Monjaro","Toyota Camry XV50","Toyota Camry XV70","Toyota Camry XV80","BMW 3 Series","Audi A4","Volkswagen Golf","Toyota Land Cruiser","Toyota Hilux","Ford Mustang","Unknown custom model"};
        final int[] years={2014,2023,2015,2019,2024,2020,2020,2017,2021,2021,2020,0};
        Bitmap sheet=Bitmap.createBitmap(840,720,Bitmap.Config.ARGB_8888);
        try{
            instrumentation.runOnMainSync(()->{
                android.graphics.Canvas canvas=new android.graphics.Canvas(sheet);
                canvas.drawColor(0xff172732);
                android.graphics.Paint label=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                label.setColor(0xffe6f4f3);label.setTextSize(15);
                for(int i=0;i<names.length;i++){
                    int x=(i%3)*280,y=(i/3)*180;
                    GarageArtwork artwork=new GarageArtwork(context,names[i],years[i],"Легковой",true,i==11?"minivan":"");
                    artwork.layout(0,0,280,140);
                    canvas.save();canvas.translate(x,y+15);artwork.draw(canvas);canvas.restore();
                    canvas.drawText(names[i],x+12,y+155,label);
                }
            });
            try(FileOutputStream stream=new FileOutputStream(new File(directory,"07-silhouette-families.png"))){
                assertTrue(sheet.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
        }finally{sheet.recycle();}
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
