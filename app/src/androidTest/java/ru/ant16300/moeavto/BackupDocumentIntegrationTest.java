package ru.ant16300.moeavto;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.SystemClock;
import androidx.core.content.FileProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;

@RunWith(AndroidJUnit4.class)
public final class BackupDocumentIntegrationTest {
    private static GarageStore.Snapshot fixture() throws Exception {
        Bitmap image=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888);
        image.eraseColor(android.graphics.Color.GREEN);
        String photo;
        try { photo=PhotoSupport.encode(image); } finally { image.recycle(); }
        JSONArray cars=new JSONArray().put(new JSONObject().put("id","backup-a")
                .put("name","Тест А").put("km",15000).put(PhotoSupport.KEY,photo))
                .put(new JSONObject().put("id","backup-b").put("name","Тест Б").put("km",22000));
        JSONArray events=new JSONArray().put(new JSONObject().put("car","backup-a").put("id","backup-e")
                .put("type","ТО").put("description","Фильтр").put("time",1000).put("km",15000).put("cost",1250));
        JSONArray notes=PdfAttachments.encode("backup-a","backup-e","test.pdf",
                "%PDF-1.4\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        notes.put(new JSONObject().put("id","backup-r").put("car","backup-b").put("kind","reminder")
                .put("title","Замена масла").put("km",30000).put("repeatKm",10000));
        return new GarageStore.Snapshot(cars,events,1,"dark",notes);
    }

    private static GarageStore.Snapshot read(Context context, Uri uri) throws Exception {
        try(InputStream input=context.getContentResolver().openInputStream(uri)){
            assertNotNull(input);
            assertFalse(BackupArchive.requiresPassword(input));
        }
        try(InputStream input=context.getContentResolver().openInputStream(uri)){
            assertNotNull(input);
            return BackupArchive.read(input,null);
        }
    }

    private static void assertSameSnapshot(GarageStore.Snapshot expected,GarageStore.Snapshot actual){
        assertEquals(expected.cars.toString(),actual.cars.toString());
        assertEquals(expected.events.toString(),actual.events.toString());
        assertEquals(expected.notebook.toString(),actual.notebook.toString());
        assertEquals(expected.selected,actual.selected);
        assertEquals(expected.theme,actual.theme);
    }

    private static void awaitDialog(String title){
        long deadline=SystemClock.elapsedRealtime()+15000;
        AssertionError last=null;
        do{
            try {
                onView(withText(title)).inRoot(isDialog()).check(matches(isDisplayed()));
                return;
            } catch(AssertionError failure){last=failure;}
            catch(RuntimeException failure){
                last=new AssertionError(failure);
            }
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Expected backup dialog: "+title,last);
    }

    private static void closeDialog(String text) {
        onView(withText(text)).inRoot(isDialog()).perform(click());
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }

    private static void receive(ActivityScenario<MainActivity> scenario,int request,Uri uri) {
        scenario.onActivity(activity -> activity.backup.onResult(request,Activity.RESULT_OK,
                new Intent().setData(uri)));
    }

    @Test public void actualDocumentSaveVerifyAndRestoreAreSafe() throws Exception {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences status=context.getSharedPreferences("backup_status",Context.MODE_PRIVATE);
        long oldSaved=status.getLong("last_saved",0);
        boolean hadSaved=status.contains("last_saved");
        GarageStore.Snapshot previous;
        GarageStore.Snapshot expected;
        try(GarageStore store=new GarageStore(context)){
            previous=store.load();
            store.save(fixture());
            expected=store.load();
        }
        File reports=new File(context.getCacheDir(),"reports");
        File output=new File(reports,"backup-test-"+UUID.randomUUID()+".moeavto");
        try{
            assertTrue(reports.isDirectory()||reports.mkdirs());
            Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".reports",output);
            try(FileOutputStream file=new FileOutputStream(output)){file.write(new byte[256*1024]);}
            assertTrue(status.edit().remove("last_saved").commit());
            try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
                // Exercise the same result handler used when the system's document picker returns a file.
                receive(scenario,301,uri);
                awaitDialog("Копия сохранена и проверена");
                assertTrue("Successful write updates last saved status",status.getLong("last_saved",0)>0);
                assertSameSnapshot(expected,read(context,uri));
                closeDialog("Закрыть");
                receive(scenario,303,uri);
                awaitDialog("Копия проверена");
                closeDialog("Закрыть");
                try(GarageStore store=new GarageStore(context)){assertSameSnapshot(expected,store.load());}
            }

            // Restoration must be opt-in: rejecting confirmation preserves current data.
            GarageStore.Snapshot replacement;
            try(GarageStore store=new GarageStore(context)){
                store.save(new GarageStore.Snapshot(new JSONArray().put(new JSONObject()
                        .put("id","current").put("name","Текущий автомобиль").put("km",100)),new JSONArray(),0,
                        "light",new JSONArray()));
                replacement=store.load();
            }
            try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
                receive(scenario,302,uri);
                awaitDialog("Заменить текущие данные?");
                closeDialog("Отмена");
                try(GarageStore store=new GarageStore(context)){assertSameSnapshot(replacement,store.load());}
                receive(scenario,302,uri);
                awaitDialog("Заменить текущие данные?");
                closeDialog("Восстановить");
                try(GarageStore store=new GarageStore(context)){assertSameSnapshot(expected,store.load());}
            }
        }finally{
            try(GarageStore store=new GarageStore(context)){store.save(previous);}
            ReminderReceiver.refresh(context).get(15,TimeUnit.SECONDS);
            SharedPreferences.Editor edit=status.edit();
            if(hadSaved)edit.putLong("last_saved",oldSaved);else edit.remove("last_saved");
            edit.commit();
            if(output.exists())assertTrue(output.delete());
        }
    }
}
