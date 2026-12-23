package app.clipalarm;

import android.app.Activity;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.Button;
import java.text.DateFormatSymbols;
import java.util.Locale;

/**
 * The editor's alarm time: the hour and the minute, a {@link TimeField} with two arrows each, and
 * AM or PM on a 12-hour clock.
 */
final class TimeEditor {
    private final Activity screen;
    private final boolean is24;
    private final TimeField hourBox;
    private final TimeField minuteBox;
    private final Button amPm;
    private int hour;
    private int minute;

    TimeEditor(Activity screen) {
        this.screen = screen;
        is24 = DateFormat.is24HourFormat(screen);
        hourBox = screen.findViewById(R.id.hour_box);
        minuteBox = screen.findViewById(R.id.minute_box);
        amPm = screen.findViewById(R.id.am_pm);

        hourBox.setRange(is24 ? 0 : 1, is24 ? 23 : 12);
        hourBox.setArrows(screen.findViewById(R.id.hour_up), screen.findViewById(R.id.hour_down));
        hourBox.setListener(new TimeField.Listener() {
            @Override
            public void onSteps(int steps) {
                show(Math.floorMod(hour + steps, 24), minute);
            }

            @Override
            public void onTyped(int value, boolean done) {
                hour = is24 ? value : value % 12 + (hour < 12 ? 0 : 12); // the AM/PM button keeps its half
                describe();
                if (done) minuteBox.requestFocus();
            }
        });
        minuteBox.setRange(0, 59);
        minuteBox.setArrows(screen.findViewById(R.id.minute_up), screen.findViewById(R.id.minute_down));
        minuteBox.setListener(new TimeField.Listener() {
            @Override
            public void onSteps(int steps) {
                show(hour, Math.floorMod(minute + steps, 60));
            }

            @Override
            public void onTyped(int value, boolean done) {
                minute = value;
                describe();
            }
        });
        View.OnFocusChangeListener onFocus = (box, focused) -> {
            // Leaving a box shows the number taken: "7" becomes "07", a lone "0" of a 12-hour
            // clock goes back to the hour it was.
            if (!focused) show(hour, minute);
            // The box being typed in carries the highlight; the hour does when neither is.
            highlight(hourBox, !minuteBox.hasFocus());
            highlight(minuteBox, minuteBox.hasFocus());
        };
        hourBox.setOnFocusChangeListener(onFocus);
        minuteBox.setOnFocusChangeListener(onFocus);
        amPm.setVisibility(is24 ? View.GONE : View.VISIBLE);
        amPm.setOnClickListener(v -> show((hour + 12) % 24, minute));
    }

    int hour() {
        return hour;
    }

    int minute() {
        return minute;
    }

    void show(int hour, int minute) {
        this.hour = hour;
        this.minute = minute;
        Locale locale = Locale.getDefault();
        hourBox.show(is24 ? String.format(locale, "%02d", hour)
                : String.format(locale, "%d", hour % 12 == 0 ? 12 : hour % 12));
        minuteBox.show(String.format(locale, "%02d", minute));
        amPm.setText(new DateFormatSymbols(locale).getAmPmStrings()[hour < 12 ? 0 : 1]);
        describe();
    }

    /** Has screen readers say the whole time with each box. */
    private void describe() {
        String time = Format.time(screen, hour, minute);
        hourBox.setLabel(screen.getString(R.string.time_hour_label, time));
        minuteBox.setLabel(screen.getString(R.string.time_minute_label, time));
    }

    private static void highlight(TimeField box, boolean on) {
        box.setBackgroundResource(on ? R.drawable.bg_time_active : R.drawable.bg_time_idle);
        box.setTextColor(box.getContext().getColor(on ? R.color.on_primary_container : R.color.on_surface));
    }
}
