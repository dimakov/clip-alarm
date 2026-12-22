package app.clipalarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * The app's two notifications: the ringing one, which Android asks of a service that rings from
 * the background and which opens the alarm screen, and "could not ring", for when Android refuses
 * that service. Everything else is on the app's own screens: a snoozed ring in the alarm list, a
 * missed one in Settings' report of the last alarm.
 */
final class Notifications {
    static final String CHANNEL_RINGING = "ringing";
    private static final String CHANNEL_COULD_NOT_RING = "could_not_ring";

    static final int ID_RINGING = 1;
    private static final int ID_COULD_NOT_RING_BASE = 20_000;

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
        nm.createNotificationChannel(ringing);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL_COULD_NOT_RING,
                context.getString(R.string.channel_could_not_ring), NotificationManager.IMPORTANCE_DEFAULT));
        // Up to 0.13 there were "Snoozed until…" and "Missed alarm" notices.
        nm.deleteNotificationChannel("snoozed");
        nm.deleteNotificationChannel("missed");
    }

    /**
     * For a foreground service that runs only a moment, with nothing to ring. Android 12 and later
     * hold it back for 10 s, so it never shows.
     */
    static Notification unseen(Context context) {
        Notification.Builder b = new Notification.Builder(context, CHANNEL_RINGING)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.app_name));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED);
        }
        return b.build();
    }

    /**
     * "Alarm 07:00 could not ring": Android did not let the app start ringing. Its sound is the
     * only one the app can still make then.
     */
    static void couldNotRing(Context context, Alarm alarm) {
        createChannels(context);
        String text = context.getString(R.string.could_not_ring_text);
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE);
        notify(context, ID_COULD_NOT_RING_BASE + alarm.id, new Notification.Builder(context, CHANNEL_COULD_NOT_RING)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.could_not_ring_title,
                        Format.time(context, alarm.hour, alarm.minute)))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }

    /**
     * Whether the ringing notification may open the alarm screen over the lock screen (Android
     * 14+ asks the user). Without it a ring on a locked phone stays a notification: the screen
     * stays dark, and the backup tone rings until the phone is unlocked and the alarm opened.
     */
    static boolean fullScreenAllowed(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE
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
