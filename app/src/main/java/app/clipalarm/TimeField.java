package app.clipalarm;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.InputFilter;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.EditText;

/**
 * One number of the editor's alarm time, the hour or the minute. A tap types it (only keys that
 * keep it a number in range are taken); a drag up or down steps it, one step for every {@link
 * #STEP_DP} dp the finger moves, with a tick for each.
 */
public final class TimeField extends EditText {
    interface Listener {
        /** A drag began: any typing is over. */
        void onDragStart(TimeField field);

        /** The drag went up (positive) or down (negative) by this many steps. */
        void onSteps(TimeField field, int steps);
    }

    private static final float STEP_DP = 12;

    private final float stepPx;
    private final int touchSlop;
    private Listener listener;
    private int min = 0;
    private int max = 99;
    private CharSequence label;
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
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    /** The numbers the box takes: 0–23 or 1–12 for an hour, 0–59 for a minute. */
    void setRange(int min, int max) {
        this.min = min;
        this.max = max;
    }

    int min() {
        return min;
    }

    int max() {
        return max;
    }

    /** What a screen reader says the box is, beside the number in it. */
    void setLabel(CharSequence label) {
        this.label = label;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        if (label != null) info.setHintText(label);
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
                    if (listener != null) listener.onDragStart(this);
                }
                if (!dragging) return super.onTouchEvent(event);
                int steps = (int) ((stepY - y) / stepPx);
                if (steps != 0) {
                    stepY -= steps * stepPx;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (listener != null) listener.onSteps(this, steps);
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
