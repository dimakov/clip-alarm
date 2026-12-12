package app.clipalarm;

import android.content.Context;
import android.util.Log;
import java.time.ZonedDateTime;

/** What happens when a booked ring comes due: book the next one, then ring or leave a notice. */
final class Ringer {
    private Ringer() {}

    /**
     * Handles the booked ring of {@code alarm} at {@code booked} (epoch ms), delivered by
     * AlarmManager or found passed after a reboot. Rings when it is at most
     * {@link Schedule#CATCH_UP_MILLIS} late, otherwise posts a "missed" notice.
     */
    static void onDue(Context context, Alarm alarm, long booked) {
        long now = System.currentTimeMillis();
        if (!alarm.enabled && alarm.snoozedUntil == 0) {
            // Switched off after this ring was booked.
            Log.i(Scheduler.TAG, "alarm " + alarm.id + " is off, not ringing");
            Scheduler.schedule(context, alarm, ZonedDateTime.now());
            return;
        }
        alarm.snoozedUntil = 0;
        if (!alarm.repeats()) alarm.enabled = false;
        AlarmStore.save(context, alarm);
        Notifications.cancelSnoozed(context, alarm.id);

        // Book the next ring from after this one, so a ring delivered a moment early cannot
        // book the same minute again.
        Scheduler.schedule(context, alarm, Scheduler.atMillis(Math.max(now, booked)).plusSeconds(1));

        if (Schedule.ringsLate(booked, now)) {
            Log.i(Scheduler.TAG, "alarm " + alarm.id + " rings, " + (now - booked) + " ms after its time");
            ring(context, alarm);
        } else {
            Log.i(Scheduler.TAG, "alarm " + alarm.id + " missed by " + (now - booked) + " ms");
            Notifications.missed(context, alarm, booked);
        }
    }

    private static void ring(Context context, Alarm alarm) {
        // Ringing comes in the next step; for now the ring is only logged.
    }
}
