package app.clipalarm;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import java.util.Random;

/**
 * "Solve a sum to stop": the sum and a keypad, which take the slider's place on the alarm screen
 * once it has been slid. Typing as many digits as the answer has checks them.
 */
final class SumPad {
    private final SumChallenge sum = SumChallenge.random(new Random());
    private final StringBuilder typed = new StringBuilder();
    private final TextView question;
    private final TextView hint;
    private final Runnable solved;
    /** A wrong answer is being shown (the sum shakes): keys wait. */
    private boolean rejecting;

    /** Asks a sum in {@code pad} (layout activity_ring: ring_sum); the right answer runs {@code solved}. */
    SumPad(View pad, Runnable solved) {
        this.solved = solved;
        question = pad.findViewById(R.id.sum_question);
        hint = pad.findViewById(R.id.sum_hint);
        ViewGroup keys = pad.findViewById(R.id.sum_keys);
        for (int i = 0; i < keys.getChildCount(); i++) {
            View key = keys.getChildAt(i);
            if (key instanceof Button) {
                int digit = Integer.parseInt(((Button) key).getText().toString());
                key.setOnClickListener(v -> type(digit));
            }
        }
        pad.findViewById(R.id.sum_delete).setOnClickListener(v -> delete());
        // Shown first, then filled: the sum and the hint are live regions, read out when they change.
        pad.setVisibility(View.VISIBLE);
        hint.setText(R.string.sum_hint);
        showTyped();
    }

    /** Takes a keyboard's digits and backspace; false for any other key. */
    boolean onKey(KeyEvent event) {
        int key = event.getKeyCode();
        int digit = key - (key < KeyEvent.KEYCODE_NUMPAD_0 ? KeyEvent.KEYCODE_0 : KeyEvent.KEYCODE_NUMPAD_0);
        boolean delete = key == KeyEvent.KEYCODE_DEL;
        if (!delete && (digit < 0 || digit > 9)) return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            if (delete) {
                delete();
            } else {
                type(digit);
            }
        }
        return true;
    }

    private void type(int digit) {
        if (rejecting || typed.length() >= sum.digits()) return;
        typed.append(digit);
        showTyped();
        if (typed.length() < sum.digits()) return;
        if (sum.isAnswer(typed)) {
            question.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? HapticFeedbackConstants.CONFIRM
                    : HapticFeedbackConstants.VIRTUAL_KEY);
            solved.run();
        } else {
            reject();
        }
    }

    private void delete() {
        if (rejecting || typed.length() == 0) return;
        typed.setLength(typed.length() - 1);
        showTyped();
    }

    private void showTyped() {
        question.setText(question.getResources().getString(R.string.sum_question, Integer.toString(sum.first),
                Integer.toString(sum.second), typed.length() == 0 ? "?" : typed));
    }

    /** The wrong answer shakes, then goes. */
    private void reject() {
        rejecting = true;
        hint.setText(hint.getResources().getString(R.string.sum_wrong, typed));
        question.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.REJECT
                : HapticFeedbackConstants.LONG_PRESS);
        float step = 12 * question.getResources().getDisplayMetrics().density;
        ObjectAnimator shake = ObjectAnimator.ofFloat(question, View.TRANSLATION_X,
                0, step, -step, step * 0.66f, -step * 0.66f, step * 0.33f, 0);
        shake.setDuration(400);
        shake.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                rejecting = false;
                typed.setLength(0);
                showTyped();
            }
        });
        shake.start();
    }
}
