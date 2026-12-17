package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VolumeRampTest {
    /** Android's standard media curve over 15 steps: step 1 is -53.3 dB, step 9 (60 %) -17 dB. */
    private static final VolumeCurve CURVE = VolumeCurve.standard(15);

    @Test
    public void startsAtTheStartLevelAndEndsAtTheTop() {
        VolumeRamp r = new VolumeRamp(5, 60, 60, CURVE);
        assertEquals(CURVE.atPercent(5), r.db(0), 1e-9);
        assertEquals(-17.0, r.db(60_000), 1e-9);
        assertEquals(-17.0, r.db(600_000), 1e-9);
    }

    @Test
    public void risesInAStraightLineOfDecibels() {
        VolumeRamp r = new VolumeRamp(5, 60, 120, CURVE);
        assertEquals((r.db(0) + r.db(120_000)) / 2, r.db(60_000), 1e-9);
        assertEquals(r.db(10_000) - r.db(0), r.db(110_000) - r.db(100_000), 1e-9);
    }

    @Test
    public void inAppTheMediaVolumeSitsAtOrAboveTheTop() {
        // 60 % is step 9 exactly: the player ends at 100.
        VolumeRamp r = new VolumeRamp(5, 60, 60, CURVE);
        assertEquals(9, r.topStep());
        assertEquals(100, r.playerVolume(60_000));
        // 70 % is halfway between steps 10 and 11: step 11, and the player ends 1.5 dB under it.
        VolumeRamp between = new VolumeRamp(5, 70, 60, CURVE);
        assertEquals(11, between.topStep());
        assertEquals(84, between.playerVolume(60_000));
    }

    @Test
    public void inAppThePlayerFollowsTheLine() {
        VolumeRamp r = new VolumeRamp(5, 70, 60, CURVE);
        int last = 0;
        for (long t = 0; t <= 61_000; t += 250) {
            int v = r.playerVolume(t);
            assertTrue(v >= last);
            assertTrue(v >= 1);
            last = v;
            if (v >= 10) {
                // Whole numbers from 10 up are within half a decibel of the line.
                double heard = CURVE.db(r.topStep()) + 20 * Math.log10(v / 100.0);
                assertEquals(r.db(t), heard, 0.5);
            }
        }
    }

    @Test
    public void inAppAStartUnderThePlayersRangeBeginsAtOne() {
        // 1 % is 53 dB under the top step; the player reaches only 40 dB down, and the line starts there.
        VolumeRamp r = new VolumeRamp(1, 100, 60, CURVE);
        assertEquals(15, r.topStep());
        assertEquals(1, r.playerVolume(0));
    }

    @Test
    public void bothWaysOfPlayingStartAtThePlayersFloor() {
        // 5 % is -53.3 dB, but in the app the player plays no quieter than 1, 40 dB under the top
        // step (15, 0 dB): the line starts at -40 dB, and the YouTube app takes step 3 (-40 dB),
        // not step 1, so a video moved there at once keeps its loudness.
        VolumeRamp r = new VolumeRamp(5, 100, 60, CURVE);
        assertEquals(-40.0, r.db(0), 1e-9);
        assertEquals(1, r.playerVolume(0));
        assertEquals(3, r.streamStep(0));
        // Where the floor is under the start, the start stays: 5 % to 60 % starts at -53.3 dB.
        assertEquals(CURVE.atPercent(5), new VolumeRamp(5, 60, 60, CURVE).db(0), 1e-9);
    }

    @Test
    public void inTheYouTubeAppEachStepIsTheNearestToTheLine() {
        VolumeRamp r = new VolumeRamp(5, 60, 120, CURVE);
        int last = 0;
        for (long t = 0; t <= 121_000; t += 250) {
            int step = r.streamStep(t);
            assertTrue(step >= last);
            assertTrue(step <= r.topStep());
            for (int k = 1; k <= r.topStep(); k++) {
                assertTrue(Math.abs(CURVE.db(step) - r.db(t)) <= Math.abs(CURVE.db(k) - r.db(t)) + 1e-9);
            }
            last = step;
        }
        assertEquals(9, r.streamStep(120_000));
    }

    @Test
    public void inTheYouTubeAppHalfwayInTimeIsHalfwayInLoudness() {
        // -53.3 dB to -17 dB: halfway is -35.1 dB, step 4 (-36.6 dB). Stepping by percentages
        // (the old way) was still on step 2 (-46.6 dB) here, and climbed the rest at the end.
        VolumeRamp r = new VolumeRamp(5, 60, 120, CURVE);
        assertEquals(4, r.streamStep(60_000));
    }

    @Test
    public void startAboveTopIsCapped() {
        VolumeRamp r = new VolumeRamp(90, 40, 60, CURVE);
        assertEquals(r.db(60_000), r.db(0), 1e-9);
        assertEquals(100, r.playerVolume(0));
    }

    @Test
    public void noRampIsTopAtOnce() {
        VolumeRamp r = new VolumeRamp(5, 60, 0, CURVE);
        assertEquals(-17.0, r.db(0), 1e-9);
        assertEquals(9, r.streamStep(0));
    }

    @Test
    public void theBackupTonesGainRisesEvenlyInDecibels() {
        VolumeRamp r = new VolumeRamp(5, 60, 60, CURVE);
        assertEquals(0.05, r.gain(0), 1e-6);
        assertEquals(0.60, r.gain(60_000), 1e-6);
        assertEquals(Math.sqrt(0.05 * 0.60), r.gain(30_000), 1e-6);
    }
}
