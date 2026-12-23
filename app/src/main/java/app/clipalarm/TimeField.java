package app.clipalarm;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.InputFilter;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

/**
 * One number of the editor's alarm time, the hour or the minute. A tap types it (only keys that
 * keep it a number in range are taken). A drag up or down steps it, one step for every {@link
 * #STEP_DP} dp the finger moves, with a tick for each, and so do its arrows, for as long as one is
 * held. {@link TimeEditor} hears of both, and shows the number they make.
 */
public final class TimeField extends EditText {
    interface Listener {
        /** Up (positive) or down (negative) by this many steps. */
        void onSteps(int steps);

        /** {@code value} was typed: {@code done} once no further digit can follow it. */
        void onTyped(int value, boolean done);
    }

    private static final float STEP_DP = 12;
    /** How fast a held arrow steps. */
    private static final long STEP_REPEAT_MILLIS = 90;

    private final float stepPx;
    private final int touchSlop;
    private Listener listener;
    private int min;
    private int max;
    private CharSequence label;
    /** Set while {@link #show} writes the number, so that is not taken as typing. */
    private boolean showing;
    /** The finger that came down first: a drag follows it alone. */
    private int finger;
    private float downY;
    private float stepY;
    private boolean dragging;

    public TimeField(Context context, AttributeSet attrs) {
        super(context, attrs);
        stepPx = STEP_DP * getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setFilters(new InputFilter[] {(source, start, end, dest, dstart, dend) -> {
            if (start == end) return null; // deleting is always fine
            String next = dest.subSequence(0, dstart).toString() + source.subSequence(start, end)
                    + dest.subSequence(dend, dest.length());
            return TypedNumber.allowed(next, min, max) ? null : "";
        }});
        Ui.onText(this, text -> {
            int value = TypedNumber.value(text, min, max);
            if (showing || value < 0) return;
            // Without the focus it was not typed here: put back after a rotation, or by a screen reader.
            listener.onTyped(value, hasFocus() && TypedNumber.complete(text, min, max));
        });
        setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            endTyping();
            return true;
        });
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    /** The numbers the box takes: 0–23 or 1–12 for an hour, 0–59 for a minute. */
    void setRange(int min, int max) {
        this.min = min;
        this.max = max;
    }

    /** The buttons above and below: one step for a click, and more while held, by a finger or a key. */
    void setArrows(View up, View down) {
        setArrow(up, 1);
        setArrow(down, -1);
    }

    private void setArrow(View button, int step) {
        Runnable repeat = new Runnable() {
            @Override
            public void run() {
                if (!button.isPressed()) return; // let go, or a screen reader's long click
                listener.onSteps(step);
                button.postDelayed(this, STEP_REPEAT_MILLIS);
            }
        };
        button.setOnClickListener(v -> listener.onSteps(step));
        button.setOnLongClickListener(v -> {
            listener.onSteps(step);
            button.postDelayed(repeat, STEP_REPEAT_MILLIS);
            return true;
        });
    }

    void show(String number) {
        showing = true;
        setText(number);
        showing = false;
        if (hasFocus()) selectAll(); // the next key replaces it, as after a tap
    }

    /** What a screen reader says the box is, beside the number in it. */
    void setLabel(CharSequence label) {
        this.label = label;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setHintText(label);
    }

    /** Typing on the screen is over: the keyboard goes, and the box that had it shows its number. */
    private void endTyping() {
        View typedIn = getRootView().findFocus();
        if (typedIn == null) return;
        getContext().getSystemService(InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(), 0);
        typedIn.clearFocus();
    }

    // A tap goes on to the text box's own handling, which calls performClick; only drags stay here.
    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // The page must not scroll: an up or down drag here is for the number.
                getParent().requestDisallowInterceptTouchEvent(true);
                finger = event.getPointerId(0);
                downY = event.getY();
                dragging = false;
                return super.onTouchEvent(event);
            case MotionEvent.ACTION_MOVE:
                int index = event.findPointerIndex(finger);
                if (index < 0) return dragging || super.onTouchEvent(event); // it lifted, another is down
                float y = event.getY(index);
                if (!dragging && Math.abs(y - downY) > touchSlop) {
                    dragging = true;
                    stepY = y;
                    // The tap the text box saw starting is not one: no cursor, no long press.
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.onTouchEvent(cancel);
                    cancel.recycle();
                    endTyping();
                }
                if (!dragging) return super.onTouchEvent(event);
                int steps = (int) ((stepY - y) / stepPx);
                if (steps != 0) {
                    stepY -= steps * stepPx;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    listener.onSteps(steps);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    return true;
                }
                return super.onTouchEvent(event);
            default:
                return dragging || super.onTouchEvent(event);
        }
    }
}
