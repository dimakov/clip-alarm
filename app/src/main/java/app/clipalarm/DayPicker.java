package app.clipalarm;

import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ToggleButton;
import java.time.DayOfWeek;
import java.time.format.TextStyle;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/** The editor's repeat days: a button for each, and a line that sums them up ("Once", "Mon–Fri"). */
final class DayPicker {
    private final TextView summary;
    private final Map<DayOfWeek, ToggleButton> buttons = new EnumMap<>(DayOfWeek.class);

    DayPicker(LinearLayout row, TextView summary) {
        this.summary = summary;
        LayoutInflater inflater = LayoutInflater.from(row.getContext());
        for (DayOfWeek day : Format.weekOrder()) {
            ToggleButton button = (ToggleButton) inflater.inflate(R.layout.day_toggle, row, false);
            String narrow = Format.dayNarrow(day);
            button.setText(narrow);
            button.setTextOn(narrow);
            button.setTextOff(narrow);
            button.setContentDescription(day.getDisplayName(TextStyle.FULL, Locale.getDefault()));
            button.setOnCheckedChangeListener((b, checked) -> sumUp());
            row.addView(button);
            buttons.put(day, button);
        }
        sumUp();
    }

    /** The chosen days, as {@link Alarm#days} has them. */
    int days() {
        int days = 0;
        for (Map.Entry<DayOfWeek, ToggleButton> e : buttons.entrySet()) {
            if (e.getValue().isChecked()) days |= Alarm.bit(e.getKey());
        }
        return days;
    }

    void show(int days) {
        buttons.forEach((day, button) -> button.setChecked((days & Alarm.bit(day)) != 0));
    }

    private void sumUp() {
        summary.setText(Format.days(summary.getContext(), days()));
    }
}
