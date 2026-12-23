package app.clipalarm;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;

/**
 * The YouTube app, for alarms that play there: whether the phone has it, playing a video in it,
 * pausing it.
 *
 * <p>YouTube takes no pause while it opens and loads a video, nor always in the moment the video
 * starts: stopped in those seconds, the alarm was over, and then the video played. So the app
 * looks on after such a pause, and pauses the video once more for as long as it plays.
 */
final class YouTubeApp {
    private static final String PACKAGE = "com.google.android.youtube";
    /** A video starts within this of being opened (13 s at the slowest on the emulator), or not by itself. */
    private static final long LOADING_MILLIS = 30_000;
    /** The alarm screen's own player is quiet within this of handing its video over. */
    private static final long HANDOVER_MILLIS = 1_000;
    /** A video that started late has taken its pause once nothing has played for this long. */
    private static final long HELD_MILLIS = 2_000;
    private static final long LOOK_MILLIS = 250;
    /** A video that does not play this long after it was opened gets the play button, and again after as long. */
    private static final long PRESS_PLAY_MILLIS = 2_500;

    private final Context context;
    private final AudioManager audio;
    private final Handler handler = new Handler(Looper.getMainLooper());
    /** When a video was last opened (elapsed real time). */
    private long openedAt;
    /** Until when the app looks after a video that was still loading as it was to pause; 0: it does not. */
    private long lookUntil;
    /** What {@link #whenPaused} runs after that. */
    private Runnable afterwards;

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
            handler.postDelayed(this::pressPlay, PRESS_PLAY_MILLIS);
            return true;
        } catch (RuntimeException e) {
            Log.w(Scheduler.TAG, "YouTube app did not start", e);
            return false;
        }
    }

    /**
     * YouTube shows a video that it has open already the way it was left: paused, say since the
     * alarm was snoozed. A play button, as of headphones, starts it, and changes nothing for one
     * that is still loading. It goes to YouTube alone: Android's own would start whichever app
     * played last, music from last night, say.
     */
    private void pressPlay() {
        if (playing() || SystemClock.elapsedRealtime() - openedAt > LOADING_MILLIS) return;
        Log.i(Scheduler.TAG, "play button to the YouTube app");
        for (int action : new int[] {KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            context.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON)
                    .setPackage(PACKAGE)
                    .putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY)));
        }
        handler.postDelayed(this::pressPlay, PRESS_PLAY_MILLIS);
    }

    /** Whether it plays by now. Android does not say whose the media is that plays; others have paused for the ring. */
    boolean playing() {
        return SystemClock.elapsedRealtime() - openedAt >= HANDOVER_MILLIS && MediaWatch.playing(audio);
    }

    /** Pauses it: now, and also when it plays the video it may still be loading. */
    void pause() {
        handler.removeCallbacksAndMessages(null);
        boolean loading = !playing();
        sendPause();
        if (!loading) return;
        lookUntil = openedAt + LOADING_MILLIS;
        look();
    }

    /** Pauses the video if it plays by now, and looks again until that has held, or until none is to be expected. */
    private void look() {
        long now = SystemClock.elapsedRealtime();
        if (MediaWatch.playing(audio)) {
            Log.i(Scheduler.TAG, "the video started after the ring: paused");
            sendPause();
            lookUntil = Math.min(openedAt + LOADING_MILLIS, now + HELD_MILLIS);
        }
        if (now < lookUntil) {
            handler.postDelayed(this::look, LOOK_MILLIS);
            return;
        }
        lookUntil = 0;
        if (afterwards != null) afterwards.run();
    }

    /** Runs {@code then} once no late video is looked after: at once, most of the time. */
    void whenPaused(Runnable then) {
        if (lookUntil == 0) {
            then.run();
        } else {
            afterwards = then;
        }
    }

    /** Another ring starts: a late pause would hit its video. */
    void forgetPause() {
        handler.removeCallbacksAndMessages(null);
        lookUntil = 0;
        afterwards = null;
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
