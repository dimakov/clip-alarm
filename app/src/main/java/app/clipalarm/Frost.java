package app.clipalarm;

import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewTreeObserver;
import java.io.IOException;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

/**
 * The page's pattern as seen through a card: blurred, as the Stitch design's 2px backdrop blur
 * shows it. Android has no filter for what lies behind a view in its own window (its blurs work on
 * a view's own drawing, or on other windows), but the page here is one fixed tile repeated from the
 * window's corner, so drawing a blurred copy of that tile (celestial_frost, blurred once when the
 * design was applied) at the card's place on the page gives the same picture, with no blurring at
 * run time. The page's wash goes over it, as it does over the page.
 *
 * <p>Used from drawable XML as a card's bottom layer, with the card's own color above it:
 * {@code <drawable class="app.clipalarm.Frost" app:cornerRadius="@dimen/card_corner" />}.
 */
public final class Frost extends Drawable implements ViewTreeObserver.OnPreDrawListener {
    private final Paint pattern = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint wash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix place = new Matrix();
    private final RectF box = new RectF();
    /** Where the card was in the window when last drawn, and at the start of the last frame. */
    private final int[] drawnAt = new int[2];
    private final int[] seenAt = new int[2];
    private final int[] now = new int[2];
    private int stillFrames = 2;
    private State state;
    private BitmapShader shader;
    private int alpha = 255;
    private ViewTreeObserver following;

    /** For inflation from XML. */
    public Frost() {}

    private Frost(State state) {
        use(state);
    }

    @Override
    public void inflate(Resources r, XmlPullParser parser, AttributeSet attrs, Resources.Theme theme)
            throws XmlPullParserException, IOException {
        super.inflate(r, parser, attrs, theme);
        TypedArray a = theme != null
                ? theme.obtainStyledAttributes(attrs, R.styleable.Frost, 0, 0)
                : r.obtainAttributes(attrs, R.styleable.Frost);
        float radius = a.getDimension(R.styleable.Frost_cornerRadius, 0);
        int changing = a.getChangingConfigurations();
        a.recycle();

        // The blurred tile is stored small (it has no detail to lose) and drawn at the size the
        // page's sharp tile is drawn: Android scales that one from its density folder to the
        // screen's when decoding it, rounding as here. Decoding only the bounds fills in both
        // densities but gives the size before scaling.
        Bitmap frost = ((BitmapDrawable) r.getDrawable(R.drawable.celestial_frost, theme)).getBitmap();
        BitmapFactory.Options page = new BitmapFactory.Options();
        page.inJustDecodeBounds = true;
        BitmapFactory.decodeResource(r, R.drawable.celestial_tile, page);
        float density = page.inDensity > 0 && page.inTargetDensity > 0
                ? page.inTargetDensity / (float) page.inDensity : 1;
        float scaleX = (int) (page.outWidth * density + 0.5f) / (float) frost.getWidth();
        float scaleY = (int) (page.outHeight * density + 0.5f) / (float) frost.getHeight();

        TypedValue value = new TypedValue();
        for (int id : new int[] {R.drawable.celestial_frost, R.drawable.celestial_tile, R.color.celestial_wash}) {
            r.getValue(id, value, true);
            changing |= value.changingConfigurations;
        }
        use(new State(frost, scaleX, scaleY, radius, r.getColor(R.color.celestial_wash, theme), changing));
    }

    private void use(State state) {
        this.state = state;
        shader = new BitmapShader(state.frost, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        pattern.setShader(shader);
        wash.setColor(state.washColor);
        setAlpha(alpha);
    }

    @Override
    public void draw(Canvas canvas) {
        if (state == null) return;
        View card = card();
        if (card != null) {
            card.getLocationInWindow(drawnAt);
            follow(card);
        }
        // The canvas is the card's own; the tile starts at the window's corner.
        place.setScale(state.scaleX, state.scaleY);
        place.postTranslate(-drawnAt[0], -drawnAt[1]);
        shader.setLocalMatrix(place);
        box.set(getBounds());
        canvas.drawRoundRect(box, state.radius, state.radius, pattern);
        canvas.drawRoundRect(box, state.radius, state.radius, wash);
    }

    /**
     * Before each frame: draws again if the card has moved on the page since it was drawn, or has
     * moved in the last two frames. A scroll view's fling moves the card while the frame is being
     * drawn, after this check (and starts on the frame after the finger's last move), so a card
     * that is moving is drawn again every frame, at its place as it is drawn.
     */
    @Override
    public boolean onPreDraw() {
        View card = card();
        if (card == null || !card.isAttachedToWindow()) {
            stopFollowing();
            return true;
        }
        card.getLocationInWindow(now);
        boolean moved = now[0] != seenAt[0] || now[1] != seenAt[1];
        stillFrames = moved ? 0 : Math.min(stillFrames + 1, 2);
        boolean redraw = stillFrames < 2 || now[0] != drawnAt[0] || now[1] != drawnAt[1];
        if (redraw) invalidateSelf();
        seenAt[0] = now[0];
        seenAt[1] = now[1];
        return true;
    }

    /** The view this is drawn for, through the ripple or layer list holding it. */
    private View card() {
        Callback holder = getCallback();
        while (holder instanceof Drawable) holder = ((Drawable) holder).getCallback();
        return holder instanceof View ? (View) holder : null;
    }

    private void follow(View card) {
        ViewTreeObserver tree = card.getViewTreeObserver();
        if (tree == following) return;
        stopFollowing();
        tree.addOnPreDrawListener(this);
        following = tree;
        seenAt[0] = drawnAt[0];
        seenAt[1] = drawnAt[1];
        stillFrames = 2;
    }

    private void stopFollowing() {
        if (following != null && following.isAlive()) following.removeOnPreDrawListener(this);
        following = null;
    }

    @Override
    public void getOutline(Outline outline) {
        outline.setRoundRect(getBounds(), state != null ? state.radius : 0);
        outline.setAlpha(alpha / 255f);
    }

    @Override
    public void setAlpha(int alpha) {
        this.alpha = alpha;
        pattern.setAlpha(alpha);
        if (state != null) wash.setAlpha(Color.alpha(state.washColor) * alpha / 255);
        invalidateSelf();
    }

    @Override
    public int getAlpha() {
        return alpha;
    }

    @Override
    public void setColorFilter(ColorFilter filter) {
        pattern.setColorFilter(filter);
        wash.setColorFilter(filter);
        invalidateSelf();
    }

    @Override
    @SuppressWarnings("deprecation") // still abstract in Drawable, so it must be written
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    @Override
    public int getChangingConfigurations() {
        return super.getChangingConfigurations() | (state != null ? state.changing : 0);
    }

    /**
     * What every copy shares. Android caches a card's ripple or layer list by its state and makes
     * each card's from it, so each card gets its own Frost (and its own place on the page) from
     * here; without a state, all the cards would share one.
     */
    @Override
    public ConstantState getConstantState() {
        return state;
    }

    private static final class State extends ConstantState {
        final Bitmap frost;
        final float scaleX;
        final float scaleY;
        final float radius;
        final int washColor;
        final int changing;

        State(Bitmap frost, float scaleX, float scaleY, float radius, int washColor, int changing) {
            this.frost = frost;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.radius = radius;
            this.washColor = washColor;
            this.changing = changing;
        }

        @Override
        public Drawable newDrawable() {
            return new Frost(this);
        }

        @Override
        public int getChangingConfigurations() {
            return changing;
        }
    }
}
