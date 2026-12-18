package app.clipalarm;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;
import java.util.Random;

/**
 * The alarm screen, over the lock screen: the time, the label, the video playing in YouTube's
 * IFrame player, slide to stop ({@link SlideToStop}) and Snooze. The ramp is applied to the
 * player's own volume; the service plays the backup tone whenever the video is not playing.
 */
public class RingActivity extends Activity implements RingService.Listener {
    /** The page's address: YouTube sees it as the embedding site (Referer and origin). */
    static final String ORIGIN = "https://app.clipalarm";
    private static final long TICK_MILLIS = 250;
    /** How long the screen, turned back on after the power button, has to bring this screen back. */
    private static final long SCREEN_BACK_MILLIS = 3_000;
    /** How often the player page loads again while it cannot reach YouTube. */
    private static final long RETRY_MILLIS = 15_000;
    /** How long a loaded page has to make its player ready before it loads again. */
    private static final long READY_TIMEOUT_MILLIS = 30_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable screenStayedOff = () -> {
        RingService s = ours();
        if (s != null) leftScreen(s);
    };
    private RingService service;
    private WebView web;
    private TextView clock;
    private TextView status;
    private int lastVolume = -1;
    private Alarm shownAlarm;
    /** The ring this screen was opened for; a ring that replaced it is not this screen's to report to. */
    private int shownSession = -1;
    private boolean unlockRegistered;
    /** What the status line says while the video plays (why it plays here, say), or 0. */
    private int playingNote;
    /** The player reported ready since the page last loaded. */
    private boolean playerReady;
    /** The page could not reach YouTube: it loads again once a connection works. */
    private boolean unreachable;
    private boolean watchingNetwork;
    private final Runnable retry = this::retryPlayer;
    private final Runnable readyCheck = () -> {
        if (playerReady) return;
        Log.i(Scheduler.TAG, "player not ready");
        unreachable = true;
        retryPlayer();
    };
    /** A connection that works (validated) brings a page that could not reach YouTube back at once. */
    private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onCapabilitiesChanged(Network n, NetworkCapabilities capabilities) {
            if (unreachable && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                Log.i(Scheduler.TAG, "connection back");
                retryPlayer();
            }
        }
    };
    /** "Solve a sum to stop": the sum asked, once the slider has been slid; else null. */
    private SumChallenge sum;
    private final StringBuilder typed = new StringBuilder();
    /** A wrong answer is being shown (the sum shakes): keys wait. */
    private boolean rejecting;
    private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            handOffAtPosition();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        service = RingService.current();
        if (service == null || service.alarm() == null) {
            // Already stopped (from the notification, or by the ring limit).
            finish();
            return;
        }
        setContentView(R.layout.activity_ring);
        Alarm alarm = service.alarm();
        shownAlarm = alarm;
        shownSession = service.session();
        clock = findViewById(R.id.ring_clock);
        status = findViewById(R.id.ring_status);
        TextView label = findViewById(R.id.ring_label);
        label.setText(alarm.label.isEmpty() ? getString(R.string.ringing_title) : alarm.label);
        TextView title = findViewById(R.id.ring_video_title);
        title.setText(alarm.videoTitle);
        title.setVisibility(alarm.videoTitle.isEmpty() ? View.GONE : View.VISIBLE);

        Button youtube = findViewById(R.id.ring_youtube);
        Ui.icon(youtube, R.drawable.ic_smart_display, R.color.accent_red);
        youtube.setContentDescription(getString(R.string.continue_in_youtube));
        Button snooze = findViewById(R.id.ring_snooze);
        snooze.setText(getString(R.string.snooze_for, alarm.snoozeMinutes));
        Ui.icon(snooze, R.drawable.ic_snooze, R.color.ring_primary);
        snooze.setContentDescription(getString(R.string.snooze_for_description, alarm.snoozeMinutes));
        snooze.setVisibility(alarm.snoozeMinutes > 0 ? View.VISIBLE : View.GONE);
        snooze.setOnClickListener(v -> {
            RingService s = ours();
            if (s != null) s.snooze();
            finish();
        });
        findViewById(R.id.ring_stop).setOnClickListener(v -> {
            if (shownAlarm.solveToStop) {
                showSum();
            } else {
                stopRinging();
            }
        });

        RingService.NoVideo noVideo = service.noVideo();
        if (service.handedOff()) {
            status.setText(R.string.status_in_youtube);
        } else if (noVideo != null) {
            status.setText(noVideo.status);
        } else if (alarm.player == Alarm.PLAY_YOUTUBE_APP) {
            startYouTubeMode(alarm);
        } else {
            startPlayer(alarm);
        }
        // Neither Snooze nor Continue in YouTube: no empty row under the slider.
        findViewById(R.id.ring_actions).setVisibility(snooze.getVisibility() == View.VISIBLE
                || youtube.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
        service.setListener(this);

        // Back does not dismiss an alarm: Stop or Snooze does.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {});
        }
    }

    private void stopRinging() {
        RingService s = ours();
        if (s != null) s.stop();
        finish();
    }

    /**
     * A "solve a sum to stop" alarm, slid: the sum and a keypad take the slider's place, and
     * the label, video title and status line make room for them. Snooze stays.
     */
    private void showSum() {
        if (sum != null) return;
        sum = SumChallenge.random(new Random());
        findViewById(R.id.ring_label).setVisibility(View.GONE);
        findViewById(R.id.ring_video_title).setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        // Smaller than while it rings, which keeps the player at least 200dp tall on small screens.
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        findViewById(R.id.ring_stop).setVisibility(View.GONE);
        ViewGroup keys = findViewById(R.id.sum_keys);
        for (int i = 0; i < keys.getChildCount(); i++) {
            View key = keys.getChildAt(i);
            if (key instanceof Button) {
                int digit = Integer.parseInt(((Button) key).getText().toString());
                key.setOnClickListener(v -> typeDigit(digit));
            }
        }
        findViewById(R.id.sum_delete).setOnClickListener(v -> deleteDigit());
        // Shown first, then filled: the sum and the hint are live regions, read out when they change.
        findViewById(R.id.ring_sum).setVisibility(View.VISIBLE);
        TextView hint = findViewById(R.id.sum_hint);
        hint.setText(R.string.sum_hint);
        showTyped();
    }

    private void showTyped() {
        TextView question = findViewById(R.id.sum_question);
        question.setText(getString(R.string.sum_question, Integer.toString(sum.first),
                Integer.toString(sum.second), typed.length() == 0 ? "?" : typed));
    }

    /** Typing as many digits as the answer has checks them. */
    private void typeDigit(int digit) {
        if (rejecting || typed.length() >= sum.digits()) return;
        typed.append(digit);
        showTyped();
        if (typed.length() < sum.digits()) return;
        View question = findViewById(R.id.sum_question);
        if (sum.isAnswer(typed)) {
            question.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                    ? HapticFeedbackConstants.CONFIRM
                    : HapticFeedbackConstants.VIRTUAL_KEY);
            stopRinging();
            return;
        }
        rejecting = true;
        TextView hint = findViewById(R.id.sum_hint);
        hint.setText(getString(R.string.sum_wrong, typed));
        question.performHapticFeedback(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? HapticFeedbackConstants.REJECT
                : HapticFeedbackConstants.LONG_PRESS);
        float step = 12 * getResources().getDisplayMetrics().density;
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

    private void deleteDigit() {
        if (rejecting || typed.length() == 0) return;
        typed.setLength(typed.length() - 1);
        showTyped();
    }

    /** The ringing service while it still rings this screen's ring, else null. */
    private RingService ours() {
        RingService s = RingService.current();
        return s != null && s.alarm() != null && s.session() == shownSession ? s : null;
    }

    /**
     * The volume keys snooze while this screen rings, as Snooze does; with Snooze off they only
     * nudge the slider. Here, before any view, so that the player does not take them, and both
     * presses and releases are kept from changing the volume.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        // The sum's keypad takes a keyboard's digits too (the player would take them otherwise).
        if (sum != null && typedKey(key)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (key == KeyEvent.KEYCODE_DEL) {
                    deleteDigit();
                } else if (key >= KeyEvent.KEYCODE_NUMPAD_0) {
                    typeDigit(key - KeyEvent.KEYCODE_NUMPAD_0);
                } else {
                    typeDigit(key - KeyEvent.KEYCODE_0);
                }
            }
            return true;
        }
        if (key != KeyEvent.KEYCODE_VOLUME_UP && key != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.dispatchKeyEvent(event);
        }
        RingService s = ours();
        if (s == null) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (shownAlarm.snoozeMinutes > 0) {
                Log.i(Scheduler.TAG, "volume key: snooze");
                s.snooze();
                finish();
            } else {
                ((SlideToStop) findViewById(R.id.ring_stop)).nudge();
            }
        }
        return true;
    }

    private static boolean typedKey(int key) {
        return key == KeyEvent.KEYCODE_DEL
                || key >= KeyEvent.KEYCODE_0 && key <= KeyEvent.KEYCODE_9
                || key >= KeyEvent.KEYCODE_NUMPAD_0 && key <= KeyEvent.KEYCODE_NUMPAD_9;
    }

    // Android 12 and older only: Android 13+ uses the callback registered in onCreate.
    @SuppressLint("GestureBackNavigation")
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && keyCode == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /**
     * "Play in: YouTube app". Unlocked: straight to the YouTube app. Locked: the video plays here
     * meanwhile, and moves to the YouTube app, at the same moment of the video, as soon as the
     * phone is unlocked (or with *Continue in YouTube*).
     */
    private void startYouTubeMode(Alarm alarm) {
        if (!RingService.youTubeInstalled(this)) {
            startPlayer(alarm);
            note(R.string.status_no_youtube_app);
            return;
        }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (!keyguard.isKeyguardLocked()) {
            handOff(alarm.startSeconds);
            return;
        }
        startPlayer(alarm);
        note(R.string.status_unlock_for_youtube);
        View button = findViewById(R.id.ring_youtube);
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(v -> keyguard.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override
            public void onDismissSucceeded() {
                handOffAtPosition();
            }
        }));
        IntentFilter unlocked = new IntentFilter(Intent.ACTION_USER_PRESENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(unlockReceiver, unlocked, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(unlockReceiver, unlocked);
        }
        unlockRegistered = true;
    }

    /** Hands off at the moment the in-app player has reached. */
    private void handOffAtPosition() {
        if (web == null) {
            handOff(shownAlarm.startSeconds);
            return;
        }
        web.evaluateJavascript("typeof position === 'function' ? position() : -1", value -> {
            int seconds = shownAlarm.startSeconds;
            try {
                double at = Double.parseDouble(value);
                if (at >= 0) seconds = (int) at;
            } catch (NumberFormatException ignored) {
                // Keep the start time.
            }
            handOff(seconds);
        });
    }

    private void handOff(int seconds) {
        RingService s = ours();
        if (s == null || s.handedOff() || !s.canPlayVideo()) return;
        if (web != null) callPage("pauseVideo()");
        if (s.handOff(seconds)) {
            finish();
        } else {
            note(R.string.status_no_youtube_app);
            if (web == null) {
                startPlayer(s.alarm());
            } else {
                callPage("playVideo()");
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void startPlayer(Alarm alarm) {
        FrameLayout box = findViewById(R.id.ring_player);
        box.setVisibility(View.VISIBLE);
        box.setClipToOutline(true);
        fitPlayer(box);
        web = new WebView(this);
        box.addView(web, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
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
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public Bitmap getDefaultVideoPoster() {
                // Without this, WebView draws a grey play button before the video starts.
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }
        });
        // The bridge only receives player events; it exposes nothing.
        web.addJavascriptInterface(new PlayerBridge(web), "ClipAlarm");
        loadPage();
        status.setText(R.string.status_loading);
        getSystemService(ConnectivityManager.class).registerDefaultNetworkCallback(network, handler);
        watchingNetwork = true;
    }

    private void loadPage() {
        lastVolume = service.playerVolume();
        playerReady = false;
        String page = readAsset("player.html")
                .replace("{{VIDEO_ID}}", shownAlarm.videoId) // checked: [A-Za-z0-9_-]{11}
                .replace("{{START}}", Integer.toString(shownAlarm.startSeconds))
                .replace("{{VOLUME}}", Integer.toString(lastVolume))
                .replace("{{ORIGIN}}", ORIGIN);
        web.loadDataWithBaseURL(ORIGIN + "/", page, "text/html", "utf-8", null);
        handler.removeCallbacks(readyCheck);
        handler.postDelayed(readyCheck, READY_TIMEOUT_MILLIS);
    }

    /**
     * Loads the player page again after it could not reach YouTube. A phone that wakes from a
     * long sleep often has no working connection for the first seconds (Wi-Fi reconnects), and
     * the page loads YouTube's player only once. The backup tone plays meanwhile, until the
     * video starts.
     */
    private void retryPlayer() {
        handler.removeCallbacks(retry);
        RingService s = ours();
        if (!unreachable || web == null || s == null || s.handedOff()) return;
        unreachable = false;
        Log.i(Scheduler.TAG, "player: loading again");
        s.report("loading the video again");
        loadPage();
        status.setText(R.string.status_retrying);
    }

    /**
     * Keeps the player 16:9 in the space it has, and never under 200dp tall: YouTube needs a
     * player at least 200×200 to autoplay. Wider than that the video has black bars, which
     * the frame's black hides.
     */
    private void fitPlayer(FrameLayout box) {
        View area = findViewById(R.id.ring_player_area);
        int least = Math.round(200 * getResources().getDisplayMetrics().density);
        area.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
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
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        RingService s = ours();
        if (s == null) {
            finish();
            return;
        }
        handler.removeCallbacks(screenStayedOff);
        s.onScreenShown();
        if (web != null) callPage("playVideo()");
        handler.post(tick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(tick);
        if (isChangingConfigurations()) return;
        RingService s = ours();
        // Still ringing (Stop and Snooze end the ring before the screen closes): whether the
        // screen went to the background or was closed some other way, the tone takes over.
        // Not when a second alarm replaced this one: its own screen is showing by now.
        if (s == null) return;
        if (!s.handedOff() && !getSystemService(PowerManager.class).isInteractive()) {
            // The screen went off, from the power button: like Back, it does not end the alarm.
            // The screen comes back on, and with it this screen and its video; the tone only if
            // it stays off.
            wakeScreen();
            handler.postDelayed(screenStayedOff, SCREEN_BACK_MILLIS);
            return;
        }
        leftScreen(s);
    }

    /**
     * Left without stopping: the video stops (YouTube's rules: no play when not shown) and the
     * backup tone keeps ringing until Stop in the notification.
     */
    private void leftScreen(RingService s) {
        if (web != null) callPage("pauseVideo()");
        s.onScreenHidden();
    }

    /** Turns the screen on; once this screen shows again, its keep-screen-on flag keeps it on. */
    @SuppressWarnings("deprecation") // the flag the window has is for a window that shows
    private void wakeScreen() {
        PowerManager.WakeLock screen = getSystemService(PowerManager.class).newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP, "ClipAlarm:screen");
        screen.acquire(SCREEN_BACK_MILLIS);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (unlockRegistered) unregisterReceiver(unlockReceiver);
        unlockRegistered = false;
        if (watchingNetwork) getSystemService(ConnectivityManager.class).unregisterNetworkCallback(network);
        watchingNetwork = false;
        RingService s = RingService.current();
        if (s != null) s.clearListener(this);
        stopPlayer();
        super.onDestroy();
    }

    /**
     * Stopped or snoozed: the video stops now, not when the screen is destroyed. Android destroys
     * a finished screen only once the next one has settled, which can take seconds, and a
     * WebView plays on until then, by then at the phone's own media volume.
     */
    @Override
    public void onRingEnded() {
        stopPlayer();
        finish();
    }

    /** Headphones connected, or Do Not Disturb turned on: the video stops, the tone rings. */
    @Override
    public void onVideoDropped(RingService.NoVideo why) {
        stopPlayer();
        findViewById(R.id.ring_player).setVisibility(View.GONE);
        findViewById(R.id.ring_youtube).setVisibility(View.GONE);
        status.setText(why.status);
    }

    private void stopPlayer() {
        if (web == null) return;
        ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
        web = null;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Opened again (from the notification); a second alarm that replaced the first needs
        // its own video and label.
        RingService s = RingService.current();
        if (s != null && s.alarm() != null && s.session() != shownSession) recreate();
    }

    private void tick() {
        clock.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()));
        RingService s = ours();
        if (web != null && s != null && !s.handedOff()) {
            int v = s.playerVolume();
            if (v != lastVolume) {
                if (v / 10 != lastVolume / 10) Log.i(Scheduler.TAG, "player volume " + v);
                lastVolume = v;
                callPage("setVol(" + v + ")");
            }
        }
        handler.postDelayed(tick, TICK_MILLIS);
    }

    /** Shows {@code text} now and keeps it while the video plays. */
    private void note(int text) {
        playingNote = text;
        status.setText(text);
    }

    /** Calls a function of the player page, once the page has defined it. */
    private void callPage(String call) {
        String name = call.substring(0, call.indexOf('('));
        web.evaluateJavascript("if (typeof " + name + " === 'function') " + call + ";", null);
    }

    private void onPlayerState(int state) {
        RingService s = ours();
        if (s != null) s.onPlayerState(state);
        if (state == 1) status.setText(playingNote == 0 ? "" : getString(playingNote));
        else if (state == 3) status.setText(R.string.status_buffering);
    }

    private void onPlayerError(int code) {
        RingService s = ours();
        if (s != null) s.onPlayerError(code);
        if (code == -2 || code == 5) {
            // No connection, or YouTube's player failed (5): both may pass. The others (a
            // removed video, embedding not allowed) will not.
            handler.removeCallbacks(readyCheck);
            unreachable = true;
            handler.removeCallbacks(retry);
            handler.postDelayed(retry, RETRY_MILLIS);
            status.setText(getString(R.string.status_player_retry, errorText(code)));
        } else {
            status.setText(getString(R.string.status_player_error, errorText(code)));
        }
    }

    private String errorText(int code) {
        switch (code) {
            case -2:
                return getString(R.string.error_offline);
            case 2:
                return getString(R.string.error_bad_id);
            case 100:
                return getString(R.string.error_removed);
            case 101:
            case 150:
                return getString(R.string.error_no_embed);
            default:
                return getString(R.string.error_code, code);
        }
    }

    /**
     * Player events from the page. Called on a WebView thread; handled on the main thread while
     * the bridge's player is still the screen's: a stopped player's last events still arrive.
     */
    final class PlayerBridge {
        private final WebView player;

        PlayerBridge(WebView player) {
            this.player = player;
        }

        private void post(Runnable event) {
            handler.post(() -> {
                if (web == player) event.run();
            });
        }

        @JavascriptInterface
        public void onReady(int unused) {
            Log.i(Scheduler.TAG, "player ready");
            // The page set its first volume; the next tick sends the current one.
            post(() -> {
                lastVolume = -1;
                playerReady = true;
            });
        }

        @JavascriptInterface
        public void onAudible(int volume) {
            Log.i(Scheduler.TAG, "player unmuted at volume " + volume);
        }

        @JavascriptInterface
        public void onState(int state) {
            Log.i(Scheduler.TAG, "player state " + state);
            post(() -> onPlayerState(state));
        }

        @JavascriptInterface
        public void onError(int code) {
            post(() -> onPlayerError(code));
        }
    }
}
