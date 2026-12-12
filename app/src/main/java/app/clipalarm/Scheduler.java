package app.clipalarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;

/** Puts each alarm's next ring into AlarmManager, or takes it out. */
final class Scheduler {
    static final String TAG = "ClipAlarm";
    static final String ACTION_FIRE = "app.clipalarm.action.FIRE";
    static final String EXTRA_ID = "app.clipalarm.extra.ID";
    static final String EXTRA_TIME = "app.clipalarm.extra.TIME";

    private Scheduler() {}

    /** The app opened: AlarmManager still holds the bookings. */
    static final int REASON_APP_OPENED = 0;
    /** Reboot or app update: bookings may be gone, and rings may have passed meanwhile. */
    static final int REASON_BOOT = 1;
    /** The clock, time zone or exact-alarm permission changed. */
    static final int REASON_CHANGE = 2;

    /**
     * Books every alarm again. A booking whose time has passed without ringing (the phone was
     * off, or the clock jumped) is handed to {@link Ringer#onDue}, which rings it if it is
     * recent and otherwise leaves a "missed" notice. When the app opens, a booking that has only
     * just passed is left alone: AlarmManager is about to deliver it, and rebooking would
     * cancel it.
     */
    static void scheduleAll(Context context, int reason) {
        ZonedDateTime now = ZonedDateTime.now();
        long nowMillis = now.toInstant().toEpochMilli();
        for (Alarm a : AlarmStore.all(context)) {
            long booked = AlarmStore.booked(context, a.id);
            if (booked > 0 && booked <= nowMillis) {
                if (reason == REASON_APP_OPENED && nowMillis - booked < Schedule.DELIVERY_GRACE_MILLIS) continue;
                Ringer.onDue(context, a, booked);
            } else {
                schedule(context, a, now);
            }
        }
    }

    /** Schedules {@code alarm}'s next ring after {@code after}, or cancels it when there is none. */
    static void schedule(Context context, Alarm alarm, ZonedDateTime after) {
        ZonedDateTime next = Schedule.next(alarm, after);
        AlarmManager am = context.getSystemService(AlarmManager.class);
        if (next == null) {
            am.cancel(firePending(context, alarm.id, 0));
            AlarmStore.setBooked(context, alarm.id, 0);
            return;
        }
        long at = next.toInstant().toEpochMilli();
        AlarmStore.setBooked(context, alarm.id, at);
        PendingIntent fire = firePending(context, alarm.id, at);
        try {
            // The one exact call that also fires in Doze and shows the alarm icon.
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPending(context, alarm.id)), fire);
        } catch (SecurityException e) {
            // Exact alarms not allowed (Android 12 with the permission revoked): still ring,
            // possibly late. The alarm list shows a warning with a link to the setting.
            Log.w(TAG, "exact alarms not allowed, scheduling inexact", e);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire);
        }
    }

    static void cancel(Context context, int id) {
        context.getSystemService(AlarmManager.class).cancel(firePending(context, id, 0));
        AlarmStore.setBooked(context, id, 0);
    }

    static boolean canScheduleExact(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        return context.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    /** The soonest ring among {@code alarms}, or null. */
    static ZonedDateTime soonest(List<Alarm> alarms, ZonedDateTime now) {
        ZonedDateTime best = null;
        for (Alarm a : alarms) {
            ZonedDateTime next = Schedule.next(a, now);
            if (next != null && (best == null || next.isBefore(best))) best = next;
        }
        return best;
    }

    static ZonedDateTime atMillis(long millis) {
        return Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault());
    }

    private static PendingIntent firePending(Context context, int id, long at) {
        Intent intent = new Intent(context, AlarmReceiver.class)
                .setAction(ACTION_FIRE)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_TIME, at);
        return PendingIntent.getBroadcast(
                context, id, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static PendingIntent showPending(Context context, int id) {
        Intent intent = new Intent(context, EditActivity.class)
                .putExtra(EditActivity.EXTRA_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(
                context, id, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
