package app.clipalarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.util.List;

/**
 * The phone's media volume while a ring sets it: {@link #set} keeps the phone's own the first
 * time, and {@link #putBack} restores it once the ring's video has gone quiet, and once it can
 * be set.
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
 * only the one media plays on can be set: headphones connected mid-ring put the speaker's out of
 * reach. And while Do Not Disturb silences media, Android ignores a new media volume without a
 * word. Then the app looks again every {@link #RETRY_MILLIS} the phone is awake, booked with
 * AlarmManager: Android freezes an app within seconds of its leaving the screen, and no callback
 * reaches it from then on. For the same reason the volume to put back is in the store, not here.
 *
 * <p>Android 17 also ignores a volume set by an app with nothing on screen and no foreground
 * service. So this belongs to {@link RingService}, which stays until the volume is back, and is
 * started again for one that goes back later ({@link #retry}).
 */
final class MediaVolume {
    static final String ACTION_RETRY = "app.clipalarm.action.RETRY_VOLUME";

    private static final long QUIET_WAIT_MILLIS = 3_000;
    private static final long RETRY_MILLIS = 30_000;

    /** The phone's own media volume step, while a ring's is set in its place. */
    private static final String KEY_OWN = "mediaVolumeOwn";
    /** The step the last ring set. */
    private static final String KEY_RING = "mediaVolumeRing";

    private final Context context;
    private final AudioManager audio;
    private final SharedPreferences store;
    /** Waiting for the ring's video to go quiet; null when not. */
    private QuietWait quietWait;

    MediaVolume(Context context) {
        this.context = context;
        audio = context.getSystemService(AudioManager.class);
        store = AlarmStore.prefs(context);
    }

    /**
     * A ring starts, or the service does to put a volume back: ends what the last ring left
     * waiting. The volume it kept stays the one to put back, unless the phone's is no longer
     * what that ring set: then it was chosen since.
     */
    void takeOver() {
        if (quietWait != null) quietWait.cancel();
        context.getSystemService(AlarmManager.class).cancel(retryIntent(context));
        if (store.contains(KEY_OWN) && settable(MediaOutput.now(context)) && step() != store.getInt(KEY_RING, -1)) {
            Log.i(Scheduler.TAG, "media volume changed since the last ring: step " + step() + " stays");
            store.edit().remove(KEY_OWN).apply();
        }
    }

    /** Sets media volume step {@code index}, keeping the phone's own the first time. */
    void set(int index) {
        SharedPreferences.Editor edit = store.edit();
        if (!store.contains(KEY_OWN)) edit.putInt(KEY_OWN, step());
        setStep(index);
        // Read back: the phone may allow less than was asked for (Samsung's media volume limit).
        edit.putInt(KEY_RING, step()).apply();
    }

    /**
     * The ring is over: puts the phone's own volume back once no media plays, or books another
     * try if it cannot be set, then runs {@code then}. Asked again meanwhile, the first goes on.
     */
    void putBack(Runnable then) {
        if (quietWait != null) return;
        if (store.contains(KEY_OWN) && mediaPlaying(audio.getActivePlaybackConfigurations())) {
            quietWait = new QuietWait(then);
        } else {
            restore();
            then.run();
        }
    }

    /** Puts back the volume a ring kept, if one did, or books another try if it cannot be set. */
    void restore() {
        int own = store.getInt(KEY_OWN, -1);
        if (own < 0) return;
        MediaOutput output = MediaOutput.now(context);
        if (!settable(output)) {
            Log.i(Scheduler.TAG, "media volume goes back later: " + output);
            bookRetry(context);
            return;
        }
        setStep(own);
        store.edit().remove(KEY_OWN).apply();
        Log.i(Scheduler.TAG, "media volume back to step " + own);
    }

    /** The booked look: once the volume can be set, the service puts it back. */
    static void retry(Context context) {
        if (settable(MediaOutput.now(context))) {
            RingService.putVolumeBack(context);
        } else {
            bookRetry(context);
        }
    }

    /** Rings set the speaker's volume: it can be set again when media plays there, unsilenced. */
    private static boolean settable(MediaOutput output) {
        return output.hearing == MediaOutput.Hearing.SPEAKER;
    }

    /** Not a wakeup: it waits for the phone to be awake, which is when its volume matters. */
    private static void bookRetry(Context context) {
        try {
            // Exact: only from such a booking may its receiver start the service.
            context.getSystemService(AlarmManager.class).setExact(AlarmManager.ELAPSED_REALTIME,
                    SystemClock.elapsedRealtime() + RETRY_MILLIS, retryIntent(context));
        } catch (SecurityException e) {
            // Exact alarms not allowed (Android 12): the next ring takes the volume up.
            Log.w(Scheduler.TAG, "media volume not put back", e);
        }
    }

    private static PendingIntent retryIntent(Context context) {
        return PendingIntent.getBroadcast(context, 0,
                new Intent(context, AlarmReceiver.class).setAction(ACTION_RETRY), PendingIntent.FLAG_IMMUTABLE);
    }

    private int step() {
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC);
    }

    private void setStep(int index) {
        try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0);
        } catch (SecurityException e) {
            Log.w(Scheduler.TAG, "cannot set media volume", e);
        }
    }

    /** Whether a media player plays: an app is shown only the players that play. */
    private static boolean mediaPlaying(List<AudioPlaybackConfiguration> configs) {
        for (AudioPlaybackConfiguration c : configs) {
            if (c.getAudioAttributes().getUsage() == AudioAttributes.USAGE_MEDIA) return true;
        }
        return false;
    }

    /** Restores the volume when the media players stop, or after {@link #QUIET_WAIT_MILLIS}. */
    private final class QuietWait extends AudioManager.AudioPlaybackCallback {
        private final Runnable then;
        private final long since = SystemClock.elapsedRealtime();
        private final Handler handler = new Handler(Looper.getMainLooper());

        QuietWait(Runnable then) {
            this.then = then;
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
            Log.i(Scheduler.TAG, "media quiet after " + (SystemClock.elapsedRealtime() - since) + " ms");
            restore();
            then.run();
        }

        void cancel() {
            quietWait = null;
            audio.unregisterAudioPlaybackCallback(this);
            handler.removeCallbacksAndMessages(null);
        }
    }
}
