package app.clipalarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * What happens when a booked ring comes due: book the next one, then ring, or report it missed.
 * And when the app dies while it rings: ring again.
 */
final class Ringer {
    static final String ACTION_GUARD = "app.clipalarm.action.GUARD";
    private static final long GUARD_MILLIS = 30_000;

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
            Scheduler.cancel(context, alarm.id);
            return;
        }
        alarm.comeDue(booked);
        // The next ring is booked from after this one, so a ring delivered a moment early cannot
        // book the same minute again.
        ZonedDateTime after = Instant.ofEpochMilli(Math.max(now, booked)).atZone(ZoneId.systemDefault()).plusSeconds(1);
        Scheduler.save(context, alarm, after);

        if (Schedule.ringsLate(booked, now)) {
            Log.i(Scheduler.TAG, "alarm " + alarm.id + " rings, " + (now - booked) + " ms after its time");
            ring(context, alarm, Ring.Kind.DUE);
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

    private static void ring(Context context, Alarm alarm, Ring.Kind kind) {
        holdAwake(context);
        try {
            RingService.ring(context, alarm, kind);
        } catch (RuntimeException e) {
            // Android refused to start the ringing service (from an inexact delivery, say).
            Log.w(Scheduler.TAG, "alarm " + alarm.id + " could not start ringing", e);
            couldNotRing(context, alarm);
            releaseAwake();
        }
    }

    /**
     * Books alarm {@code id}, which rings now, to ring again in {@link #GUARD_MILLIS}. The ringing
     * service moves this ahead for as long as it lives, so it comes due only when the app died with
     * the ring: a crash, or an update of the app or of WebView, which end the app.
     */
    static void guard(Context context, int id) {
        try {
            context.getSystemService(AlarmManager.class).setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + GUARD_MILLIS, guardIntent(context, id));
        } catch (SecurityException e) {
            Log.w(Scheduler.TAG, "exact alarms not allowed: the ring has no guard", e); // Android 12
        }
    }

    /** The ring is over as it should be. */
    static void unguard(Context context) {
        context.getSystemService(AlarmManager.class).cancel(guardIntent(context, 0));
    }

    /** The guard of alarm {@code id}'s ring came due. */
    static void onGuard(Context context, int id) {
        Alarm alarm = AlarmStore.get(context, id);
        if (alarm == null || RingService.current() != null) return;
        Log.w(Scheduler.TAG, "the app stopped while alarm " + id + " rang: ringing again");
        ring(context, alarm, Ring.Kind.AGAIN);
    }

    private static PendingIntent guardIntent(Context context, int id) {
        return PendingIntent.getBroadcast(context, 0,
                new Intent(context, AlarmReceiver.class).setAction(ACTION_GUARD).putExtra(Scheduler.EXTRA_ID, id),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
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
