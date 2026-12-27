package ru.ant16300.moeavto;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONObject;

public final class ReminderReceiver extends BroadcastReceiver {
    static final String CHANNEL = "vehicle_reminders";
    static final String OPEN_REMINDER = "ru.ant16300.moeavto.OPEN_REMINDER";
    private static final String ACTION = "ru.ant16300.moeavto.REMINDER_CHECK";
    private static final ExecutorService TASKS = Executors.newSingleThreadExecutor();

    static java.util.concurrent.Future<?> refresh(Context context) {
        Context application = context.getApplicationContext();
        return TASKS.submit(() -> check(application));
    }

    @Override public void onReceive(Context context, Intent intent) {
        PendingResult result = goAsync();
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            android.util.Log.i("MoeAvto", "Android boot completed; checking reminder schedule");
        }
        Context application = context.getApplicationContext();
        TASKS.execute(() -> {
            try {
                check(application);
            } finally {
                result.finish();
            }
        });
    }

    private static void check(Context context) {
        try (GarageStore store = new GarageStore(context)) {
            schedule(context, store.loadForReminders());
        } catch (RuntimeException error) {
            android.util.Log.e("MoeAvto", "Could not check reminders", error);
        }
    }

    private static void schedule(Context context, GarageStore.Snapshot snapshot) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        SharedPreferences delivered = context.getSharedPreferences("reminder_delivery", Context.MODE_PRIVATE);
        SharedPreferences.Editor changes = delivered.edit();
        Map<String, JSONObject> cars = new HashMap<>();
        for (int i = 0; i < snapshot.cars.length(); i++) {
            JSONObject car = snapshot.cars.optJSONObject(i);
            cars.put(car.optString("id"), car);
        }
        Map<String, String> due = new HashMap<>();
        long next = Long.MAX_VALUE, nextExact = Long.MAX_VALUE;
        long now = System.currentTimeMillis();
        boolean canNotify = notificationsAllowed(context);
        for (int i = 0; i < snapshot.notebook.length(); i++) {
            JSONObject note = snapshot.notebook.optJSONObject(i);
            if (MileageRules.enabled(note)) {
                note=MileageRules.notification(note,snapshot.events,now,java.time.ZoneId.systemDefault());
                if(note==null)continue;
            } else if (ExpiryRules.enabled(note)) {
                note=ExpiryRules.notification(note,java.time.ZoneId.systemDefault());
                if(note==null)continue;
            } else if (!ReminderRules.active(note) && !WorkPlans.notifies(note)) continue;
            JSONObject car = cars.get(note.optString("car"));
            if (car == null) continue;
            if (ReminderRules.isDue(note, car, now)) {
                String id = note.optString("id");
                String summary = note.optString("mileageSummary",note.optString("expirySummary",ReminderRules.summary(note)));
                String token = summary + ((note.has("expirySummary") || note.has("mileageSummary")) ? "|" + note.optLong("date") + "|" + note.optString("title") : "");
                due.put(id, token);
                if (canNotify && !token.equals(delivered.getString(id, ""))) {
                    notify(context, notifications, car, note, summary);
                    changes.putString(id, token);
                }
            } else {
                long time = note.optLong("date", Long.MAX_VALUE);
                if (usesExactTime(note))
                    nextExact = Math.min(nextExact, time);
                else next = Math.min(next, time);
            }
        }
        for (String id : delivered.getAll().keySet()) {
            if (!due.containsKey(id)) {
                notifications.cancel(id, 1);
                changes.remove(id);
            }
        }
        changes.apply();
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(ACTION);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 1, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent exact = PendingIntent.getBroadcast(context, 2, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.cancel(alarm);
        alarms.cancel(exact);
        if (nextExact != Long.MAX_VALUE) {
            if (canScheduleExact(context)) {
                try {
                    alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextExact, exact);
                } catch (SecurityException unavailable) {
                    // Revocation or platform restriction: keep an approximate reminder.
                    next = Math.min(next, nextExact);
                }
            } else next = Math.min(next, nextExact);
        }
        if (next != Long.MAX_VALUE)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
    }

    static boolean usesExactTime(JSONObject note) {
        return ReminderRules.active(note) && note.optLong("date", -1) >= 0;
    }

    static boolean canScheduleExact(Context context) {
        if (Build.VERSION.SDK_INT < 31) return true;
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    static boolean notificationsAllowed(Context context) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return false;
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static Intent notificationIntent(Context context,String carId,String reminderId) {
        android.net.Uri target=new android.net.Uri.Builder().scheme("moeavto").authority("reminder")
                .appendPath(carId).appendPath(reminderId).build();
        return new Intent(context,MainActivity.class).setAction(OPEN_REMINDER).setData(target)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static void notify(Context context, NotificationManager manager,
            JSONObject car, JSONObject note, String summary) {
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Напоминания об автомобиле", NotificationManager.IMPORTANCE_DEFAULT));
        manager.notify(note.optString("id"), 1, buildNotification(context, car, note, summary));
    }

    // The test exercises the same Notification object sent to Android.
    static Notification buildNotification(Context context, JSONObject car, JSONObject note, String summary) {
        Intent view = notificationIntent(context,car.optString("id"),note.optString("id"));
        PendingIntent tap = PendingIntent.getActivity(context, 2, view,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(note.optString("title"))
                .setContentText(car.optString("name") + " · " + summary)
                .setContentIntent(tap)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .build();
    }
}
