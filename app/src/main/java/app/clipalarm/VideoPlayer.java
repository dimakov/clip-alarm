package app.clipalarm;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.IntConsumer;

/**
 * An alarm's video on the alarm screen: YouTube's IFrame player in a WebView
 * (assets/player.html), at the volume it is given.
 *
 * <p>The page loads YouTube's player only once, and a phone that wakes from a long sleep often has
 * no working connection for the first seconds (Wi-Fi reconnects). So a page that could not reach
 * YouTube loads again: as soon as a connection works, and every {@link #RELOAD_MILLIS}.
 */
final class VideoPlayer {
    /** YouTube's player states that matter here. */
    static final int PLAYING = 1;
    static final int BUFFERING = 3;

    /** The alarm screen. Called on the main thread, and not after {@link #release}. */
    interface Listener {
        /** A YouTube player state: {@link #PLAYING}, {@link #BUFFERING} or another. */
        void onPlayerState(int state);

        /** A YouTube error code, or -2 without a connection. {@code passing}: the page will load again. */
        void onPlayerError(int code, boolean passing);

        /** The page loads again. */
        void onPlayerReload();

        /** The process that plays the page is gone, and this player with it: it can only be released. */
        void onPlayerDied();
    }

    /** The page's address: YouTube sees it as the embedding site (Referer and origin). */
    private static final String ORIGIN = "https://app.clipalarm";
    private static final long RELOAD_MILLIS = 15_000;
    /** How long a loaded page has to make its player ready before it loads again. */
    private static final long READY_TIMEOUT_MILLIS = 30_000;

