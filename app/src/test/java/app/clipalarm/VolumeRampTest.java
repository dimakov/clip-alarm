package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VolumeRampTest {
    @Test
    public void startsLowAndEndsAtTop() {
        VolumeRamp r = new VolumeRamp(5, 80, 60);
        assertEquals(5.0, r.level(0), 1e-9);
        assertEquals(80.0, r.level(60_000), 1e-9);
        assertEquals(80.0, r.level(600_000), 1e-9);
        assertTrue(r.done(60_000));
    }

    @Test
    public void risesEvenlyInLoudness() {
        // Halfway in time is the geometric mean, not the arithmetic one.
        VolumeRamp r = new VolumeRamp(4, 64, 100);
        assertEquals(16.0, r.level(50_000), 1e-9);
        // Equal steps in time multiply by the same factor.
        double a = r.level(10_000) / r.level(0);
        double b = r.level(60_000) / r.level(50_000);
        assertEquals(a, b, 1e-9);
    }

    @Test
    public void neverFallsAndNeverMute() {
        VolumeRamp r = new VolumeRamp(0, 50, 30);
        double last = 0;
        for (long t = 0; t <= 31_000; t += 250) {
            double v = r.level(t);
            assertTrue(v >= last);
            assertTrue(v >= 1);
            last = v;
        }
    }

    @Test
    public void playerVolumeCarriesTheRamp() {
        VolumeRamp r = new VolumeRamp(7, 70, 60);
        assertEquals(10, r.playerVolume(0));
        assertEquals(100, r.playerVolume(60_000));
    }

    @Test
    public void startAboveTopIsCapped() {
        VolumeRamp r = new VolumeRamp(90, 40, 60);
        assertEquals(40.0, r.level(0), 1e-9);
        assertEquals(100, r.playerVolume(0));
    }

    @Test
    public void noRampIsTopAtOnce() {
        VolumeRamp r = new VolumeRamp(5, 60, 0);
        assertEquals(60.0, r.level(0), 1e-9);
    }

    @Test
    public void streamIndexSteps() {
        assertEquals(1, VolumeRamp.streamIndex(0.5, 15));
        assertEquals(8, VolumeRamp.streamIndex(50, 15));
        assertEquals(15, VolumeRamp.streamIndex(100, 15));
        assertEquals(15, VolumeRamp.streamIndex(120, 15));
        assertEquals(0, VolumeRamp.streamIndex(50, 0));
    }
}
