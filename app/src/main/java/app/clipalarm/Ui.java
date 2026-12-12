package app.clipalarm;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.widget.Button;
import android.widget.TextView;

/** Small pieces the screens share: the header, and icons on buttons. */
final class Ui {
    private Ui() {}

    /** Fills in the screen's header (layout/header.xml): its name, and what back does. */
    static void header(Activity activity, int title, Runnable back) {
        activity.setTitle(title);
        ((TextView) activity.findViewById(R.id.header_title)).setText(title);
        activity.findViewById(R.id.header_back).setOnClickListener(v -> back.run());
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
