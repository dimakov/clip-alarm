package app.clipalarm;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.FrameLayout;
import java.util.Collections;

/**
 * The alarm screen's Stop: a handle slid along a track. Slid at least {@link #STOP_AT} of the
 * way and let go, it stops the alarm; let go sooner, it slides back. A tap only nudges it, so a
 * hand that lands on the screen in the dark does not end the alarm. A click stops at once:
 * that is how a screen reader, switch access or a keyboard uses it. Right to left, the handle
 * starts at the right and slides leftward.
 *
 * <p>Its children, from activity_ring.xml: {@code slide_label}, {@code slide_chevrons} and,
 * last so it is drawn over them, {@code slide_handle}.
 */
public class SlideToStop extends FrameLayout {
    /** How much of the way the handle has to go to stop the alarm. */
    private static final float STOP_AT = 0.7f;
    private static final long SETTLE_MILLIS = 200;
    private static final long NUDGE_MILLIS = 120;
    private static final long FINISH_MILLIS = 100;
    /** No finger. */
    private static final int NONE = MotionEvent.INVALID_POINTER_ID;

    private final int touchSlop;
    /** How far beside the handle a touch still takes hold of it. */
    private final int grabMargin;
    private final int nudgeDistance;
    private View handle;
    private View label;
    private View chevrons;
    /** The finger that holds the handle: it came down on it, or close to it. Others do nothing meanwhile. */
    private int finger = NONE;
    /** That finger has moved past the slop: a slide, not a tap. */
    private boolean sliding;
    /** Far enough that letting go stops the alarm (felt as a tick when it is reached). */
    private boolean armed;
    private boolean finished;
    private float downX;
    private float downOffset;

    public SlideToStop(Context context, AttributeSet attrs) {
        super(context, attrs);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        float density = getResources().getDisplayMetrics().density;
        grabMargin = Math.round(16 * density);
        nudgeDistance = Math.round(24 * density);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        handle = findViewById(R.id.slide_handle);
        label = findViewById(R.id.slide_label);
        chevrons = findViewById(R.id.slide_chevrons);
        handle.animate().setUpdateListener(animation -> fade());
    }

    @Override
    public CharSequence getAccessibilityClassName() {
        return Button.class.getName();
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        // The track runs close to the screen's edges: the back gesture must not take the slide.
        setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, width, height)));
        if (!finished) {
            handle.animate().cancel();
            moveTo(0);
        }
    }

    @Override
    public boolean performClick() {
        // Reached by a finished slide, and straight away by screen readers and keyboards.
        return super.performClick();
    }

    @SuppressLint("ClickableViewAccessibility") // a finished slide calls performClick
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (finished || !isEnabled()) return true;
        int index = event.getActionIndex();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                if (finger == NONE && onHandle(event.getX(index))) {
                    take(event.getPointerId(index), event.getX(index));
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                follow(event);
                return true;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                if (finger == NONE) {
                    nudge(); // a tap beside the handle
                } else if (event.getPointerId(index) == finger) {
                    follow(event);
                    letGo(false);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                letGo(true);
                return true;
            default:
                return true;
        }
    }

    /** {@code finger} came down on the handle at {@code x}, and holds it until it lifts. */
    private void take(int finger, float x) {
        handle.animate().cancel();
        this.finger = finger;
        sliding = false;
        armed = false;
        downX = x;
        downOffset = offset();
        handle.setPressed(true);
    }

    /** The finger lifted, or ({@code canceled}) the touch was taken away. */
    private void letGo(boolean canceled) {
        finger = NONE;
        handle.setPressed(false);
        if (canceled) {
            settle();
        } else if (!sliding) {
            nudge();
        } else if (offset() >= range() * STOP_AT) {
            finish();
        } else {
            settle();
        }
    }

    /** Moves the handle with the finger that holds it, if one does. */
    private void follow(MotionEvent event) {
        int index = event.findPointerIndex(finger);
        if (index < 0) return;
        float moved = (event.getX(index) - downX) * direction();
        if (!sliding && Math.abs(moved) > touchSlop) {
            sliding = true;
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (!sliding) return;
        float range = range();
        moveTo(Math.max(0, Math.min(range, downOffset + moved)));
        boolean far = offset() >= range * STOP_AT;
        if (far && !armed) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        armed = far;
    }

    /** How far the handle can go: to the other end of the track. */
    private float range() {
        MarginLayoutParams p = (MarginLayoutParams) handle.getLayoutParams();
        return Math.max(0, getWidth() - getPaddingLeft() - getPaddingRight()
                - p.leftMargin - p.rightMargin - handle.getWidth());
    }

    /** 1 when the handle slides rightward, -1 right to left. */
    private int direction() {
        return getLayoutDirection() == LAYOUT_DIRECTION_RTL ? -1 : 1;
    }

    /** How far along the track the handle is, from 0 to {@link #range()}. */
    private float offset() {
        return handle.getTranslationX() * direction();
    }

    private void moveTo(float distance) {
        handle.setTranslationX(distance * direction());
        fade();
    }

    /** The words fade as the handle passes over them. */
    private void fade() {
        float range = range();
        float alpha = range == 0 ? 1 : Math.max(0, 1 - 1.5f * offset() / range);
        label.setAlpha(alpha);
        chevrons.setAlpha(alpha);
    }

    private boolean onHandle(float x) {
        float shift = handle.getTranslationX();
        return x >= handle.getLeft() + shift - grabMargin && x <= handle.getRight() + shift + grabMargin;
    }

    /** Let go too soon: the handle slides back. */
    private void settle() {
        handle.animate().translationX(0).setDuration(SETTLE_MILLIS);
    }

    /**
     * A tap, or a volume key while Snooze is off: the handle starts along the track and comes
     * back, to show that it slides. Not while a finger holds it, nor once it has stopped.
     */
    void nudge() {
        if (finished || handle.isPressed()) return;
        handle.animate().translationX(nudgeDistance * direction()).setDuration(NUDGE_MILLIS)
                .withEndAction(this::settle);
    }

    /** Far enough: the handle goes the rest of the way, and the alarm stops. */
    private void finish() {
        finished = true;
        performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.CONFIRM
                : HapticFeedbackConstants.VIRTUAL_KEY);
        handle.animate().translationX(range() * direction()).setDuration(FINISH_MILLIS)
                .withEndAction(this::performClick);
    }
}
