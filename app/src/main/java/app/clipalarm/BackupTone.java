package app.clipalarm;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.util.Log;

/**
 * The sound that plays when the video cannot: the tone chosen in Settings, else the phone's
 * alarm sound, else (when neither can be read, as before the first unlock) beeps made here.
 * On the alarm stream, so it rings with media muted. Looped; its gain follows the ramp.
 */
final class BackupTone {
    private static final int RATE = 44_100;

    private final Context context;
    private final String chosen;
    private MediaPlayer player;
    private AudioTrack beeps;
    private AudioFocusRequest focus;

    BackupTone(Context context, String chosenUri) {
        this.context = context;
        this.chosen = chosenUri;
    }

    /** An alarm's sound, and its vibration. */
    static AudioAttributes attributes() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
    }

    /** Starts at {@code gain}. With {@code takeFocus} other apps pause what they play until {@link #stop}. */
    void start(float gain, boolean takeFocus) {
        if (takeFocus) {
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attributes())
                    .build();
            context.getSystemService(AudioManager.class).requestAudioFocus(focus);
        }
        for (Uri uri : candidates()) {
            if (uri == null) continue;
            MediaPlayer p = new MediaPlayer();
            try {
                p.setAudioAttributes(attributes());
                p.setDataSource(context, uri);
                p.setLooping(true);
                p.prepare();
                p.setVolume(gain, gain);
                p.start();
                player = p;
                return;
            } catch (Exception e) {
                Log.w(Scheduler.TAG, "backup tone " + uri + " failed", e);
                p.release();
            }
        }
        startBeeps(gain);
    }

    private Uri[] candidates() {
        Uri picked = chosen == null ? null : Uri.parse(chosen);
        return new Uri[] {
            picked,
            RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        };
    }

    /** Two short 880 Hz beeps a second, built in memory: needs no file and no media provider. */
    private void startBeeps(float gain) {
        int frames = RATE;
        short[] pcm = new short[frames];
        int beep = RATE * 15 / 100;
        int gap = RATE / 10;
        for (int i = 0; i < frames; i++) {
            boolean on = i < beep || (i >= beep + gap && i < 2 * beep + gap);
            if (!on) continue;
            int pos = i < beep ? i : i - beep - gap;
            // A short fade at each edge avoids clicks.
            double edge = Math.min(1.0, Math.min(pos, beep - pos) / (RATE * 0.005));
            pcm[i] = (short) (Math.sin(2 * Math.PI * 880 * i / RATE) * 0.8 * edge * Short.MAX_VALUE);
        }
        try {
            AudioTrack track = new AudioTrack.Builder()
                    .setAudioAttributes(attributes())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(frames * 2)
                    .build();
            track.write(pcm, 0, frames);
            track.setLoopPoints(0, frames, -1);
            track.setVolume(gain);
            track.play();
            beeps = track;
        } catch (Exception e) {
            Log.e(Scheduler.TAG, "beeps failed too", e);
        }
    }

    void setGain(float gain) {
        try {
            if (player != null) player.setVolume(gain, gain);
            if (beeps != null) beeps.setVolume(gain);
        } catch (IllegalStateException e) {
            // Released meanwhile.
        }
    }

    void stop() {
        if (player != null) {
            try {
                player.stop();
            } catch (IllegalStateException ignored) {
                // Not started.
            }
            player.release();
            player = null;
        }
        if (beeps != null) {
            try {
                beeps.stop();
            } catch (IllegalStateException ignored) {
                // Not started.
            }
            beeps.release();
            beeps = null;
        }
        if (focus != null) {
            context.getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
            focus = null;
        }
    }
}
