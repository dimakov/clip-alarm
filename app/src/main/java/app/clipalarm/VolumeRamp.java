package app.clipalarm;

import java.util.Locale;

/**
 * The gradual volume rise: a straight line in loudness (decibels) from the start level to the
 * top, which the ear hears as a steady climb. The levels are percentages of the phone's media
 * volume range, where its volume slider would sit; how loud each is comes from the phone's own
 * volume curve ({@link VolumeCurve}).
 *
 * <p>Played in the app, the phone's media volume sits at the first step at or above the top
 * level, and the player's own volume (a plain gain, 0–100) carries the line. YouTube takes only
 * whole numbers there, so the quietest it plays is 1, 40 dB under that step: the line starts no
 * lower than that, so that both ways of playing follow the same one. Played in the YouTube app,
 * whose own volume is out of reach, the media volume takes the step nearest the line, one at a
 * time, so the steps come about evenly, and a video moved there mid-ring keeps its loudness.
 */
public final class VolumeRamp {
    /** YouTube's quietest volume, 1 of 100, under the media step it plays at. */
    private static final double PLAYER_FLOOR_DB = -40;

    private final VolumeCurve curve;
    private final int start;
    private final int top;
    private final double startDb;
    private final double topDb;
    private final int topStep;
    private final long rampMillis;

    public VolumeRamp(int startPercent, int topPercent, int rampSeconds, VolumeCurve curve) {
        this.curve = curve;
        this.top = Math.max(1, Math.min(100, topPercent));
        this.start = Math.max(1, Math.min(this.top, startPercent));
        this.rampMillis = Math.max(0, rampSeconds) * 1000L;
        this.topStep = curve.stepAtOrAbove(top);
        this.startDb = Math.max(curve.atPercent(start), curve.db(topStep) + PLAYER_FLOOR_DB);
        this.topDb = curve.atPercent(top);
    }

    public static VolumeRamp of(Alarm alarm, VolumeCurve curve) {
        return new VolumeRamp(alarm.startVolume, alarm.maxVolume, alarm.rampSeconds, curve);
    }

    /** How far along the rise is, 0 to 1. */
    private double progress(long elapsedMillis) {
        if (rampMillis == 0 || elapsedMillis >= rampMillis) return 1;
        if (elapsedMillis <= 0) return 0;
        return (double) elapsedMillis / rampMillis;
    }

    /** The loudness {@code elapsedMillis} into the ring, in decibels under the phone's full media volume. */
    public double db(long elapsedMillis) {
        return startDb + (topDb - startDb) * progress(elapsedMillis);
    }

    /** The phone's media volume step while the in-app player plays. */
    public int topStep() {
        return topStep;
    }

    /** The in-app player's own volume (1–100), with the phone's media volume at {@link #topStep()}. */
    public int playerVolume(long elapsedMillis) {
        double gain = Math.pow(10, (db(elapsedMillis) - curve.db(topStep)) / 20);
        return Math.max(1, Math.min(100, (int) Math.round(100 * gain)));
    }

    /** The phone's media volume step for the YouTube app: the one nearest the line, never above the top's. */
    public int streamStep(long elapsedMillis) {
        return curve.nearest(db(elapsedMillis), topStep);
    }

    /**
     * A 0–1 gain for the backup tone, which rings on the alarm stream at the phone's alarm volume:
     * from the start level to the top as fractions of full scale, also a straight line in
     * decibels.
     */
    public float gain(long elapsedMillis) {
        return (float) (start * Math.pow((double) top / start, progress(elapsedMillis)) / 100.0);
    }

    /** One line for the log. */
    String describe() {
        return String.format(Locale.ROOT, "%d%% to %d%%: %.1f dB to %.1f dB over %d s; media step %d of %d (%s dB)",
                start, top, startDb, topDb, rampMillis / 1000, topStep, curve.max(), curve.describe());
    }
}
