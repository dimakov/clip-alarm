package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VolumeCurveTest {
    private static final VolumeCurve CURVE = VolumeCurve.standard(15);

    @Test
    public void standardCurveIsAndroidsOver15Steps() {
        // As the emulator's audio policy reports it: steps at 6 %, 13 %, 20 % ... of (1, -58 dB),
        // (20, -40 dB), (60, -17 dB), (100, 0).
        assertEquals(15, CURVE.max());
        assertEquals(-53.26, CURVE.db(1), 0.01);
        assertEquals(-40.0, CURVE.db(3), 1e-9);
        assertEquals(-17.0, CURVE.db(9), 1e-9);
        assertEquals(0.0, CURVE.db(15), 1e-9);
    }

    @Test
    public void betweenStepsIsAStraightLineInDecibels() {
        assertEquals((CURVE.db(10) + CURVE.db(11)) / 2, CURVE.atPercent(70), 1e-9);
        assertEquals(CURVE.db(9), CURVE.atPercent(60), 1e-9);
    }

    @Test
    public void belowStepOneIsStepOne() {
        assertEquals(CURVE.db(1), CURVE.atPercent(1), 1e-9);
        assertEquals(CURVE.db(1), CURVE.atPercent(5), 1e-9);
    }

    @Test
    public void stepAtOrAbove() {
        assertEquals(1, CURVE.stepAtOrAbove(1));
        assertEquals(9, CURVE.stepAtOrAbove(60));
        assertEquals(11, CURVE.stepAtOrAbove(70));
        assertEquals(15, CURVE.stepAtOrAbove(100));
    }

    @Test
    public void nearestStepInDecibels() {
        assertEquals(9, CURVE.nearest(-17.2, 15));
        // -30 dB: step 6 (-28.5) is nearer than step 5 (-32.5).
        assertEquals(6, CURVE.nearest(-30, 15));
        assertEquals(9, CURVE.nearest(0, 9));
        assertEquals(1, CURVE.nearest(-90, 15));
    }

    @Test
    public void unusableCurvesAreRefused() {
        assertTrue(VolumeCurve.usable(new double[] {0, -40, -20, 0}));
        assertFalse(VolumeCurve.usable(new double[] {0, -40, Double.NaN, 0}));
        assertFalse(VolumeCurve.usable(new double[] {0, -20, -40, 0}));
        assertFalse(VolumeCurve.usable(new double[] {0, 0, 0, 0}));
        assertFalse(VolumeCurve.usable(new double[] {0, Double.NEGATIVE_INFINITY, -20, 0}));
        assertFalse(VolumeCurve.usable(new double[] {0}));
    }
}
