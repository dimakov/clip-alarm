package app.clipalarm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;
import java.text.DateFormat;
import java.util.Date;

/**
 * The alarm screen, over the lock screen: the time, the label, the video ({@link VideoPlayer}),
 * slide to stop ({@link SlideToStop}, then a sum for alarms that ask one, {@link SumPad}) and
 * Snooze. The {@link Ring} hears from it what the video does, and plays the backup tone whenever
 * that is not enough.
 */
public class RingActivity extends Activity implements Ring.Listener, VideoPlayer.Listener {
    private static final long TICK_MILLIS = 250;
    /** How long the screen, turned back on after the power button, has to bring this screen back. */
    private static final long SCREEN_BACK_MILLIS = 3_000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable leftScreen = this::leftScreen;
    /** The ring this screen shows. One that replaces it opens a screen of its own. */
    private Ring ring;
    private TextView clock;
    private TextView status;
    /** The video while it plays here, else null. */
    private VideoPlayer player;
    /** What the status line says while the video plays (why it plays here, say), or 0. */
    private int playingNote;
    /** The sum of a "solve a sum to stop" alarm, once the slider has been slid; else null. */
    private SumPad sum;
    /** The alarm plays in the YouTube app: its video moves there once the phone is unlocked. */
    private boolean forYouTube;
    private final BroadcastReceiver unlocked = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            moveToYouTube();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        ring = RingService.current();
        if (ring == null) {
            // Already stopped (from the notification, or by the ring limit).
            finish();
            return;
        }
        setContentView(R.layout.activity_ring);
        Alarm alarm = ring.alarm;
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
        snooze.setOnClickListener(v -> ring.snooze());
        showContinueInYouTube(false);
        findViewById(R.id.ring_stop).setOnClickListener(v -> {
            if (alarm.solveToStop) {
                showSum();
            } else {
                ring.stop();
            }
        });

        if (ring.handedOff()) {
            status.setText(R.string.status_in_youtube);
        } else if (ring.noVideo() != null) {
            status.setText(ring.noVideo().status);
        } else if (!alarm.inYouTubeApp) {
            startPlayer();
        } else if (!YouTubeApp.installed(this)) {
            startPlayer();
            note(R.string.status_no_youtube_app);
        } else {
            forYouTube = true; // straight away if the phone is unlocked, see onStart
            KeyguardManager keyguard = getSystemService(KeyguardManager.class);
            if (keyguard.isKeyguardLocked()) {
                startPlayer();
                note(R.string.status_unlock_for_youtube);
                showContinueInYouTube(true);
                youtube.setOnClickListener(v -> keyguard.requestDismissKeyguard(this, null));
            }
        }
        ring.setListener(this);

