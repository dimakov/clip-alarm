package app.clipalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import java.time.ZonedDateTime;

/**
 * Receives an alarm's ring time from AlarmManager and books the next ring.
 * Direct-boot aware, so it works before the first unlock after a reboot.
 */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Scheduler.ACTION_FIRE.equals(intent.getAction())) return;
        int id = intent.getIntExtra(Scheduler.EXTRA_ID, 0);
        long time = intent.getLongExtra(Scheduler.EXTRA_TIME, 0);
        Alarm alarm = AlarmStore.get(context, id);
        if (alarm == null) return;
        if (!alarm.enabled && alarm.snoozedUntil == 0) {
            // Switched off after this ring was booked.
            Log.i(Scheduler.TAG, "alarm " + id + " is off, not ringing");
            return;
        }
        Log.i(Scheduler.TAG, "alarm " + id + " rings");

        alarm.snoozedUntil = 0;
        if (!alarm.repeats()) alarm.enabled = false;
        AlarmStore.save(context, alarm);

        // Book the next ring from after this one, so a ring delivered a moment early cannot
        // book the same minute again.
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime after = time > 0 && Scheduler.atMillis(time).isAfter(now) ? Scheduler.atMillis(time) : now;
        Scheduler.schedule(context, alarm, after.plusSeconds(1));

        // Ringing comes in the next step; for now the ring is only logged.
    }
}
