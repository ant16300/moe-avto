package ru.ant16300.moeavto;

import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

/** Ask only from the user's reminder-creation flow, not on launch or a notification tap. */
final class ReminderPermissions {
    private static final String PREFS = "reminder_permission_offers";
    private static final String NOTIFICATION_OFFER = "notification_offered";
    private static final String EXACT_OFFER = "exact_offered";

    private ReminderPermissions() {}

    private static SharedPreferences prefs(MainActivity activity) {
        return activity.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE);
    }

    static void renderStatus(MainActivity activity, boolean hasTimedReminder) {
        if (!ReminderReceiver.notificationsAllowed(activity)) {
            activity.label("Уведомления выключены. Напоминания сохранены, но Android их не покажет.", 14);
            activity.button("Разрешить уведомления", () -> openNotifications(activity, hasTimedReminder));
        } else if (hasTimedReminder && !ReminderReceiver.canScheduleExact(activity)) {
            activity.label("Точные напоминания не разрешены. По времени возможна задержка.", 14);
            activity.button("Настроить точные напоминания", () -> openExact(activity));
        }
    }

    static void afterSave(MainActivity activity, boolean timed) {
        if (!ReminderReceiver.notificationsAllowed(activity)) {
            if (prefs(activity).getBoolean(NOTIFICATION_OFFER, false)) return;
            prefs(activity).edit().putBoolean(NOTIFICATION_OFFER, true).apply();
            new AlertDialog.Builder(activity).setTitle("Не пропустите напоминание")
                    .setMessage("Разрешите уведомления, чтобы получить напоминание о вашем автомобиле. Если не хотите, запись всё равно сохранится.")
                    .setNegativeButton("Позже", null)
                    .setPositiveButton("Разрешить", (dialog, which) -> openNotifications(activity, timed))
                    .show();
        } else if (timed) {
            offerExact(activity);
        }
    }

    private static void openNotifications(MainActivity activity, boolean timed) {
        if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            boolean requested = prefs(activity).getBoolean("runtime_notification_requested", false);
            if (!requested || activity.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                prefs(activity).edit().putBoolean("runtime_notification_requested", true).apply();
                activity.pendingExactReminderOffer = timed;
                activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 23);
                return;
            }
        }
        try {
            activity.refreshReminderStatusOnResume = true;
            NotificationManager manager = activity.getSystemService(NotificationManager.class);
            if (manager != null && manager.areNotificationsEnabled()
                    && manager.getNotificationChannel(ReminderReceiver.CHANNEL) != null) {
                activity.startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName())
                        .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderReceiver.CHANNEL));
            } else {
                activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName()));
            }
        } catch (RuntimeException error) {
            activity.refreshReminderStatusOnResume = false;
            Toast.makeText(activity, "Откройте настройки приложения в Android.", Toast.LENGTH_LONG).show();
        }
    }

    static void offerExact(MainActivity activity) {
        if (Build.VERSION.SDK_INT < 31 || ReminderReceiver.canScheduleExact(activity)
                || prefs(activity).getBoolean(EXACT_OFFER, false)) return;
        prefs(activity).edit().putBoolean(EXACT_OFFER, true).apply();
        new AlertDialog.Builder(activity).setTitle("Напоминания по времени")
                .setMessage("Android может задерживать напоминания. Если хотите получать их в выбранное время, разрешите точные напоминания. Без разрешения они останутся приблизительными.")
                .setNegativeButton("Позже", null)
                .setPositiveButton("Настроить", (dialog, which) -> openExact(activity))
                .show();
    }

    private static void openExact(MainActivity activity) {
        if (Build.VERSION.SDK_INT < 31 || ReminderReceiver.canScheduleExact(activity)) return;
        try {
            activity.refreshReminderStatusOnResume = true;
            activity.startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + activity.getPackageName())));
        } catch (RuntimeException error) {
            activity.refreshReminderStatusOnResume = false;
            Toast.makeText(activity, "Разрешите точные напоминания в настройках Android.", Toast.LENGTH_LONG).show();
        }
    }
}
