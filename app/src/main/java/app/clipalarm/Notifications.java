package app.clipalarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/** The app's notification channels and its simple notices. */
final class Notifications {
    static final String CHANNEL_RINGING = "ringing";
    static final String CHANNEL_SNOOZED = "snoozed";
    static final String CHANNEL_MISSED = "missed";

    static final int ID_RINGING = 1;
    private static final int ID_SNOOZED_BASE = 10_000;
    private static final int ID_MISSED_BASE = 20_000;

    private Notifications() {}

    static void createChannels(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        NotificationChannel ringing = new NotificationChannel(
                CHANNEL_RINGING, context.getString(R.string.channel_ringing), NotificationManager.IMPORTANCE_HIGH);
        // The app plays the sound and vibrates itself, with the ramp.
        ringing.setSound(null, null);
        ringing.enableVibration(false);
        ringing.setBypassDnd(true);
        ringing.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        NotificationChannel snoozed = new NotificationChannel(
                CHANNEL_SNOOZED, context.getString(R.string.channel_snoozed), NotificationManager.IMPORTANCE_LOW);
        NotificationChannel missed = new NotificationChannel(
                CHANNEL_MISSED, context.getString(R.string.channel_missed), NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(ringing);
        nm.createNotificationChannel(snoozed);
        nm.createNotificationChannel(missed);
    }

    static PendingIntent openApp(Context context) {
        Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
    }

    /** "Missed alarm 07:00": a ring that was due while the phone was off or could not ring. */
    static void missed(Context context, Alarm alarm, long booked) {
        createChannels(context);
        String time = Format.time(context, Scheduler.atMillis(booked));
        String text = alarm.label.isEmpty() ? context.getString(R.string.missed_text) : alarm.label;
        notify(context, ID_MISSED_BASE + alarm.id, new Notification.Builder(context, CHANNEL_MISSED)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.missed_title, time))
                .setContentText(text)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build());
    }

    /** "Alarm 07:00 could not ring": Android did not let the app start ringing. */
    static void couldNotRing(Context context, Alarm alarm) {
        createChannels(context);
        notify(context, ID_MISSED_BASE + alarm.id, new Notification.Builder(context, CHANNEL_MISSED)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.could_not_ring_title,
                        Format.time(context, alarm.hour, alarm.minute)))
                .setContentText(context.getString(R.string.could_not_ring_text))
                .setStyle(new Notification.BigTextStyle().bigText(context.getString(R.string.could_not_ring_text)))
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build());
    }

    /** "Stopped after 10 minutes": the ring limit ended an alarm nobody stopped. */
    static void stoppedByLimit(Context context, Alarm alarm, int minutes) {
        createChannels(context);
        notify(context, ID_MISSED_BASE + alarm.id, new Notification.Builder(context, CHANNEL_MISSED)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.limit_title,
                        Format.time(context, alarm.hour, alarm.minute)))
                .setContentText(context.getString(R.string.limit_text, minutes))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build());
    }

    static void cancelSnoozed(Context context, int alarmId) {
        context.getSystemService(NotificationManager.class).cancel(ID_SNOOZED_BASE + alarmId);
    }

    static int snoozedId(int alarmId) {
        return ID_SNOOZED_BASE + alarmId;
    }

    /**
     * Whether the ringing notification may open the alarm screen over the lock screen (Android
     * 14+ asks the user). Without it a ring on a locked phone stays a notification: the screen
     * stays dark, and the backup tone rings until the phone is unlocked and the alarm opened.
     */
    static boolean fullScreenAllowed(Context context) {
        return android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                || context.getSystemService(NotificationManager.class).canUseFullScreenIntent();
    }

    static void notify(Context context, int id, Notification notification) {
        try {
            context.getSystemService(NotificationManager.class).notify(id, notification);
        } catch (SecurityException e) {
            // Notifications not allowed; the alarm list shows a warning for that.
        }
    }
}