        // Back does not dismiss an alarm: Stop or Snooze does.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, () -> {});
        }
    }

    /** With neither this button nor Snooze, there is no empty row under the slider. */
    private void showContinueInYouTube(boolean show) {
        findViewById(R.id.ring_youtube).setVisibility(show ? View.VISIBLE : View.GONE);
        findViewById(R.id.ring_actions).setVisibility(show || ring.alarm.snoozeMinutes > 0 ? View.VISIBLE : View.GONE);
    }

    /**
     * A "solve a sum to stop" alarm, slid: the sum and a keypad take the slider's place, and
     * the label, video title and status line make room for them. Snooze stays.
     */
    private void showSum() {
        if (sum != null) return;
        findViewById(R.id.ring_label).setVisibility(View.GONE);
        findViewById(R.id.ring_video_title).setVisibility(View.GONE);
        status.setVisibility(View.GONE);
        // Smaller than while it rings, which keeps the player at least 200dp tall on small screens.
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        findViewById(R.id.ring_stop).setVisibility(View.GONE);
        sum = new SumPad(findViewById(R.id.ring_sum), ring::stop);
    }

    /**
     * The volume keys snooze while this screen rings, as Snooze does; with Snooze off they only
     * nudge the slider. Here, before any view, so that the player does not take them, and both
     * presses and releases are kept from changing the volume.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // The sum takes a keyboard's digits too (the player would take them otherwise).
        if (sum != null && sum.onKey(event)) return true;
        int key = event.getKeyCode();
        if (key != KeyEvent.KEYCODE_VOLUME_UP && key != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            if (ring.alarm.snoozeMinutes > 0) {
                Log.i(Scheduler.TAG, "volume key: snooze");
                ring.snooze();
            } else {
                ((SlideToStop) findViewById(R.id.ring_stop)).nudge();
            }
        }
        return true;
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

    /** Moves the video to the YouTube app, at the moment it has reached here. */
    private void moveToYouTube() {
        if (player == null) {
            handOff(ring.alarm.startSeconds);
        } else {
            player.position(at -> handOff(at >= 0 ? at : ring.alarm.startSeconds));
        }
    }

    private void handOff(int seconds) {
        if (!ring.videoHere()) return; // moved already, or stopped or dropped a moment ago
        if (ring.handOff(seconds)) {
            stopPlayer();
            finish();
            return;
        }
        if (player == null) startPlayer();
        note(R.string.status_no_youtube_app);
        showContinueInYouTube(false);
    }

    private void startPlayer() {
        FrameLayout box = findViewById(R.id.ring_player);
        box.setVisibility(View.VISIBLE);
        box.setClipToOutline(true);
        player = new VideoPlayer(box, ring.alarm, ring.playerVolume(), this);
        status.setText(R.string.status_loading);
    }

    /**
     * On an unlocked phone the video moves to the YouTube app here, or as the phone is unlocked
     * while this screen shows. Not when it is unlocked with this screen left: Android would not
     * open the YouTube app then, and the backup tone rings.
     */
    @Override
    protected void onStart() {
        super.onStart();
        handler.removeCallbacks(leftScreen);
        if (forYouTube) {
            registerReceiver(unlocked, new IntentFilter(Intent.ACTION_USER_PRESENT)); // only Android sends it
            if (!getSystemService(KeyguardManager.class).isKeyguardLocked()) moveToYouTube();
        }
        ring.onScreenShown();
        if (player != null) player.play();
        handler.post(tick);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(tick);
        if (forYouTube) unregisterReceiver(unlocked);
        if (ring.over()) return; // the screen is closing, as it should
        if (!ring.handedOff() && !getSystemService(PowerManager.class).isInteractive()) {
            // The screen went off, from the power button: like Back, it does not end the alarm.
            // The screen comes back on, and with it this screen and its video; the tone only if
            // it stays off.
            wakeScreen();
            handler.postDelayed(leftScreen, SCREEN_BACK_MILLIS);
            return;
        }
        leftScreen();
    }

    /**
     * Left without stopping: the video stops (YouTube's rules: no play when not shown) and the
     * backup tone keeps ringing until Stop in the notification.
     */
    private void leftScreen() {
        if (player != null) player.pause();
        ring.onScreenHidden();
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
        stopPlayer();
        if (ring != null) ring.onScreenClosed(this);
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

    /** Headphones connected, Do Not Disturb turned on, or the player died: the video stops, the tone rings. */
    @Override
    public void onVideoDropped(NoVideo why) {
        stopPlayer();
        findViewById(R.id.ring_player).setVisibility(View.GONE);
        showContinueInYouTube(false);
        status.setText(why.status);
    }

    private void stopPlayer() {
        if (player != null) player.release();
        player = null;
    }

    private void tick() {
        clock.setText(DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()));
        if (player != null) player.setVolume(ring.playerVolume());
        handler.postDelayed(tick, TICK_MILLIS);
    }

    /** Shows {@code text} now and keeps it while the video plays. */
    private void note(int text) {
        playingNote = text;
        status.setText(text);
    }

    // --- Reports from the video ------------------------------------------------------------------

    @Override
    public void onPlayerState(int state) {
        ring.onPlayerState(state);
        if (state == VideoPlayer.PLAYING) {
            status.setText(playingNote == 0 ? "" : getString(playingNote));
        } else if (state == VideoPlayer.BUFFERING) {
            status.setText(R.string.status_buffering);
        }
    }

    @Override
    public void onPlayerError(PlayerError error) {
        ring.onPlayerError(error);
        status.setText(error.status(this));
    }

    @Override
    public void onPlayerReload() {
        ring.onPlayerReload();
        status.setText(R.string.status_retrying);
    }

    @Override
    public void onPlayerDied() {
        stopPlayer();
        ring.onPlayerDied();
    }
}
