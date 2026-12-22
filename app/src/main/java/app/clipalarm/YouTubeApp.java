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

/** The YouTube app, for alarms that play there: whether the phone has it, playing a video in it, pausing it. */
final class YouTubeApp {
    private static final String PACKAGE = "com.google.android.youtube";

    private YouTubeApp() {}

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
    static boolean play(Context context, String videoId, int seconds) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(VideoLink.watchUrl(videoId, seconds)))
                    .setPackage(PACKAGE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            Log.w(Scheduler.TAG, "YouTube app did not start", e);
            return false;
        }
    }

    /**
     * Pauses it. The pause key reaches its media session at once. Taking the audio focus for good
     * also pauses it, and keeps it paused, but Android first fades it out: on the Android 16
     * emulator it played on for 2.4 s, at the media volume put back meanwhile.
     */
    static void pause(Context context) {
        AudioManager audio = context.getSystemService(AudioManager.class);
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
