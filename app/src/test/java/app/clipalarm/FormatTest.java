package app.clipalarm;

import static java.time.DayOfWeek.FRIDAY;
import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SATURDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.THURSDAY;
import static java.time.DayOfWeek.TUESDAY;
import static java.time.DayOfWeek.WEDNESDAY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.Test;

public class FormatTest {
    private static List<DayOfWeek> weekFrom(DayOfWeek first) {
        List<DayOfWeek> week = new ArrayList<>();
        for (int i = 0; i < 7; i++) week.add(first.plus(i));
        return week;
    }

    private static final List<DayOfWeek> SUNDAY_FIRST = weekFrom(SUNDAY);
    private static final List<DayOfWeek> MONDAY_FIRST = weekFrom(MONDAY);

    private static String list(List<DayOfWeek> week, DayOfWeek... days) {
        int mask = 0;
        for (DayOfWeek d : days) mask |= Alarm.bit(d);
        return Format.dayList(mask, week, d -> d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH));
    }

    @Test
    public void workWeeksAreRanges() {
        assertEquals("Mon–Fri", list(SUNDAY_FIRST, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY));
        assertEquals("Mon–Fri", list(MONDAY_FIRST, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY));
        assertEquals("Sun–Thu", list(SUNDAY_FIRST, SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY));
        assertEquals("Sun–Fri", list(SUNDAY_FIRST, SUNDAY, MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY));
    }

    @Test
    public void weekendsStayTogetherWhereverTheWeekStarts() {
        assertEquals("Sat, Sun", list(SUNDAY_FIRST, SATURDAY, SUNDAY));
        assertEquals("Sat, Sun", list(MONDAY_FIRST, SATURDAY, SUNDAY));
        assertEquals("Fri, Sat", list(SUNDAY_FIRST, FRIDAY, SATURDAY));
        assertEquals("Fri–Sun", list(SUNDAY_FIRST, FRIDAY, SATURDAY, SUNDAY));
        assertEquals("Sat–Mon", list(MONDAY_FIRST, SATURDAY, SUNDAY, MONDAY));
    }

    @Test
    public void twoDaysInARowAreNotARange() {
        assertEquals("Mon, Tue", list(SUNDAY_FIRST, MONDAY, TUESDAY));
    }

    @Test
    public void otherDaysFollowTheWeek() {
        assertEquals("Sun", list(SUNDAY_FIRST, SUNDAY));
        assertEquals("Sun", list(MONDAY_FIRST, SUNDAY));
        assertEquals("Mon, Wed, Fri", list(SUNDAY_FIRST, MONDAY, WEDNESDAY, FRIDAY));
        assertEquals("Mon–Wed, Fri", list(SUNDAY_FIRST, MONDAY, TUESDAY, WEDNESDAY, FRIDAY));
        // A run over the week's end comes after the days before it.
        assertEquals("Tue, Sat, Sun", list(SUNDAY_FIRST, SUNDAY, TUESDAY, SATURDAY));
        assertEquals("Tue, Fri–Sun", list(SUNDAY_FIRST, SUNDAY, TUESDAY, FRIDAY, SATURDAY));
        // Six days: one range, starting after the day left out.
        assertEquals("Thu–Tue", list(SUNDAY_FIRST, SUNDAY, MONDAY, TUESDAY, THURSDAY, FRIDAY, SATURDAY));
    }

    @Test
    public void noneOrAllHaveTheirOwnWords() {
        assertThrows(IllegalArgumentException.class, () -> Format.dayList(0, SUNDAY_FIRST, DayOfWeek::name));
        assertThrows(IllegalArgumentException.class, () -> Format.dayList(0x7f, SUNDAY_FIRST, DayOfWeek::name));
    }
}
