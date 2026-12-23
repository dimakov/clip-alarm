package app.clipalarm;

import android.view.LayoutInflater;
import android.widget.GridLayout;
import android.widget.RadioButton;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntFunction;

/** A grid of chips, one for each value to choose from: the fade-in length, the snooze length. */
final class Choices {
    private final Map<Integer, RadioButton> chips = new LinkedHashMap<>();
    private int chosen;

    /** Fills {@code grid} with a chip for each of {@code values}, labeled by {@code label}. */
    Choices(GridLayout grid, int[] values, IntFunction<String> label) {
        int margin = Math.round(4 * grid.getResources().getDisplayMetrics().density);
        for (int value : values) {
            RadioButton chip = (RadioButton) LayoutInflater.from(grid.getContext()).inflate(R.layout.chip, grid, false);
            chip.setText(label.apply(value));
            chip.setSaveEnabled(false); // the editor keeps the alarm over a rotation, chosen value and all
            chip.setOnClickListener(v -> choose(value));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            params.width = 0;
            params.setMargins(margin, margin, margin, margin);
            grid.addView(chip, params);
            chips.put(value, chip);
        }
    }

    int chosen() {
        return chosen;
    }

    void choose(int value) {
        chosen = value;
        chips.forEach((v, chip) -> chip.setChecked(v == value));
    }
}
