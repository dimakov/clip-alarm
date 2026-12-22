package app.clipalarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.Test;

public class ScheduleTest {
    private static final ZoneId ISRAEL = ZoneId.of("Asia/Jerusalem");

    private static ZonedDateTime at(int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ISRAEL);
    }

    private static Alarm alarm(int hour, int minute, DayOfWeek... days) {
        Alarm a = new Alarm();
        a.hour = hour;
        a.minute = minute;
        for (DayOfWeek d : days) a.days |= Alarm.bit(d);
        return a;
    }

    @Test
    public void onceRingsTodayOrTomorrow() {
        // 2026-12-14 is a Monday.
        assertEquals(at(2026, 12, 14, 7, 0), Schedule.next(alarm(7, 0), at(2026, 12, 14, 6, 59)));
        assertEquals(at(2026, 12, 15, 7, 0), Schedule.next(alarm(7, 0), at(2026, 12, 14, 7, 0)));
        assertEquals(at(2026, 12, 15, 7, 0), Schedule.next(alarm(7, 0), at(2026, 12, 14, 23, 0)));
    }

    @Test
    public void repeatsOnChosenDays() {
        Alarm weekdays = alarm(6, 30, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY);
        // Thursday after the ring: next is Sunday (Israeli week).
        assertEquals(at(2026, 12, 20, 6, 30), Schedule.next(weekdays, at(2026, 12, 17, 7, 0)));
        // Friday morning before 6:30: still Sunday.
        assertEquals(at(2026, 12, 20, 6, 30), Schedule.next(weekdays, at(2026, 12, 18, 6, 0)));
    }

    @Test
    public void onlyRepeatDayIsTodayAndPassed() {
        Alarm mondays = alarm(7, 0, DayOfWeek.MONDAY);
        assertEquals(at(2026, 12, 21, 7, 0), Schedule.next(mondays, at(2026, 12, 14, 8, 0)));
    }

    @Test
    public void skippedRingIsPassedOver() {
        Alarm weekdays = alarm(6, 30, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
                DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY);
        ZonedDateTime sundayNight = at(2026, 12, 13, 22, 0);
        weekdays.skippedDay = at(2026, 12, 14, 6, 30).toLocalDate().toEpochDay();
        // Monday skipped: Tuesday is next.
        assertEquals(at(2026, 12, 15, 6, 30), Schedule.next(weekdays, sundayNight));
        // Once Monday's time has passed, the skip no longer matters.
        assertEquals(at(2026, 12, 15, 6, 30), Schedule.next(weekdays, at(2026, 12, 14, 7, 0)));
        // A snooze before the skipped ring still comes back.
        weekdays.snoozedUntil = at(2026, 12, 13, 22, 9).toInstant().toEpochMilli();
        assertEquals(at(2026, 12, 13, 22, 9), Schedule.next(weekdays, sundayNight));
    }

    @Test
    public void aSkippedRingStaysSkippedInAnotherTimeZone() {
        // Monday 6:30 skipped in Israel, then the phone moves to London: Monday 6:30 London is
        // still the ring skipped (as an instant it was another one), and the list still says so.
        Alarm weekdays = alarm(6, 30, DayOfWeek.MONDAY, DayOfWeek.TUESDAY);
        weekdays.skippedDay = at(2026, 12, 14, 6, 30).toLocalDate().toEpochDay();
        ZonedDateTime sundayNightLondon = ZonedDateTime.of(2026, 12, 13, 22, 0, 0, 0, ZoneId.of("Europe/London"));
        assertEquals(sundayNightLondon.withDayOfMonth(15).withHour(6).withMinute(30),
                Schedule.next(weekdays, sundayNightLondon));
        assertEquals(DayOfWeek.MONDAY, Schedule.skipped(weekdays, sundayNightLondon).getDayOfWeek());
        assertNull(Schedule.skipped(weekdays, sundayNightLondon.plusDays(1).withHour(7)));
    }

    @Test
    public void switchedOffDoesNotRing() {
        Alarm a = alarm(7, 0);
        a.enabled = false;
        assertNull(Schedule.next(a, at(2026, 12, 14, 6, 0)));
    }

    @Test
    public void snoozeComesBackEvenWhenSwitchedOff() {
        Alarm a = alarm(7, 0);
        a.enabled = false;
        ZonedDateTime snooze = at(2026, 12, 14, 7, 9);
        a.snoozedUntil = snooze.toInstant().toEpochMilli();
        assertEquals(snooze, Schedule.next(a, at(2026, 12, 14, 7, 1)));
        // A snooze in the past is ignored.
        assertNull(Schedule.next(a, at(2026, 12, 14, 7, 10)));
    }

    @Test
    public void snoozedOnlyWhileTheRingIsAhead() {
        Alarm a = alarm(7, 0);
        assertNull(Schedule.snoozed(a, at(2026, 12, 14, 7, 0)));
        a.snoozedUntil = at(2026, 12, 14, 7, 9).toInstant().toEpochMilli();
        assertEquals(at(2026, 12, 14, 7, 9), Schedule.snoozed(a, at(2026, 12, 14, 7, 8)));
        assertNull(Schedule.snoozed(a, at(2026, 12, 14, 7, 9)));
    }

    @Test
    public void soonestIsTheAlarmThatRingsFirst() {
        ZonedDateTime now = at(2026, 12, 14, 6, 0);
        Alarm late = alarm(9, 0);
        Alarm early = alarm(7, 0);
        Alarm off = alarm(6, 30);
        off.enabled = false;
        assertNull(Schedule.soonest(List.of(), now));
        assertNull(Schedule.soonest(List.of(off), now));
        assertSame(early, Schedule.soonest(List.of(late, off, early), now));
        // Snoozed, a switched-off alarm counts again.
        off.snoozedUntil = at(2026, 12, 14, 6, 40).toInstant().toEpochMilli();
        assertSame(off, Schedule.soonest(List.of(late, off, early), now));
    }

    @Test
    public void earlierOfSnoozeAndRegular() {
        Alarm a = alarm(7, 0);
        a.snoozedUntil = at(2026, 12, 14, 7, 9).toInstant().toEpochMilli();
        assertEquals(at(2026, 12, 14, 7, 9), Schedule.next(a, at(2026, 12, 14, 7, 1)));
        assertEquals(at(2026, 12, 14, 7, 0), Schedule.next(a, at(2026, 12, 14, 6, 0)));
    }

    @Test
    public void lateRingsRingWithinCatchUp() {
        long booked = 1_000_000_000L;
        org.junit.Assert.assertTrue(Schedule.ringsLate(booked, booked));
        org.junit.Assert.assertTrue(Schedule.ringsLate(booked, booked + Schedule.CATCH_UP_MILLIS));
        org.junit.Assert.assertFalse(Schedule.ringsLate(booked, booked + Schedule.CATCH_UP_MILLIS + 1));
    }

    @Test
    public void daylightSavingGapRingsLater() {
        // Israel springs forward on Friday 2027-03-26 at 02:00 → 03:00.
        Alarm a = alarm(2, 30);
        ZonedDateTime next = Schedule.next(a, at(2027, 3, 26, 1, 0));
        assertEquals(3, next.getHour());
        assertEquals(30, next.getMinute());
        assertEquals(26, next.getDayOfMonth());
    }

    @Test
    public void keepsWallClockAcrossDaylightSaving() {
        // Every day at 07:00 across the spring change: still 07:00 local the next day.
        Alarm daily = alarm(7, 0, DayOfWeek.values());
        ZonedDateTime next = Schedule.next(daily, at(2027, 3, 26, 8, 0));
        assertEquals(at(2027, 3, 27, 7, 0), next);
    }
}
