package app.clipalarm;

import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.util.Log;

/**
 * How loud each step of the phone's media volume is, in decibels under full volume: the phone's
 * own volume curve, as Android reports it for the speaker, where an alarm plays. The
 * steps are close to even in decibels already (Android's standard curve runs from -58 dB at 1 %
 * of the range through -40 dB at 20 % and -17 dB at 60 % to 0 at the top), so a percentage of the
 * range is where the phone's volume slider would sit, and between two steps the loudness is taken
 * as a straight line in decibels.
 */
final class VolumeCurve {
    /** Android's standard media curve: percent of the range, and millibels. */
    private static final int[][] STANDARD = {{1, -5800}, {20, -4000}, {60, -1700}, {100, 0}};

    /** Decibels at each step, 1 to max; [0] (silence) is unused. */
    private final double[] db;

    VolumeCurve(double[] db) {
        this.db = db;
    }

    /** The phone's media curve, or Android's standard one where the phone reports none that makes sense. */
    static VolumeCurve of(AudioManager audio) {
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (max < 1) return standard(15);
        VolumeCurve curve = read(audio, max, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER);
        return curve != null ? curve : standard(max);
    }

    private static VolumeCurve read(AudioManager audio, int max, int device) {
        double[] db = new double[max + 1];
        try {
            for (int i = 1; i <= max; i++) db[i] = audio.getStreamVolumeDb(AudioManager.STREAM_MUSIC, i, device);
        } catch (RuntimeException e) {
            Log.w(Scheduler.TAG, "no media volume curve for device type " + device, e);
            return null;
        }
        return usable(db) ? new VolumeCurve(db) : null;
    }

    /** Finite, never quieter a step up, and rising across the range (a fixed-volume output is flat). */
    static boolean usable(double[] db) {
        int max = db.length - 1;
        if (max < 1) return false;
        for (int i = 1; i <= max; i++) {
            if (Double.isNaN(db[i]) || db[i] < -200 || db[i] > 0) return false;
            if (i > 1 && db[i] < db[i - 1]) return false;
        }
        return db[max] - db[1] > 1;
    }

    /** Android's standard curve over {@code max} steps, worked out as Android works it out. */
    static VolumeCurve standard(int max) {
        double[] db = new double[max + 1];
        for (int i = 1; i <= max; i++) {
            int percent = 100 * i / max;
            db[i] = STANDARD[STANDARD.length - 1][1] / 100.0;
            for (int p = 1; p < STANDARD.length; p++) {
                if (percent <= STANDARD[p][0]) {
                    int[] a = STANDARD[p - 1];
                    int[] b = STANDARD[p];
                    double mb = a[1] + (double) (Math.max(percent, a[0]) - a[0]) * (b[1] - a[1]) / (b[0] - a[0]);
                    db[i] = mb / 100.0;
                    break;
                }
            }
        }
        return new VolumeCurve(db);
    }

    int max() {
        return db.length - 1;
    }

    /** Decibels at {@code step}, held within 1 and the top step. */
    double db(int step) {
        return db[Math.max(1, Math.min(max(), step))];
    }

    /** Decibels at {@code percent} of the range: a straight line between steps; no quieter than step 1. */
    double atPercent(double percent) {
        double position = percent / 100.0 * max();
        if (position <= 1) return db[1];
        if (position >= max()) return db[max()];
        int below = (int) Math.floor(position);
        double part = position - below;
        return db[below] + part * (db[below + 1] - db[below]);
    }

    /** The first step at or above {@code percent} of the range (at least step 1). */
    int stepAtOrAbove(double percent) {
        int step = (int) Math.ceil(percent / 100.0 * max() - 1e-9);
        return Math.max(1, Math.min(max(), step));
    }

    /** The step, from 1 to {@code highest}, whose loudness is nearest {@code target} decibels. */
    int nearest(double target, int highest) {
        int best = 1;
        for (int i = 2; i <= Math.min(highest, max()); i++) {
            if (Math.abs(db[i] - target) < Math.abs(db[best] - target)) best = i;
        }
        return best;
    }

    /** One line for the log: each step's decibels. */
    String describe() {
        StringBuilder s = new StringBuilder();
        for (int i = 1; i <= max(); i++) s.append(i == 1 ? "" : " ").append(Math.round(db[i] * 10) / 10.0);
        return s.toString();
    }
}
