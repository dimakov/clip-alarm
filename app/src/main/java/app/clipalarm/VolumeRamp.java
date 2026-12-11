package app.clipalarm;

/**
 * The gradual volume rise. Loudness climbs evenly: every second multiplies the
 * level by the same factor (a straight line in decibels), which the ear hears
 * as a steady rise, where a straight line in amplitude sounds like a jump at
 * the start and then nothing.
 *
 * <p>Levels are in percent of the phone's media volume range.
 */
public final class VolumeRamp {
    private final double start;
    private final double top;
    private final long rampMillis;

    public VolumeRamp(int startPercent, int topPercent, int rampSeconds) {
        this.top = Math.max(1, Math.min(100, topPercent));
        this.start = Math.max(1, Math.min(this.top, startPercent));
        this.rampMillis = Math.max(0, rampSeconds) * 1000L;
    }

    public static VolumeRamp of(Alarm alarm) {
        return new VolumeRamp(alarm.startVolume, alarm.maxVolume, alarm.rampSeconds);
    }

    /** The level, in percent of the phone's range, {@code elapsedMillis} into the ring. */
    public double level(long elapsedMillis) {
        if (rampMillis == 0 || elapsedMillis >= rampMillis) return top;
        if (elapsedMillis <= 0) return start;
        double t = (double) elapsedMillis / rampMillis;
        return start * Math.pow(top / start, t);
    }

    public double top() {
        return top;
    }

    public boolean done(long elapsedMillis) {
        return elapsedMillis >= rampMillis;
    }

    /**
     * The in-app player's own volume (0–100) while the phone's media volume sits at the top
     * level: the ramp is carried by the player.
     */
    public int playerVolume(long elapsedMillis) {
        return clampVolume((int) Math.round(100.0 * level(elapsedMillis) / top));
    }

    /** The phone's media volume step for {@code levelPercent}, never 0 so the alarm is never mute. */
    public static int streamIndex(double levelPercent, int maxIndex) {
        if (maxIndex <= 0) return 0;
        int index = (int) Math.round(levelPercent / 100.0 * maxIndex);
        return Math.max(1, Math.min(maxIndex, index));
    }

    /** A 0–1 gain for MediaPlayer.setVolume, the backup tone's own ramp at full stream volume. */
    public float gain(long elapsedMillis) {
        return (float) (level(elapsedMillis) / 100.0);
    }

    private static int clampVolume(int v) {
        return Math.max(1, Math.min(100, v));
    }
}
