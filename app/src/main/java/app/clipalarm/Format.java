package app.clipalarm;

import android.content.Context;
import android.text.format.DateFormat;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Times, days and durations as the screens show them, in the phone's language and format. */
final class Format {
    private Format() {}

    static String time(Context context, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        return DateFormat.getTimeFormat(context).format(c.getTime());
    }

    static String time(Context context, ZonedDateTime at) {
        return time(context, at.getHour(), at.getMinute());
    }

    /** The days of the week in the order the phone's locale starts the week (Sunday in Israel). */
    static List<DayOfWeek> weekOrder() {
        int first = Calendar.getInstance().getFirstDayOfWeek(); // 1 = Sunday … 7 = Saturday
        DayOfWeek start = first == Calendar.SUNDAY ? DayOfWeek.SUNDAY : DayOfWeek.of(first - 1);
        List<DayOfWeek> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) days.add(start.plus(i));
        return days;
    }

    static String dayShort(DayOfWeek day) {
        return day.getDisplayName(TextStyle.SHORT, Locale.getDefault());
    }

    static String dayNarrow(DayOfWeek day) {
        return day.getDisplayName(TextStyle.NARROW, Locale.getDefault());
    }

    static String days(Context context, int mask) {
        if (mask == 0) return context.getString(R.string.days_once);
        if (mask == 0x7f) return context.getString(R.string.days_every_day);
        StringBuilder sb = new StringBuilder();
        for (DayOfWeek d : weekOrder()) {
            if ((mask & Alarm.bit(d)) == 0) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(dayShort(d));
        }
        return sb.toString();
    }

    /** "in 7 h 12 min", rounded up to the minute so it never reads "in 0 min" before a ring. */
    static String until(Context context, ZonedDateTime now, ZonedDateTime next) {
        long minutes = (Duration.between(now, next).getSeconds() + 59) / 60;
        long days = minutes / (24 * 60);
        long hours = (minutes % (24 * 60)) / 60;
        long mins = minutes % 60;
        if (days > 0) return context.getString(R.string.until_days, days, hours);
        if (hours > 0) return context.getString(R.string.until_hours, hours, mins);
        return context.getString(R.string.until_minutes, Math.max(1, mins));
    }

    static String seconds(Context context, int seconds) {
        if (seconds < 60) return context.getString(R.string.duration_seconds, seconds);
        return context.getString(R.string.duration_minutes, seconds / 60);
    }

    static String snooze(Context context, int minutes) {
        if (minutes == 0) return context.getString(R.string.snooze_off);
        return context.getString(R.string.duration_minutes, minutes);
    }
}
