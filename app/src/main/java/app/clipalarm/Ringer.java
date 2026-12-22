package app.clipalarm;

import android.content.Context;
import android.os.PowerManager;
import android.util.Log;
import java.time.ZonedDateTime;

/** What happens when a booked ring comes due: book the next one, then ring, or report it missed. */
final class Ringer {
    private Ringer() {}

    /**
     * Handles the booked ring of {@code alarm} at {@code booked} (epoch ms), delivered by
     * AlarmManager or found passed after a reboot. Rings when it is at most
     * {@link Schedule#CATCH_UP_MILLIS} late, otherwise Settings' last alarm says it was missed.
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

        // Book the next ring from after this one, so a ring delivered a moment early cannot
        // book the same minute again.
        Scheduler.schedule(context, alarm, Scheduler.atMillis(Math.max(now, booked)).plusSeconds(1));

        if (Schedule.ringsLate(booked, now)) {
            Log.i(Scheduler.TAG, "alarm " + alarm.id + " rings, " + (now - booked) + " ms after its time");
            ring(context, alarm);
        } else {
            Log.i(Scheduler.TAG, "alarm " + alarm.id + " missed by " + (now - booked) + " ms");
            RingReport.missed(context, alarm, booked);
        }
    }

    /**
     * AlarmManager keeps the phone awake only until the broadcast returns, and the service
     * starts after that: this lock covers the gap, until {@link RingService} holds its own.
     */
    private static PowerManager.WakeLock starting;

    private static void ring(Context context, Alarm alarm) {
        holdAwake(context);
        try {
            RingService.ring(context, alarm.id);
        } catch (RuntimeException e) {
            // Android refused to start the ringing service (from an inexact delivery, say).
            Log.w(Scheduler.TAG, "alarm " + alarm.id + " could not start ringing", e);
            couldNotRing(context, alarm);
            releaseAwake();
        }
    }

    /** Android did not let {@code alarm} ring: a notice in its place, which at least makes a sound. */
    static void couldNotRing(Context context, Alarm alarm) {
        RingReport.couldNotRing(context, alarm);
        Notifications.couldNotRing(context, alarm);
    }

    private static synchronized void holdAwake(Context context) {
        if (starting == null) {
            starting = context.getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClipAlarm:starting");
            starting.setReferenceCounted(false);
        }
        starting.acquire(30_000);
    }

    /** Called once the ringing service holds its own wake lock, or will not ring. */
    static synchronized void releaseAwake() {
        if (starting != null && starting.isHeld()) starting.release();
    }
}
