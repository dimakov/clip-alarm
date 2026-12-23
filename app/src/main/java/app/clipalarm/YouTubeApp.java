package app.clipalarm;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;

/**
 * The YouTube app, for alarms that play there: whether the phone has it, playing a video in it,
 * pausing it.
 *
 * <p>YouTube takes no pause while it opens and loads a video: stopped in those seconds, the alarm
 * was over, and then the video began to play. So a pause then waits for the video to start.
 */
final class YouTubeApp {
    private static final String PACKAGE = "com.google.android.youtube";
    /** A video starts within this of being opened (13 s at the slowest on the emulator), or not by itself. */
    private static final long LOADING_MILLIS = 30_000;
    /** The alarm screen's own player is quiet within this of handing its video over. */
    private static final long HANDOVER_MILLIS = 1_000;

    private final Context context;
    private final AudioManager audio;
    /** When a video was last opened (elapsed real time). */
    private long openedAt;
    /** Waits for a video that was still loading as it was to pause; null when nothing does. */
    private MediaWatch late;
    /** What {@link #whenPaused} runs after that wait. */
    private Runnable afterLate;

    YouTubeApp(Context context) {
        this.context = context;
        audio = context.getSystemService(AudioManager.class);
    }

    static boolean installed(Context context) {
        try {
            context.getPackageManager().getPackageInfo(PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /**
     * Opens {@code videoId} there at {@code seconds}: it plays with the account signed in to that
     * app (Premium: no ads). Android lets the app do so while it is on screen and the phone is
     * unlocked. False when the YouTube app is missing or did not start.
     */
    boolean play(String videoId, int seconds) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(VideoLink.watchUrl(videoId, seconds)))
                    .setPackage(PACKAGE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            openedAt = SystemClock.elapsedRealtime();
            return true;
        } catch (RuntimeException e) {
            Log.w(Scheduler.TAG, "YouTube app did not start", e);
            return false;
        }
    }

    /** Whether it plays by now. Android does not say whose the media is that plays; others have paused for the ring. */
    boolean playing() {
        return SystemClock.elapsedRealtime() - openedAt >= HANDOVER_MILLIS && MediaWatch.playing(audio);
    }

    /** Pauses it: now, or as soon as it plays the video it is still loading. */
    void pause() {
        boolean playing = playing();
        sendPause();
        long loading = openedAt + LOADING_MILLIS - SystemClock.elapsedRealtime();
        if (playing || loading <= 0) return;
        late = new MediaWatch(audio, true, loading, () -> {
            late = null;
            if (MediaWatch.playing(audio)) {
                Log.i(Scheduler.TAG, "the video started after the ring: paused");
                sendPause();
            }
            if (afterLate != null) afterLate.run();
        });
    }

    /** Runs {@code then} once no pause waits for a video to start: at once, most of the time. */
    void whenPaused(Runnable then) {
        if (late == null) {
            then.run();
        } else {
            afterLate = then;
        }
    }

    /** Another ring starts: a pause that still waits would hit its video. */
    void forgetPause() {
        if (late != null) late.cancel();
        late = null;
        afterLate = null;
    }

    /**
     * The pause key reaches its media session at once. Taking the audio focus for good also
     * pauses it, and keeps it paused, but Android first fades it out: on the Android 16 emulator it
     * played on for 2.4 s, at the media volume put back meanwhile.
     */
    private void sendPause() {
        long now = SystemClock.uptimeMillis();
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
        AudioFocusRequest grab = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .build();
        audio.requestAudioFocus(grab);
        audio.abandonAudioFocusRequest(grab);
    }
}
