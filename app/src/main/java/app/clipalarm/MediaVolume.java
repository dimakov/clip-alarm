package app.clipalarm;

import android.annotation.SuppressLint;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import java.util.List;

/**
 * The phone's media volume while rings set it: the first {@link #set} saves the phone's own, and
 * {@link #putBack} restores it once the ring's video has gone quiet, and once it can be set.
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
 * <p>Some rings end where the volume cannot be set. Each output has its own media volume, and
 * only the one media plays on can be set: after headphones connected mid-ring, the speaker's
 * would land on the headphones. And while Do Not Disturb silences media, Android ignores a new
 * media volume without a word. Then the saved volume waits, and goes back when an output comes
 * or goes or Do Not Disturb changes and it can: while the app runs, which Android may end.
 *
 * <p>Static, main thread only: the volume is the phone's, and the service that set it stops as
 * the ring ends, before the wait does. A ring that sets the volume during a wait ends the wait
 * and keeps the saved volume, which is still the phone's own.
 */
final class MediaVolume {
    static final long QUIET_WAIT_MILLIS = 3_000;
    /** Media moves to an output a moment after the output list changes. */
    private static final long SETTLE_MILLIS = 500;

    /** The phone's own media volume step while a ring has changed it; -1 when none has. */
    private static int saved = -1;
    /** The output {@link #saved} belongs to ({@link MediaOutput#routeId}). */
    private static int savedRoute;
    /** When putBack was asked for, for the log. */
    private static long putBackSince;
    // The waits hold the application context, which lives as long as the process: no leak.
    /** Waiting for the ring's video to go quiet; null when not. */
    @SuppressLint("StaticFieldLeak")
    private static QuietWait quietWait;
    /** Waiting for the volume to be settable again; null when not. */
    @SuppressLint("StaticFieldLeak")
    private static SettableWait settableWait;

    private MediaVolume() {}

    /** Sets media volume step {@code index}, saving the phone's own the first time. */
    static void set(Context context, int index) {
        endWaits();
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

    /** Puts the phone's own media volume back once no media plays and it can be set. */
    static void putBack(Context context) {
        if (saved < 0 || quietWait != null || settableWait != null) return;
        Context app = context.getApplicationContext();
        AudioManager audio = app.getSystemService(AudioManager.class);
        putBackSince = SystemClock.elapsedRealtime();
        if (mediaPlaying(audio.getActivePlaybackConfigurations())) {
            quietWait = new QuietWait(app, audio);
        } else {
            restore(app, audio);
        }
    }

    private static void endWaits() {
        if (quietWait != null) quietWait.cancel();
        quietWait = null;
        if (settableWait != null) settableWait.cancel();
        settableWait = null;
    }

    /** Sets the saved volume, or waits until it can be set. */
    private static void restore(Context app, AudioManager audio) {
        if (saved < 0) return;
        String blocked = MediaOutput.routeId(audio) != savedRoute ? "media plays on another output"
                : MediaOutput.now(app).hearing == MediaOutput.Hearing.SILENCED ? "Do Not Disturb silences media"
                : null;
        if (blocked != null) {
            if (settableWait == null) {
                Log.i(Scheduler.TAG, "media volume goes back later: " + blocked);
                settableWait = new SettableWait(app, audio);
            }
            return;
        }
        endWaits();
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, saved, 0);
            Log.i(Scheduler.TAG, "media volume back to step " + saved + " after "
                    + (SystemClock.elapsedRealtime() - putBackSince) + " ms");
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
        private final Context app;
        private final AudioManager audio;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final PowerManager.WakeLock wakeLock;

        QuietWait(Context app, AudioManager audio) {
            this.app = app;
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
            if (quietWait != this) return;
            cancel();
            quietWait = null;
            restore(app, audio);
        }

        /** Stops waiting; the playback callbacks and the time limit go with the handler's queue. */
        void cancel() {
            handler.removeCallbacksAndMessages(null);
            audio.unregisterAudioPlaybackCallback(this);
            if (wakeLock.isHeld()) wakeLock.release();
        }
    }

    /**
     * Tries again whenever an output comes or goes, or Do Not Disturb changes: the events that
     * can make the saved volume settable. Holds no wake lock; each event wakes the app.
     */
    private static final class SettableWait extends AudioDeviceCallback {
        private final Context app;
        private final AudioManager audio;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final Runnable retry;
        private final BroadcastReceiver dnd = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                later();
            }
        };

        SettableWait(Context app, AudioManager audio) {
            this.app = app;
            this.audio = audio;
            retry = () -> restore(app, audio);
            audio.registerAudioDeviceCallback(this, handler);
            IntentFilter filter = new IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.registerReceiver(dnd, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                app.registerReceiver(dnd, filter);
            }
        }

        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
            later();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
            later();
        }

        private void later() {
            handler.removeCallbacks(retry);
            handler.postDelayed(retry, SETTLE_MILLIS);
        }

        void cancel() {
            handler.removeCallbacksAndMessages(null);
            audio.unregisterAudioDeviceCallback(this);
            app.unregisterReceiver(dnd);
        }
    }
}
