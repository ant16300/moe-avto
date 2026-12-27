package ru.ant16300.moeavto;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.json.JSONObject;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;

public final class PersonalPhotoPreviewTest {
    @Test public void originalPhotoCanBeSavedWithoutProcessorAndCancelDoesNotSave() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.BLUE);
        final String original;
        try { original=PhotoSupport.encodeArtwork(bitmap); } finally { bitmap.recycle(); }
        AtomicReference<String> saved=new AtomicReference<>();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            ins.runOnMainSync(()->PhotoSupport.confirmOriginalCarPhoto(activity,original,saved::set));
            await("Сохранить",true);
            onView(withContentDescription("Фото автомобиля")).inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withContentDescription("Область кадрирования фото. По умолчанию фото целиком."))
                    .inRoot(isDialog()).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            assertNull(saved.get());
            press("Отмена");
            assertNull(saved.get());
            ins.runOnMainSync(()->PhotoSupport.confirmOriginalCarPhoto(activity,original,saved::set));
            await("Сохранить",true);
            press("Сохранить");
            assertEquals(original,saved.get());
        } finally {
            ins.runOnMainSync(activity::finish);
            ins.waitForIdleSync();
        }
    }

    @Test public void actualImportCancelReplaceDeleteAndRelaunchPreserveGarage() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        GarageStore.Snapshot previous;
        org.json.JSONArray cars=new org.json.JSONArray()
            .put(new JSONObject().put("id","photo-a").put("name","Test A").put("km",81234))
            .put(new JSONObject().put("id","photo-b").put("name","Test B").put("km",15987));
        org.json.JSONArray events=new org.json.JSONArray().put(new JSONObject()
            .put("id","photo-event").put("car","photo-a").put("type","ТО")
            .put("km",81000).put("time",1796112000000L).put("cost",1500));
        org.json.JSONArray notes=new org.json.JSONArray();
        java.io.File first=java.io.File.createTempFile("garage-photo-first-",".png",context.getCacheDir());
        java.io.File second=java.io.File.createTempFile("garage-photo-second-",".png",context.getCacheDir());
        try(GarageStore store=new GarageStore(context)){
            previous=store.load();
            store.save(new GarageStore.Snapshot(cars,events,0,"dark",notes));
        }
        MainActivity activity=null;
        try {
            writeFixture(first,Color.BLUE);
            writeFixture(second,Color.RED);
            String firstEncoded=PhotoSupport.copy(context.getContentResolver(),android.net.Uri.fromFile(first));
            String secondEncoded=PhotoSupport.copy(context.getContentResolver(),android.net.Uri.fromFile(second));
            assertNotEquals(firstEncoded,secondEncoded);
            activity=launch(ins,context);
            MainActivity current=activity;
            onView(withContentDescription("Иллюстрация автомобиля")).check(matches(isDisplayed()));
            ins.runOnMainSync(()->current.importPhoto(android.net.Uri.fromFile(first),"car","photo-a"));
            await("Сохранить",true);
            press("Отмена");
            assertGarage(context,null,events);

            ins.runOnMainSync(()->current.importPhoto(android.net.Uri.fromFile(first),"car","photo-a"));
            await("Сохранить",true);
            press("Сохранить");
            ins.waitForIdleSync();
            onView(withContentDescription("Фото автомобиля")).check(matches(isDisplayed()));
            assertGarage(context,firstEncoded,events);

            onView(withText("Изменить фото")).perform(androidx.test.espresso.action.ViewActions.scrollTo(),click());
            press("Заменить");
            onView(withText("Галерея")).inRoot(isDialog()).check(matches(isDisplayed()));
            press("Отмена");
            assertGarage(context,firstEncoded,events);

            ins.runOnMainSync(()->current.importPhoto(android.net.Uri.fromFile(second),"car","photo-a"));
            await("Сохранить",true);
            press("Отмена");
            assertGarage(context,firstEncoded,events);
            ins.runOnMainSync(()->current.importPhoto(android.net.Uri.fromFile(second),"car","photo-a"));
            await("Сохранить",true);
            press("Сохранить");
            assertGarage(context,secondEncoded,events);

            ins.runOnMainSync(current::finish);
            ins.waitForIdleSync();
            activity=null;
            activity=launch(ins,context);
            onView(withContentDescription("Фото автомобиля")).check(matches(isDisplayed()));
            assertGarage(context,secondEncoded,events);
            onView(withContentDescription("Фото автомобиля")).perform(click());
            press("Удалить");
            onView(withContentDescription("Иллюстрация автомобиля")).check(matches(isDisplayed()));
            assertGarage(context,null,events);
        } finally {
            if(activity!=null){
                MainActivity closing=activity;
                ins.runOnMainSync(closing::finish);
                ins.waitForIdleSync();
            }
            first.delete();
            second.delete();
            try(GarageStore store=new GarageStore(context)){store.save(previous);}
        }
    }

    private static MainActivity launch(Instrumentation ins,Context context){
        MainActivity result=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        ins.waitForIdleSync();
        return result;
    }

    private static void writeFixture(java.io.File file,int color) throws Exception {
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){
            bitmap.eraseColor(color);
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));
        } finally {bitmap.recycle();}
    }

    private static void assertGarage(Context context,String expected,org.json.JSONArray events) throws Exception {
        try(GarageStore store=new GarageStore(context)){
            GarageStore.Snapshot snapshot=store.load();
            assertEquals(2,snapshot.cars.length());
            JSONObject first=snapshot.cars.getJSONObject(0),second=snapshot.cars.getJSONObject(1);
            assertEquals("photo-a",first.getString("id"));
            assertEquals("photo-b",second.getString("id"));
            assertEquals(81234,first.getInt("km"));
            assertEquals(15987,second.getInt("km"));
            if(expected==null)assertFalse(first.has(PhotoSupport.KEY));
            else assertEquals(expected,first.getString(PhotoSupport.KEY));
            assertFalse(second.has(PhotoSupport.KEY));
            assertEquals(events.toString(),snapshot.events.toString());
        }
    }

    private static void press(String text){
        onView(withText(text)).inRoot(isDialog()).perform(click());
    }
    private static void await(String text,boolean enabled){
        long deadline=SystemClock.uptimeMillis()+10000;
        AssertionError last=null;
        do{
            try{
                onView(withText(text)).inRoot(isDialog()).check(matches(
                    enabled?isEnabled():isDisplayed()));
                return;
            }catch(AssertionError e){last=e;}
            catch(androidx.test.espresso.NoMatchingViewException ignored){}
            SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<deadline);
        throw new AssertionError("Dialog control not ready: "+text,last);
    }
}
