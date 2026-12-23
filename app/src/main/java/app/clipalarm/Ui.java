package app.clipalarm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ImageSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import java.time.ZonedDateTime;
import java.util.function.Consumer;

/** Small pieces the screens share: the header, icons on buttons, a yes or no question, saving an alarm. */
final class Ui {
    private Ui() {}

    /** Fills in the screen's header (layout/header.xml): its name, and what back does. */
    static void header(Activity activity, int title, Runnable back) {
        activity.setTitle(title);
        ((TextView) activity.findViewById(R.id.header_title)).setText(title);
        activity.findViewById(R.id.header_back).setOnClickListener(v -> back.run());
    }

    /** Stores {@code alarm}, books its next ring and says when that is. */
    static void save(Context context, Alarm alarm) {
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime next = Scheduler.save(context, alarm, now);
        if (next == null) return;
        Toast.makeText(context, context.getString(R.string.saved_rings, Format.until(context, now, next)),
                Toast.LENGTH_LONG).show();
    }

    /** Asks {@code question}, and runs {@code then} on {@code yes}, the button that names what it does. */
    static void confirm(Activity activity, int question, int yes, Runnable then) {
        new AlertDialog.Builder(activity)
                .setMessage(question)
                .setPositiveButton(yes, (dialog, which) -> then.run())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /**
     * Edge to edge for a screen with a bar along its bottom (Add alarm, Save): the page, with
     * its pattern, runs under the status bar, and the bar's own color under the navigation bar
     * (or the keyboard), where the bar's buttons sit above. Not on Android 10, which keeps the
     * screen between its own bars.
     */
    static void bottomBar(Activity activity, View bar) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        activity.getWindow().setDecorFitsSystemWindows(false); // Android 15 and later have it so anyway
        View page = ((ViewGroup) activity.findViewById(android.R.id.content)).getChildAt(0);
        int barBottom = bar.getPaddingBottom();
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(edges.left, edges.top, edges.right, 0);
            bar.setPadding(bar.getPaddingLeft(), bar.getPaddingTop(), bar.getPaddingRight(), barBottom + edges.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    /** Runs {@code then} with the text of {@code box} each time it has changed. */
    static void onText(TextView box, Consumer<CharSequence> then) {
        box.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                then.accept(text);
            }
        });
    }

    /**
     * Puts an icon before a button's text, centered with it, in the text's color or in {@code
     * color} if not 0. A span in the text, so the button stays a plain Button; TalkBack reads
     * the text alone. Returns the icon, for a caller that re-tints it as the button changes.
     */
    static Drawable icon(Button button, int drawable, int color) {
        Drawable d = button.getContext().getDrawable(drawable);
        if (d == null) return null;
        d = d.mutate();
        int size = Math.round(button.getTextSize() * 9 / 7f); // 18dp beside 14sp text
        d.setBounds(0, 0, size, size);
        d.setTint(color != 0 ? button.getContext().getColor(color) : button.getCurrentTextColor());
        CharSequence text = button.getText();
        SpannableStringBuilder s = new SpannableStringBuilder("  ").append(text);
        s.setSpan(new CenteredIcon(d), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        button.setText(s);
        button.setContentDescription(text);
        return d;
    }

    /**
     * An icon centered on the letters around it. Unlike ImageSpan it leaves the line's height to
     * the text, so a button with an icon has its text at the same height as one without.
     */
    private static final class CenteredIcon extends ImageSpan {
        CenteredIcon(Drawable drawable) {
            super(drawable);
        }

        @Override
        public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
            return getDrawable().getBounds().right;
        }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y,
                int bottom, Paint paint) {
            Drawable d = getDrawable();
            Paint.FontMetricsInt fm = paint.getFontMetricsInt();
            float center = y + (fm.ascent + fm.descent) / 2f;
            canvas.save();
            canvas.translate(x, center - d.getBounds().height() / 2f);
            d.draw(canvas);
            canvas.restore();
        }
    }
}
