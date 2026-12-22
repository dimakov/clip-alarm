package app.clipalarm;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;

/** When an alarm rings next. Pure java.time, so it is unit tested on the JVM. */
public final class Schedule {
    /** A ring found this late (after a reboot, say) still rings; later than this it was missed. */
    public static final long CATCH_UP_MILLIS = 30 * 60_000L;

    private Schedule() {}

    /** Whether a ring booked for {@code booked} still rings at {@code now} (both epoch ms). */
    public static boolean ringsLate(long booked, long now) {
        return now - booked <= CATCH_UP_MILLIS;
    }

    /**
     * The next ring strictly after {@code now}, or null when the alarm will not ring
     * (switched off and not snoozed).
     *
     * <p>A skipped ring ({@link Alarm#skippedDay}) is passed over: the ring after it is next.
     * A snoozed ring counts even for an alarm that is switched off, which is how a one-time
     * alarm comes back after a snooze. The wall-clock time is kept in {@code now}'s zone; a time
     * that falls in a daylight-saving gap rings later by the length of the gap (02:30 on a
     * 02:00→03:00 night rings at 03:30), and a time that occurs twice rings at the first one.
     */
    public static ZonedDateTime next(Alarm alarm, ZonedDateTime now) {
        ZonedDateTime snooze = snoozed(alarm, now);
        ZonedDateTime regular = alarm.enabled ? nextRegular(alarm, now) : null;
        if (regular != null && regular.toLocalDate().toEpochDay() == alarm.skippedDay) {
            regular = nextRegular(alarm, regular);
        }
        if (snooze == null) return regular;
        if (regular == null) return snooze;
        return regular.isBefore(snooze) ? regular : snooze;
    }

    /** The alarm that rings first after {@code now}, or null when none will ring. */
    public static Alarm soonest(List<Alarm> alarms, ZonedDateTime now) {
        Alarm soonest = null;
        ZonedDateTime first = null;
        for (Alarm a : alarms) {
            ZonedDateTime ring = next(a, now);
            if (ring != null && (first == null || ring.isBefore(first))) {
                soonest = a;
                first = ring;
            }
        }
        return soonest;
    }

    /** The snoozed ring ({@link Alarm#snoozedUntil}) in {@code now}'s zone while it is still ahead, else null. */
    public static ZonedDateTime snoozed(Alarm alarm, ZonedDateTime now) {
        ZonedDateTime ring = Instant.ofEpochMilli(alarm.snoozedUntil).atZone(now.getZone());
        return ring.isAfter(now) ? ring : null;
    }

    /** The skipped ring ({@link Alarm#skippedDay}) in {@code now}'s zone while it is still ahead, else null. */
    public static ZonedDateTime skipped(Alarm alarm, ZonedDateTime now) {
        if (alarm.skippedDay == 0) return null;
        ZonedDateTime ring = ZonedDateTime.of(LocalDate.ofEpochDay(alarm.skippedDay),
                LocalTime.of(alarm.hour, alarm.minute), now.getZone());
        return ring.isAfter(now) ? ring : null;
    }

    /** The next ring at the alarm's own time strictly after {@code now}: no snooze, no skip. */
    static ZonedDateTime nextRegular(Alarm alarm, ZonedDateTime now) {
        LocalTime time = LocalTime.of(alarm.hour, alarm.minute);
        LocalDate today = now.toLocalDate();
        // Eight days: today's time may have passed, and the only repeat day may be today.
        for (int d = 0; d <= 7; d++) {
            LocalDate date = today.plusDays(d);
            if (alarm.repeats() && !alarm.hasDay(date.getDayOfWeek())) continue;
            ZonedDateTime candidate = ZonedDateTime.of(date, time, now.getZone());
            if (candidate.isAfter(now)) return candidate;
        }
        return null;
    }
}
