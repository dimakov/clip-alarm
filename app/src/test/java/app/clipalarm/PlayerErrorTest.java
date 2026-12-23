package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlayerErrorTest {
    @Test
    public void saysWhatACodeMeans() {
        assertEquals("player error -2 (no connection)", PlayerError.of(-2).toString());
        assertEquals("player error 150 (not allowed in other apps)", PlayerError.of(150).toString());
        assertEquals("player error 7", PlayerError.of(7).toString());
    }

    @Test
    public void onlyAConnectionOrThePlayerItselfMayComeBack() {
        assertTrue(PlayerError.of(-2).passing);
        assertTrue(PlayerError.of(5).passing);
        for (int code : new int[] {2, 100, 101, 150, 153, 7}) assertFalse(PlayerError.of(code).passing);
    }
}
