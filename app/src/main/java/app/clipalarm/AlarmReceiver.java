package app.clipalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Receives what the app booked with AlarmManager: an alarm's ring, which it hands to {@link
 * Ringer}, and another look at a volume that could not go back ({@link MediaVolume}).
 * Direct-boot aware, so it works before the first unlock after a reboot.
 */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (MediaVolume.ACTION_RETRY.equals(intent.getAction())) {
            MediaVolume.retry(context);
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
}
