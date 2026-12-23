package app.clipalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Receives what the app booked with AlarmManager: an alarm's ring and the guard of one that rings,
 * which it hands to {@link Ringer}, and another look at a volume that could not go back ({@link
 * MediaVolume}). Direct-boot aware, so it works before the first unlock after a reboot.
 */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int id = intent.getIntExtra(Scheduler.EXTRA_ID, 0);
        switch (String.valueOf(intent.getAction())) {
            case Scheduler.ACTION_FIRE:
                fire(context, intent, id);
                break;
            case Ringer.ACTION_GUARD:
                Ringer.onGuard(context, id);
                break;
            case MediaVolume.ACTION_RETRY:
                MediaVolume.retry(context);
                break;
            default:
                break;
        }
    }

    private static void fire(Context context, Intent intent, int id) {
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
