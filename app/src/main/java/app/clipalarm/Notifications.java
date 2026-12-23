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

    /** The group of the ringing notification once the alarm screen is up; nothing else is in it. */
    private static final String GROUP_QUIET = "ringing_quiet";

    /** Above the ringing service's, which are its count of rings. */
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
     * Whether the ringing notification may still open the alarm screen. Android does so only for
     * one of high importance, and lets the user turn its category down (silent, or no pop-up on
     * screen) or off by itself.
     */
    static boolean ringingOpensScreen(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        NotificationChannel ringing = nm.getNotificationChannel(CHANNEL_RINGING);
        return nm.areNotificationsEnabled()
                && (ringing == null || ringing.getImportance() >= NotificationManager.IMPORTANCE_HIGH);
    }

    /**
     * {@code alarm} rings: opens the alarm screen, with Snooze and Stop. {@code screenShown}: that
     * screen is up, so it need not be opened, and no heads-up may cover its clock (there is one
     * when the phone is in use, as for Test).
     */
    static Notification ringing(Context context, Alarm alarm, boolean screenShown) {
        PendingIntent screen = PendingIntent.getActivity(context, 0,
                new Intent(context, RingActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = new Notification.Builder(context, CHANNEL_RINGING)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(alarm.label.isEmpty() ? context.getString(R.string.ringing_title) : alarm.label)
                .setContentText(Format.time(context, alarm.hour, alarm.minute)
                        + (alarm.hasVideo() && !alarm.videoTitle.isEmpty() ? " · " + alarm.videoTitle : ""))
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(screen);
        if (screenShown) {
            // A group child that leaves alerting to its summary (there is none) is never a
            // heads-up, and Android takes down the heads-up it was. Dropping only the full-screen
            // intent is not enough: the heads-up stays until it is swiped away.
            b.setGroup(GROUP_QUIET).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY);
        } else {
            b.setFullScreenIntent(screen, true);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        if (alarm.snoozeMinutes > 0) {
            b.addAction(action(context, RingService.ACTION_SNOOZE,
                    context.getString(R.string.snooze_for, alarm.snoozeMinutes)));
        }
        // A "solve a sum" alarm stops only on its screen, once the sum is solved.
        if (!alarm.solveToStop) {
            b.addAction(action(context, RingService.ACTION_STOP, context.getString(R.string.stop)));
        }
        return b.build();
    }

    private static Notification.Action action(Context context, String action, String label) {
        PendingIntent service = PendingIntent.getService(context, action.hashCode(),
                new Intent(context, RingService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, label, service).build();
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
        Notification notice = new Notification.Builder(context, CHANNEL_COULD_NOT_RING)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(context.getString(R.string.could_not_ring_title,
                        Format.time(context, alarm.hour, alarm.minute)))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        context.getSystemService(NotificationManager.class).notify(ID_COULD_NOT_RING_BASE + alarm.id, notice);
    }
}
