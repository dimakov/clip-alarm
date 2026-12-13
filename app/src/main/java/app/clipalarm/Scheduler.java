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

/**
 * Puts each alarm's next ring into AlarmManager, or takes it out, and keeps the home-screen
 * widget ({@link NextAlarmWidget}) showing the soonest.
 */
final class Scheduler {
    static final String TAG = "ClipAlarm";
    static final String ACTION_FIRE = "app.clipalarm.action.FIRE";
    static final String EXTRA_ID = "app.clipalarm.extra.ID";
    static final String EXTRA_TIME = "app.clipalarm.extra.TIME";

    private Scheduler() {}

    /**
     * Books every alarm again: after a reboot or app update (the bookings are gone), a clock or
     * permission change, and whenever the app opens (a force stop removes them too).
     *
     * <p>A booking whose time has passed without ringing (the phone was off, the clock jumped,
     * or the delivery is still on its way) is booked again for that same time, which AlarmManager
     * fires at once. The ring then starts from an alarm broadcast, the one start Android allows
     * a media foreground service from the background (Android 15 refuses one from the boot
     * broadcast), and a delivery still on its way is replaced rather than doubled: the same
     * PendingIntent holds one booking. A passed ring too old to catch up goes to {@link
     * Ringer#onDue} directly, which leaves a "missed" notice and books the next one.
     */
    static void scheduleAll(Context context) {
        ZonedDateTime now = ZonedDateTime.now();
        long nowMillis = now.toInstant().toEpochMilli();
        for (Alarm a : AlarmStore.all(context)) {
            long booked = AlarmStore.booked(context, a.id);
            if (booked > 0 && booked <= nowMillis) {
                if (Schedule.ringsLate(booked, nowMillis)) {
                    Log.i(TAG, "alarm " + a.id + ": passed ring of " + booked + " delivered again");
                    book(context, a.id, booked);
                } else {
                    Ringer.onDue(context, a, booked);
                }
            } else {
                schedule(context, a, now);
            }
        }
    }

    /** Schedules {@code alarm}'s next ring after {@code after}, or cancels it when there is none. */
    static void schedule(Context context, Alarm alarm, ZonedDateTime after) {
        ZonedDateTime next = Schedule.next(alarm, after);
        if (next == null) {
            cancel(context, alarm.id);
            return;
        }
        book(context, alarm.id, next.toInstant().toEpochMilli());
    }

    /** Books alarm {@code id} to fire at {@code at} (epoch ms; one in the past fires at once). */
    private static void book(Context context, int id, long at) {
        AlarmManager am = context.getSystemService(AlarmManager.class);
        AlarmStore.setBooked(context, id, at);
        NextAlarmWidget.refresh(context);
        PendingIntent fire = firePending(context, id, at);
        try {
            // The one exact call that also fires in Doze and shows the alarm icon.
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPending(context, id)), fire);
        } catch (SecurityException e) {
            // Exact alarms not allowed (Android 12 with the permission revoked). An inexact
            // delivery may come late, and Android may refuse to start the ringing service from
            // it: then Ringer leaves a "could not ring" notice. The alarm list shows a warning
            // with a link to the setting.
            Log.w(TAG, "exact alarms not allowed, scheduling inexact", e);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, fire);
        }
    }

    /** Deletes alarm {@code id}: from the store first, so the widget (updated by the cancel) drops it. */
    static void delete(Context context, int id) {
        AlarmStore.delete(context, id);
        cancel(context, id);
        Notifications.cancelSnoozed(context, id);
    }

    static void cancel(Context context, int id) {
        context.getSystemService(AlarmManager.class).cancel(firePending(context, id, 0));
        AlarmStore.setBooked(context, id, 0);
        NextAlarmWidget.refresh(context);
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
