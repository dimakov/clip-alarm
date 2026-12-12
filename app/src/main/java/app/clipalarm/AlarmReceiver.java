package app.clipalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Receives an alarm's booked ring from AlarmManager and hands it to {@link Ringer}.
 * Direct-boot aware, so it works before the first unlock after a reboot.
 */
public class AlarmReceiver extends BroadcastReceiver {
    static final String ACTION_CANCEL_SNOOZE = "app.clipalarm.action.CANCEL_SNOOZE";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_CANCEL_SNOOZE.equals(intent.getAction())) {
            cancelSnooze(context, intent.getIntExtra(Scheduler.EXTRA_ID, 0));
            return;
        }
        if (!Scheduler.ACTION_FIRE.equals(intent.getAction())) return;
        int id = intent.getIntExtra(Scheduler.EXTRA_ID, 0);
        long time = intent.getLongExtra(Scheduler.EXTRA_TIME, 0);
        Alarm alarm = AlarmStore.get(context, id);
        if (alarm == null) return;
        // Only the ring that is booked now: a delivery for an older booking (already handled
        // after a reboot or clock change, or replaced by an edit) is dropped, so nothing rings twice.
        if (time == 0 || time != AlarmStore.booked(context, id)) {
            Log.i(Scheduler.TAG, "alarm " + id + ": stale delivery for " + time + ", ignored");
            return;
        }
        Ringer.onDue(context, alarm, time);
    }

    private static void cancelSnooze(Context context, int id) {
        Notifications.cancelSnoozed(context, id);
        Alarm alarm = AlarmStore.get(context, id);
        if (alarm == null || alarm.snoozedUntil == 0) return;
        alarm.snoozedUntil = 0;
        AlarmStore.save(context, alarm);
        Scheduler.schedule(context, alarm, java.time.ZonedDateTime.now());
        Log.i(Scheduler.TAG, "alarm " + id + ": snooze cancelled");
    }
}