    private final FrameLayout box;
    private final Alarm alarm;
    private final Listener listener;
    private final WebView web;
    private final ConnectivityManager connectivity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable reload = this::reload;
    private final Runnable readyCheck = this::checkReady;
    private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onCapabilitiesChanged(Network n, NetworkCapabilities capabilities) {
            if (unreachable && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                Log.i(Scheduler.TAG, "connection back");
                reload();
            }
        }
    };

    private int volume;
    private boolean paused;
    /** The player reported ready since the page last loaded. */
    private boolean ready;
    /** The page could not reach YouTube: it is to load again. */
    private boolean unreachable;
    private boolean released;

    /** Plays {@code alarm}'s video in {@code box}, at {@code volume} (1–100) until {@link #setVolume}. */
    @SuppressLint("SetJavaScriptEnabled")
    VideoPlayer(FrameLayout box, Alarm alarm, int volume, Listener listener) {
        this.box = box;
        this.alarm = alarm;
        this.volume = volume;
        this.listener = listener;
        Context context = box.getContext();
        connectivity = context.getSystemService(ConnectivityManager.class);
        web = new WebView(context);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        // Signed-in YouTube cookies (Settings → YouTube account) reach the embedded player
        // only as third-party cookies; that is how Premium removes the ads here.
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Stay on the alarm: links in the player (title, logo) do not navigate away.
                return true;
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                Log.w(Scheduler.TAG, "player process gone" + (detail.didCrash() ? ": it crashed" : ""));
                if (!released) listener.onPlayerDied();
                return true; // handled: else Android ends the app, and the ring with it
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public Bitmap getDefaultVideoPoster() {
                // Without this, WebView draws a grey play button before the video starts.
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
        // The bridge only receives player events; it exposes nothing.
        web.addJavascriptInterface(new Bridge(), "ClipAlarm");
        box.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        keepShape();
        load();
        connectivity.registerDefaultNetworkCallback(network, handler);
    }

    /** Stops the video at once, and for good. */
    void release() {
        released = true;
        handler.removeCallbacksAndMessages(null);
        connectivity.unregisterNetworkCallback(network);
        box.removeView(web);
        web.destroy();
    }

    void play() {
        paused = false;
        if (unreachable) {
            reload();
        } else {
            call("playVideo()");
        }
    }

    /** Pauses the video; a page that cannot reach YouTube waits for {@link #play} to load again. */
    void pause() {
        paused = true;
        call("pauseVideo()");
    }

    void setVolume(int v) {
        if (v == volume) return;
        if (v / 10 != volume / 10) Log.i(Scheduler.TAG, "player volume " + v);
        volume = v;
        call("setVol(" + v + ")");
    }

    /** Gives {@code then} the moment the video has reached, in seconds, or -1 before it is ready. */
    void position(IntConsumer then) {
        web.evaluateJavascript("typeof position === 'function' ? position() : -1", value -> {
            int seconds = -1;
            try {
                seconds = (int) Double.parseDouble(value);
            } catch (NumberFormatException ignored) {
                // "null": the page had no answer.
            }
            then.accept(seconds);
        });
    }

    private void load() {
        ready = false;
        unreachable = false;
        String page = readAsset("player.html")
                .replace("{{VIDEO_ID}}", alarm.videoId) // checked: [A-Za-z0-9_-]{11}
                .replace("{{START}}", Integer.toString(alarm.startSeconds))
                .replace("{{VOLUME}}", Integer.toString(volume))
                .replace("{{ORIGIN}}", ORIGIN);
        web.loadDataWithBaseURL(ORIGIN + "/", page, "text/html", "utf-8", null);
        handler.removeCallbacks(readyCheck);
        handler.postDelayed(readyCheck, READY_TIMEOUT_MILLIS);
    }

    private void reload() {
        handler.removeCallbacks(reload);
        if (!unreachable || paused) return;
        Log.i(Scheduler.TAG, "player: loading again");
        load();
        listener.onPlayerReload();
    }

    private void checkReady() {
        if (ready) return;
        Log.i(Scheduler.TAG, "player not ready");
        unreachable = true;
        reload();
    }

    private void failed(int code) {
        // No connection (-2), or YouTube's player failed (5): both may pass. The others (a removed
        // video, embedding not allowed) will not.
        boolean passing = code == -2 || code == 5;
        if (passing) {
            unreachable = true;
            handler.removeCallbacks(readyCheck);
            handler.removeCallbacks(reload);
            handler.postDelayed(reload, RELOAD_MILLIS);
        }
        listener.onPlayerError(code, passing);
    }

    /** Calls a function of the page, once the page has defined it. */
    private void call(String call) {
        String name = call.substring(0, call.indexOf('('));
        web.evaluateJavascript("if (typeof " + name + " === 'function') " + call + ";", null);
    }

    /**
     * Keeps the box 16:9 in the space around it, and never under 200dp tall: YouTube needs a
     * player at least 200×200 to autoplay. Wider than that the video has black bars, which the
     * box's black hides.
     */
    private void keepShape() {
        int least = Math.round(200 * box.getResources().getDisplayMetrics().density);
        ((View) box.getParent()).addOnLayoutChangeListener(
                (v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                    int height = Math.min(bottom - top, Math.max(least, (right - left) * 9 / 16));
                    if (box.getLayoutParams().height == height) return;
                    // Not during this layout pass: the next one takes it.
                    box.post(() -> {
                        box.getLayoutParams().height = height;
                        box.requestLayout();
                    });
                });
    }

    private String readAsset(String name) {
        try (InputStream in = box.getContext().getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Player events from the page. Called on a WebView thread; handled on the main thread, where a
     * released player's last ones are dropped.
     */
    final class Bridge {
        private void post(Runnable event) {
            handler.post(() -> {
                if (!released) event.run();
            });
        }

        @JavascriptInterface
        public void onReady(int unused) {
            Log.i(Scheduler.TAG, "player ready");
            post(() -> {
                ready = true;
                call("setVol(" + volume + ")"); // the page has the one it was loaded with
                if (paused) call("pauseVideo()"); // the page plays by itself once it is ready
            });
        }

        @JavascriptInterface
        public void onAudible(int at) {
            Log.i(Scheduler.TAG, "player unmuted at volume " + at);
        }

        @JavascriptInterface
        public void onState(int state) {
            Log.i(Scheduler.TAG, "player state " + state);
            post(() -> listener.onPlayerState(state));
        }

        @JavascriptInterface
        public void onError(int code) {
            post(() -> failed(code));
        }
    }
}
