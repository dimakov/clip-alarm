package app.clipalarm;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RingReportTest {
    @Test
    public void linesSayMinutesAndSeconds() {
        assertEquals("0:00 ringing", RingReport.line(0, "ringing"));
        assertEquals("0:13 video playing", RingReport.line(13_900, "video playing"));
        assertEquals("12:05 stopped", RingReport.line(725_000, "stopped"));
        assertEquals("0:00 x", RingReport.line(-5, "x"));
    }

    @Test
    public void playerErrorsSayWhatTheyMean() {
        assertEquals("player error -2 (no connection)", RingReport.playerError(-2));
        assertEquals("player error 150 (not allowed in other apps)", RingReport.playerError(150));
        assertEquals("player error 7", RingReport.playerError(7));
    }

    @Test
    public void keepsTheHeaderThePhoneStateAndTheLatestLines() {
        String report = "Mon · 7:00\n0:00 ringing: screen off, locked";
        for (int i = 1; i <= 6; i++) report = RingReport.append(report, "line " + i, 5);
        assertEquals("Mon · 7:00\n0:00 ringing: screen off, locked\n…\nline 5\nline 6", report);
        report = RingReport.append(report, "line 7", 5);
        assertEquals("Mon · 7:00\n0:00 ringing: screen off, locked\n…\nline 6\nline 7", report);
        assertEquals("first", RingReport.append("", "first", 5));
    }
}
