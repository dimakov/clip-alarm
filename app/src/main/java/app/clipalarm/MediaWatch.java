package app.clipalarm;

import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Handler;
import android.os.Looper;
import java.util.List;

/**
 * Waits until media plays on the phone, or until none does. Android lists only the players that
 * play to an app, and does not say whose they are: any app's music counts.
 */
final class MediaWatch extends AudioManager.AudioPlaybackCallback {
    private final AudioManager audio;
    private final boolean playing;
    private final Runnable then;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean over;

    /**
     * Runs {@code then} once media plays ({@code playing}) or none does, also when that is so
     * already, and at the latest after {@code millis}.
     */
    MediaWatch(AudioManager audio, boolean playing, long millis, Runnable then) {
        this.audio = audio;
        this.playing = playing;
        this.then = then;
        audio.registerAudioPlaybackCallback(this, handler);
        handler.postDelayed(this::end, playing(audio) == playing ? 0 : millis);
    }

    static boolean playing(AudioManager audio) {
        return playing(audio.getActivePlaybackConfigurations());
    }

    private static boolean playing(List<AudioPlaybackConfiguration> configs) {
        for (AudioPlaybackConfiguration c : configs) {
            if (c.getAudioAttributes().getUsage() == AudioAttributes.USAGE_MEDIA) return true;
        }
        return false;
    }

    @Override
    public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) {
        if (playing(configs) == playing) end();
    }

    private void end() {
        if (over) return; // a change was on its way as this ended
        cancel();
        then.run();
    }

    /** Ends the wait without running anything. */
    void cancel() {
        over = true;
        audio.unregisterAudioPlaybackCallback(this);
        handler.removeCallbacksAndMessages(null);
    }
}
