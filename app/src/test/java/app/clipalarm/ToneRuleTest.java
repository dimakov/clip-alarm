package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ToneRuleTest {
    private final ToneRule rule = new ToneRule();

    private void soundsFrom(long time, String why) {
        assertFalse(rule.sounds(time - 1));
        assertTrue(rule.sounds(time));
        assertEquals(why, rule.why());
    }

    @Test
    public void withoutTheAlarmScreenItSoundsAfterFourSeconds() {
        soundsFrom(4_000, "alarm screen not shown");
    }

    @Test
    public void theScreenGivesTheVideoFortySecondsToStart() {
        rule.screenShown(1_000);
        soundsFrom(41_000, "video did not start");
    }

    @Test
    public void itIsQuietForAsLongAsTheVideoPlays() {
        rule.screenShown(1_000);
        rule.video(9_000, true);
        assertTrue(rule.played());
        assertFalse(rule.sounds(3_600_000));
    }

    @Test
    public void aVideoThatStopsHasTwentySecondsToGoOn() {
        rule.screenShown(1_000);
        rule.video(9_000, true);
        for (long now = 60_000; now < 75_000; now += 250) rule.video(now, false);
        soundsFrom(80_000, "video stopped playing");
        rule.video(79_000, true);
        assertFalse(rule.sounds(80_000));
    }

    @Test
    public void onceItSoundsItGoesOnUntilAVideoPlays() {
        rule.screenShown(1_000);
        rule.video(9_000, true);
        rule.fail(10_000, "alarm screen left");
        soundsFrom(10_000, "alarm screen left");
        rule.video(10_100, false);
        rule.screenShown(15_000);
        rule.fail(16_000, "player error -2 (no connection)");
        soundsFrom(10_000, "alarm screen left");
        rule.video(20_000, true);
        assertFalse(rule.sounds(20_000));
    }

    @Test
    public void aRingWithoutVideoSoundsAtOnce() {
        rule.fail(0, "no video");
        soundsFrom(0, "no video");
    }

    @Test
    public void theYouTubeAppHasFortySecondsAfterAVideoThatPlayedHere() {
        rule.screenShown(1_000);
        rule.video(9_000, true);
        rule.handedOff(30_000);
        assertFalse(rule.played());
        for (long now = 30_000; now < 60_000; now += 250) rule.video(now, false);
        soundsFrom(70_000, "nothing playing after the handoff");
    }

    @Test
    public void theHandoffQuietsATone() {
        rule.screenShown(1_000);
        rule.fail(5_000, "player error -2 (no connection)");
        rule.handedOff(9_000);
        assertFalse(rule.sounds(9_000));
    }

    @Test
    public void theScreenShownAgainTakesNothingFromAVideo() {
        rule.screenShown(1_000);
        rule.video(9_000, true);
        rule.screenShown(12_000);
        assertFalse(rule.sounds(3_600_000));
        rule.video(20_000, false);
        rule.screenShown(30_000);
        soundsFrom(40_000, "video stopped playing");
    }
}
