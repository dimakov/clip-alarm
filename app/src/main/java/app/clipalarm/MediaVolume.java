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
 * The phone's media volume while rings set it: the first {@link #set} saves the phone's own, and
 * {@link #putBack} restores it once the ring's video has gone quiet.
 *
 * <p>The video plays on for a moment after the ring ends: WebView lets its sound out for up to
 * 0.25 s after the alarm screen destroys it (measured on the Android 16 emulator), and the YouTube
 * app pauses when it gets to the pause key. Put back at once, that moment plays at the phone's
 * own volume, which can be far above the alarm's. So putBack waits until Android lists no media
 * player playing, at most {@link #QUIET_WAIT_MILLIS}: long enough for the YouTube app to fade out
 * and pause on losing the audio focus (2.4 s on the emulator), should it miss the key. Android
 * lists only playing players to an app, and does not say whose they are: music from another app
 * makes it wait the most.
 *
 * <p>Static, main thread only: the volume is the phone's, and the service that set it stops as
 * the ring ends, before the wait does. A ring that sets the volume during the wait ends the wait
 * and keeps the saved volume, which is still the phone's own.
 */
final class MediaVolume {
    static final long QUIET_WAIT_MILLIS = 3_000;

    /** The phone's own media volume step while a ring has changed it; -1 when none has. */
    private static int saved = -1;
    /** The output {@link #saved} belongs to ({@link MediaOutput#routeId}): each has its own volume. */
    private static int savedRoute;
    /** The wait for quiet before {@link #saved} goes back; null when none is on. */
    private static QuietWait wait;

    private MediaVolume() {}

    /** Sets media volume step {@code index}, saving the phone's own the first time. */
    static void set(Context context, int index) {
        endWait();
        AudioManager audio = context.getSystemService(AudioManager.class);
        try {
            if (saved < 0) {
                saved = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                savedRoute = MediaOutput.routeId(audio);
            }
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0);
        } catch (SecurityException e) {
            Log.w(Scheduler.TAG, "cannot set media volume", e);
        }
    }

    /** Puts the phone's own media volume back, once no media plays. */
    static void putBack(Context context) {
        if (saved < 0 || wait != null) return;
        AudioManager audio = context.getSystemService(AudioManager.class);
        if (mediaPlaying(audio.getActivePlaybackConfigurations())) {
            wait = new QuietWait(context.getApplicationContext(), audio);
        } else {
            restore(audio, 0);
        }
    }

    private static void endWait() {
        if (wait == null) return;
        wait.cancel();
        wait = null;
    }

    private static void restore(AudioManager audio, long waitedMillis) {
        try {
            // Only the volume of the output media plays on can be set: on headphones connected
            // since, the speaker's would land on the headphones.
            if (MediaOutput.routeId(audio) == savedRoute) {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0);
                Log.i(Scheduler.TAG, "media volume back to step " + saved + " after " + waitedMillis + " ms");
            } else {
                Log.w(Scheduler.TAG, "media volume not put back: media plays on another output now");
            }
        } catch (SecurityException e) {
            Log.w(Scheduler.TAG, "cannot restore media volume", e);
        }
        saved = -1;
    }

    /** Whether a media player plays: an app is shown only the players that play. */
    private static boolean mediaPlaying(List<AudioPlaybackConfiguration> configs) {
        for (AudioPlaybackConfiguration c : configs) {
            if (c.getAudioAttributes().getUsage() == AudioAttributes.USAGE_MEDIA) return true;
        }
        return false;
    }

    /** Restores the volume when the media players stop, or after {@link #QUIET_WAIT_MILLIS}. */
    private static final class QuietWait extends AudioManager.AudioPlaybackCallback {
        private final AudioManager audio;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final PowerManager.WakeLock wakeLock;
        private final long since = SystemClock.elapsedRealtime();

        QuietWait(Context app, AudioManager audio) {
            this.audio = audio;
            // The phone may sleep as soon as the ring lets go of its wake lock, and the wait with it.
            wakeLock = app.getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClipAlarm:volume");
            wakeLock.acquire(QUIET_WAIT_MILLIS + 1_000);
            audio.registerAudioPlaybackCallback(this, handler);
            handler.postDelayed(this::done, QUIET_WAIT_MILLIS);
        }

        @Override
        public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
            if (!mediaPlaying(configs)) done();
        }

        private void done() {
            if (wait != this) return;
            endWait();
            restore(audio, SystemClock.elapsedRealtime() - since);
        }

        /** Stops waiting; the playback callbacks and the time limit go with the handler's queue. */
        void cancel() {
            handler.removeCallbacksAndMessages(null);
            audio.unregisterAudioPlaybackCallback(this);
            if (wakeLock.isHeld()) wakeLock.release();
        }
    }
}
