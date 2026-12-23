package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.time.DayOfWeek;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class AlarmTest {
    @Test
    public void roundTripsThroughJson() {
        Alarm a = new Alarm();
        a.id = 3;
        a.hour = 6;
        a.minute = 45;
        a.days = Alarm.bit(DayOfWeek.SUNDAY) | Alarm.bit(DayOfWeek.THURSDAY);
        a.enabled = false;
        a.label = "Work \"early\"";
        a.videoId = "dQw4w9WgXcQ";
        a.videoTitle = "שיר בוקר";
        a.startSeconds = 42;
        a.inYouTubeApp = true;
        a.rampSeconds = 300;
        a.startVolume = 3;
        a.maxVolume = 90;
        a.snoozeMinutes = 0;
        a.vibrate = false;
        a.solveToStop = true;
        a.snoozedUntil = 1_800_000_000_000L;
        a.skippedDay = 20_802;

        List<Alarm> back = Alarm.listFromJson(Alarm.listToJson(Arrays.asList(a)));
        assertEquals(1, back.size());
        Alarm b = back.get(0);
        assertEquals(a.toText(), b.toText());
        assertEquals(a.toText(), Alarm.fromText(a.toText()).toText());
        assertTrue(b.inYouTubeApp);
        assertTrue(b.solveToStop);
        assertTrue(b.hasDay(DayOfWeek.SUNDAY));
        assertFalse(b.hasDay(DayOfWeek.MONDAY));
    }

    @Test
    public void switchingEndsASnoozeAndASkip() {
        Alarm a = new Alarm();
        for (boolean on : new boolean[] {false, true}) {
            a.snoozedUntil = 2_000;
            a.skippedDay = 20_802;
            a.switchTo(on);
            assertEquals(on, a.enabled);
            assertEquals(0, a.snoozedUntil);
            assertEquals(0, a.skippedDay);
        }
    }

    @Test
    public void oneTimeAlarmIsOffOnceItRang() {
        Alarm a = new Alarm();
        a.comeDue(1_000);
        assertFalse(a.enabled);

        a.snoozedUntil = 2_000;
        a.comeDue(2_000);
        assertFalse(a.enabled);
        assertEquals(0, a.snoozedUntil);
    }

    @Test
    public void oneTimeAlarmSavedDuringItsSnoozeStaysOn() {
        Alarm a = new Alarm();
        a.comeDue(1_000);
        a.snoozedUntil = 2_000;
        a.enabled = true; // as the editor's Save does
        a.comeDue(2_000);
        assertTrue(a.enabled);
        assertEquals(0, a.snoozedUntil);
        a.comeDue(3_000);
        assertFalse(a.enabled);
    }

    @Test
    public void repeatingAlarmStaysOn() {
        Alarm a = new Alarm();
        a.days = Alarm.bit(DayOfWeek.MONDAY);
        a.comeDue(1_000);
        assertTrue(a.enabled);
    }

    @Test
    public void damagedStoreLoadsSafely() {
        assertEquals(0, Alarm.listFromJson("not json").size());
        assertEquals(0, Alarm.listFromJson(null).size());
        List<Alarm> list = Alarm.listFromJson(
                "[{\"id\":1,\"hour\":99,\"minute\":-5,\"videoId\":\"<script>\",\"player\":7,"
                        + "\"startVolume\":80,\"maxVolume\":20,\"days\":1023}, 5]");
        assertEquals(1, list.size());
        Alarm a = list.get(0);
        assertEquals(23, a.hour);
        assertEquals(0, a.minute);
        assertEquals("", a.videoId);
        assertFalse(a.inYouTubeApp);
        assertEquals(20, a.maxVolume);
        assertEquals(20, a.startVolume);
        assertEquals(0x7f, a.days);
    }

    @Test
    public void missingFieldsTakeDefaults() {
        Alarm a = Alarm.listFromJson("[{\"id\":2}]").get(0);
        assertEquals(7, a.hour);
        assertEquals(60, a.rampSeconds);
        assertTrue(a.enabled);
        assertTrue(a.vibrate);
        assertFalse(a.solveToStop);
        assertEquals(0, a.skippedDay);
    }

    @Test
    public void aSkipStoredAsAnInstantReadsAsItsDate() {
        // Before 0.13 the skip was the ring's instant: it becomes that ring's date on this phone.
        long instant = 1_797_651_000_000L;
        Alarm a = Alarm.listFromJson("[{\"id\":4,\"skippedRing\":" + instant + "}]").get(0);
        assertEquals(java.time.Instant.ofEpochMilli(instant).atZone(java.time.ZoneId.systemDefault())
                .toLocalDate().toEpochDay(), a.skippedDay);
        assertFalse(a.toText().contains("skippedRing"));
    }

    @Test
    public void copyIsIndependent() {
        Alarm a = new Alarm();
        a.label = "x";
        Alarm b = a.copy();
        b.label = "y";
        assertEquals("x", a.label);
    }
}
