package ru.ant16300.moeavto;

import android.Manifest;
import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/** Exercises actual Android notification delivery, not only construction of a notification. */
@RunWith(AndroidJUnit4.class)
public final class ReminderDeliveryTest {
    private StatusBarNotification find(NotificationManager manager, String tag) {
        for (StatusBarNotification item : manager.getActiveNotifications())
            if (tag.equals(item.getTag()) && item.getId() == 1) return item;
        return null;
    }

    private StatusBarNotification waitForDelivery(NotificationManager manager, String tag, long durationMs) {
        long deadline=SystemClock.elapsedRealtime()+durationMs;
        do {
            StatusBarNotification item=find(manager,tag);
            if(item!=null)return item;
            SystemClock.sleep(200);
        } while(SystemClock.elapsedRealtime()<deadline);
        return null;
    }

    @Test public void actualDeliveryUsesStableTargetAndIsNotDuplicated() throws Exception {
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();
        Context context=instrumentation.getTargetContext();
        if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            // Runtime test permission on the test emulator; production app still requests it from its user.
            instrumentation.getUiAutomation().grantRuntimePermission(context.getPackageName(),
                    Manifest.permission.POST_NOTIFICATIONS);
        }
        NotificationManager manager=context.getSystemService(NotificationManager.class);
        assertNotNull(manager);
        assertTrue("Android notification delivery is available",ReminderReceiver.notificationsAllowed(context));
        String carId="test-car-"+UUID.randomUUID();
        String immediate="ci-live-"+UUID.randomUUID();
        String scheduled="ci-timed-"+UUID.randomUUID();
        GarageStore.Snapshot previous;
        JSONObject car=new JSONObject().put("id",carId).put("name","Тестовый автомобиль").put("km",15000);
        boolean exactAllowed=ReminderReceiver.canScheduleExact(context);
        try(GarageStore store=new GarageStore(context)){
            previous=store.load();
            JSONObject due=new JSONObject().put("id",immediate).put("car",carId).put("kind","reminder")
                    .put("title","Тестовое напоминание").put("km",15000);
            JSONObject timed=new JSONObject().put("id",scheduled).put("car",carId).put("kind","reminder")
                    .put("title","Проверка календарного срока").put("date",System.currentTimeMillis()+8000);
            store.save(new GarageStore.Snapshot(new JSONArray().put(car),new JSONArray(),0,"dark",
                    new JSONArray().put(due).put(timed)));
        }
        try {
            ReminderReceiver.refresh(context).get(15,TimeUnit.SECONDS);
            StatusBarNotification first=waitForDelivery(manager,immediate,15000);
            assertNotNull("Due reminder must reach Android notification manager",first);
            Notification notification=first.getNotification();
            assertEquals("Тестовое напоминание",notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
            assertEquals(Notification.VISIBILITY_PRIVATE,notification.visibility);
            assertEquals(PendingIntent.getActivity(context,2,
                    ReminderReceiver.notificationIntent(context,carId,immediate),
                    PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE),notification.contentIntent);
            assertNotNull(notification.getSmallIcon());
            // Repeated schedule checks must not bring a user's dismissed notification back.
            manager.cancel(immediate,1);
            SystemClock.sleep(500);
            ReminderReceiver.refresh(context).get(15,TimeUnit.SECONDS);
            assertNull("Dismissed reminder was duplicated",find(manager,immediate));
            if(exactAllowed){
                StatusBarNotification timed=waitForDelivery(manager,scheduled,45000);
                assertNotNull("Exact calendar alarm did not reach Android",timed);
            } else {
                // Approximate alarms have no promised delivery time; do not enforce an exact deadline.
                android.util.Log.i("MoeAvto","Exact alarms unavailable on this emulator; live due delivery checked");
            }
        }finally{
            try(GarageStore store=new GarageStore(context)){store.save(previous);}
            ReminderReceiver.refresh(context).get(15,TimeUnit.SECONDS);
            manager.cancel(immediate,1);
            manager.cancel(scheduled,1);
        }
    }
}
