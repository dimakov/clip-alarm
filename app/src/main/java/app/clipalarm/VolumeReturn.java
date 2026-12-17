package app.clipalarm;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import java.util.List;

/**
 * Puts the phone's media volume back after a ring, once the ring's video has gone quiet.
 *
 * <p>The video plays on for a moment after the ring ends: WebView lets its sound out for up to
 * 0.25 s after the alarm screen destroys it (measured on the Android 16 emulator), and the YouTube
 * app pauses when it gets to the pause key. Put back at once, that moment plays at the phone's
 * own volume, which can be far above the alarm's. So this waits until Android lists no media
 * player playing, at most {@link #WAIT_MILLIS}: long enough for the YouTube app to fade out and
 * pause on losing the audio focus (2.4 s on the emulator), should it miss the key. Android lists
 * only playing players to an app, and does not say whose they are: music from another app makes
 * it wait the most.
 *
 * <p>One at a time, across service instances: the service stops as the ring ends, so the wait
 * belongs to no instance, and a ring that starts during it finishes it first ({@link #finishNow}).
 * Main thread only.
 */
final class VolumeReturn extends AudioManager.AudioPlaybackCallback implements Runnable {
    static final long WAIT_MILLIS = 3_000;

    private static VolumeReturn pending;

    private final AudioManager audio;
    private final int volume;
    private final int route;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final PowerManager.WakeLock wakeLock;
    private final long since = SystemClock.elapsedRealtime();
    private boolean listening;

    private VolumeReturn(Context context, int volume, int route) {
        Context app = context.getApplicationContext();
        this.audio = app.getSystemService(AudioManager.class);
        this.volume = volume;
        this.route = route;
        // The phone may sleep as soon as the ring lets go of its wake lock, and the wait with it.
        this.wakeLock = app.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClipAlarm:volume");
    }

    /** Puts media volume step {@code volume} back on output {@code route} once media is quiet. */
    static void start(Context context, int volume, int route) {
        finishNow();
        VolumeReturn r = new VolumeReturn(context, volume, route);
        pending = r;
        if (!mediaPlaying(r.audio.getActivePlaybackConfigurations())) {
            r.run();
            return;
        }
        r.wakeLock.acquire(WAIT_MILLIS + 1_000);
        r.audio.registerAudioPlaybackCallback(r, r.handler);
        r.listening = true;
        r.handler.postDelayed(r, WAIT_MILLIS);
    }

    /** Puts a volume still waiting back now, before a new ring takes the phone's. */
    static void finishNow() {
        if (pending != null) pending.run();
    }

    @Override
    public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
        if (!mediaPlaying(configs)) run();
    }

    /** Puts the volume back now; once. */
    @Override
    public void run() {
        if (pending != this) return;
        pending = null;
        handler.removeCallbacks(this);
        if (listening) audio.unregisterAudioPlaybackCallback(this);
        long waited = SystemClock.elapsedRealtime() - since;
        try {
            // Each output has its own media volume, and only the one media plays on can be set:
            // on headphones connected since, the speaker's would land on the headphones.
            if (MediaOutput.routeId(audio) == route) {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0);
                Log.i(Scheduler.TAG, "media volume back to step " + volume + " after " + waited + " ms");
            } else {
                Log.w(Scheduler.TAG, "media volume not put back: media plays on another output now");
            }
        } catch (SecurityException e) {
            Log.w(Scheduler.TAG, "cannot restore media volume", e);
        }
        if (wakeLock.isHeld()) wakeLock.release();
    }

    /** Whether a media player plays: an app is shown only the players that play. */
    private static boolean mediaPlaying(List<AudioPlaybackConfiguration> configs) {
        for (AudioPlaybackConfiguration c : configs) {
            if (c.getAudioAttributes().getUsage() == AudioAttributes.USAGE_MEDIA) return true;
        }
        return false;
    }
}
