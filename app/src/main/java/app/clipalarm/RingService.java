package app.clipalarm;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Rings one alarm: the foreground service that keeps the phone awake, holds the ringing
 * notification (its full-screen intent opens {@link RingActivity}), sets and restores the
 * volume, vibrates, enforces the ring limit, and plays the backup tone whenever the video is
 * not playing.
 *
 * <p>Everything runs on the main thread; {@link RingActivity} talks to the running instance
 * through {@link #current()}.
 */
public class RingService extends Service {
    private static final String ACTION_RING = "app.clipalarm.action.RING";
    private static final String ACTION_RING_AGAIN = "app.clipalarm.action.RING_AGAIN";
    static final String ACTION_TEST = "app.clipalarm.action.TEST";
    static final String ACTION_STOP = "app.clipalarm.action.STOP";
    static final String ACTION_SNOOZE = "app.clipalarm.action.SNOOZE";
    private static final String ACTION_PUT_VOLUME_BACK = "app.clipalarm.action.PUT_VOLUME_BACK";
    static final String EXTRA_ALARM = "app.clipalarm.extra.ALARM";

    /** Without the alarm screen on top by then (the phone was in use: a heads-up instead), the tone. */
    private static final long SCREEN_TIMEOUT_MILLIS = 4_000;
    /** The video gets this long to start once the alarm screen shows (page, player, maybe an ad). */
    private static final long VIDEO_START_TIMEOUT_MILLIS = 40_000;
    /** A video that stops playing (buffering, network lost, paused) for this long brings the tone. */
    private static final long STALL_TIMEOUT_MILLIS = 20_000;
    private static final long TICK_MILLIS = 250;
    /** How often the ring's guard ({@link Ringer#guard}) is moved ahead: well before it comes due. */
    private static final long GUARD_EVERY_MILLIS = 10_000;
    private static final long[] VIBRATION = {0, 600, 900};

    /** The alarm screen, told what changes during the ring. */
    interface Listener {
        /** Stopped, snoozed, or replaced by another alarm. */
        void onRingEnded();

        /** The video no longer carries the ring ({@code why}): the backup tone does. */
        void onVideoDropped(NoVideo why);
    }

    private static RingService current;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable guard = this::guard;
    private final Runnable screenCheck = () -> {
        if (!this.screenShown) startTone("alarm screen not shown");
    };
    private final Runnable videoCheck = () -> {
        if (!this.videoPlaying) startTone("video did not start");
    };
    private final Runnable stallCheck = () -> {
        if (!this.videoPlaying) startTone("video stopped playing");
    };
    private final Runnable limit = this::stopByLimit;

    private Alarm alarm;
    /** Counts rings, so an alarm screen, and Android, can tell a ring from the one it replaced. */
    private int session;
    private boolean test;
    private long startedAt;
    private VolumeRamp ramp;
    private boolean screenShown;
    private boolean videoPlaying;
    private boolean videoEverPlayed;
    private Listener listener;

    private AudioManager audio;
    /**
     * The audio focus, from a ring's start until the phone's own media volume is back: other apps
     * pause what they play, and go on at that volume. The video takes it over when it plays, and
     * nothing takes it from the video: one that has only stalled, here or in the YouTube app, would
     * pause and wait to get it back, which would only happen once it plays again.
     */
    private final AudioFocusRequest focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(BackupTone.attributes())
            .build();
    private BackupTone tone;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private MediaVolume volume;
    private YouTubeApp youTube;
    /** See {@link #noVideo()}. */
    private NoVideo noVideo;
    /** The video went to the YouTube app: the ramp moves to the phone's media volume. */
    private boolean handedOff;
    /** The phone's media volume step this ring has set, or -1. */
    private int mediaStep = -1;
    private final Runnable externalCheck = this::checkExternal;
    /** The latest start: stopping by it leaves alone an alarm that started the service a moment ago. */
    private int lastStart;

    /**
     * Rings the stored alarm {@code id} now. {@code again}: the app died in its ring, so it goes on
     * without the video, which may be why. Called from an alarm broadcast.
     */
    static void ring(Context context, int id, boolean again) {
        context.startForegroundService(new Intent(context, RingService.class)
                .setAction(again ? ACTION_RING_AGAIN : ACTION_RING)
                .putExtra(Scheduler.EXTRA_ID, id));
    }

    /** Rings {@code draft} now as a test: snooze does not book anything. */
    static void test(Context context, Alarm draft) {
        Intent intent = new Intent(context, RingService.class)
                .setAction(ACTION_TEST)
                .putExtra(EXTRA_ALARM, Alarm.listToJson(java.util.Collections.singletonList(draft)));
        context.startForegroundService(intent);
    }

    /** Puts back a media volume that could not go back as its ring ended. Called from its booked retry. */
    static void putVolumeBack(Context context) {
        try {
            context.startForegroundService(new Intent(context, RingService.class).setAction(ACTION_PUT_VOLUME_BACK));
        } catch (RuntimeException e) {
            // Android refused the start: the next ring takes the volume up.
            Log.w(Scheduler.TAG, "media volume not put back", e);
        }
    }

    /** The ringing service, or null when nothing has rung. Main thread only. */
    static RingService current() {
        return current;
    }

    /** Whether an alarm rings now. */
    static boolean ringing() {
        return current != null && current.alarm != null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Notifications.createChannels(this);
        audio = getSystemService(AudioManager.class);
        vibrator = getSystemService(Vibrator.class);
        volume = new MediaVolume(this);
        youTube = new YouTubeApp(this);
        wakeLock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClipAlarm:ring");
        wakeLock.setReferenceCounted(false);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        lastStart = startId;
        String action = intent.getAction(); // never null: not sticky, so nothing restarts it without an intent
        switch (action) {
            case ACTION_RING:
            case ACTION_RING_AGAIN:
                ring(AlarmStore.get(this, intent.getIntExtra(Scheduler.EXTRA_ID, 0)), action);
                Ringer.releaseAwake(); // a ring holds its own wake lock by now
                break;
            case ACTION_TEST:
                ring(draftFrom(intent), action);
                break;
            case ACTION_PUT_VOLUME_BACK:
                nothingToRing();
                break;
            case ACTION_STOP:
                stop();
                break;
            case ACTION_SNOOZE:
                snooze();
                break;
            default:
                throw new IllegalArgumentException(action);
        }
        return START_NOT_STICKY;
    }

    /** Rings {@code next}, in place of the alarm that rings now, if one does. */
    private void ring(Alarm next, String action) {
        if (next == null) { // deleted since it came due
            nothingToRing();
            return;
        }
        if (action.equals(ACTION_TEST) && alarm != null && !test) {
            openScreen(); // a test does not end a real alarm: it leads there
            return;
        }
        if (!toForeground(session + 1, Notifications.ringing(this, next, false))) {
            if (!action.equals(ACTION_TEST)) Ringer.couldNotRing(this, next);
            if (alarm == null) stopSelf(lastStart);
            return;
        }
        if (alarm != null) endRinging();
        begin(next, action);
    }

    /** Started for a media volume to put back, or an alarm that is gone. What rings already, rings on. */
    private void nothingToRing() {
        if (alarm != null) return;
        toForeground(session + 1, Notifications.unseen(this));
        volume.takeOver();
        volume.restore();
        shutDown();
    }

    /**
     * Shows the service's notification, which Android asks for within seconds of its start, in place
     * of the one it showed. False when Android refuses. Each ring has an {@code id} of its own, its
     * {@link #session}: Android opens the alarm screen, or shows the pop-up, for a new notification
     * only, and not for one that changes from one alarm to the next.
     */
    private boolean toForeground(int id, Notification notification) {
        try {
            startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            return true;
        } catch (RuntimeException e) {
            Log.w(Scheduler.TAG, "ringing service not allowed in the foreground", e);
            return false;
        }
    }

    private static Alarm draftFrom(Intent intent) {
        List<Alarm> list = Alarm.listFromJson(intent.getStringExtra(EXTRA_ALARM));
        return list.isEmpty() ? null : list.get(0);
    }

    private void begin(Alarm alarm, String action) {
        boolean again = action.equals(ACTION_RING_AGAIN);
        MediaOutput media = MediaOutput.now(this);
        this.alarm = alarm;
        test = action.equals(ACTION_TEST);
        session++;
        current = this;
        startedAt = SystemClock.elapsedRealtime();
        ramp = VolumeRamp.of(alarm, VolumeCurve.of(audio));
        screenShown = false;
        videoPlaying = false;
        videoEverPlayed = false;
        noVideo = NoVideo.at(this, alarm, media);
        if (again && noVideo == null) noVideo = NoVideo.PLAYER_DIED; // the likeliest cause
        handedOff = false;
        mediaStep = -1;
        Log.i(Scheduler.TAG, "ringing alarm " + alarm.id + (test ? " (test)" : "") + ", " + media
                + ", volume " + ramp.describe());
        if (again) {
            report("ringing again: the app had stopped");
        } else if (!test) {
            RingReport.begin(this, alarm);
            guard();
        }

        int limitMinutes = AlarmStore.ringLimitMinutes(this);
        wakeLock.acquire((limitMinutes + 1) * 60_000L);
        if (alarm.vibrate) {
            vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION, 0), BackupTone.attributes());
        }
        handler.postDelayed(limit, limitMinutes * 60_000L);
        handler.post(tick);

        youTube.forgetPause();
        volume.takeOver();
        audio.requestAudioFocus(focus);
        if (noVideo != null) {
            startTone(noVideo.reason);
        } else {
            handler.postDelayed(screenCheck, SCREEN_TIMEOUT_MILLIS);
        }
        openScreen();
    }

    private void guard() {
        Ringer.guard(this, alarm.id);
        handler.postDelayed(guard, GUARD_EVERY_MILLIS);
    }

    /**
     * Opens the alarm screen straight away when Android allows it (the app is on screen, as for
     * Test). Otherwise Android ignores this, and the full-screen intent opens it over the lock
     * screen, or the notification shows as a heads-up while the phone is in use.
     */
    private void openScreen() {
        try {
            startActivity(new Intent(this, RingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            Log.i(Scheduler.TAG, "alarm screen not opened directly: " + e);
        }
    }

    /**
     * Why the video does not carry the ring, or null while it does. Decided as the ring starts, and
     * when the video is dropped during it: from then on the tone rings to the end.
     */
    NoVideo noVideo() {
        return noVideo;
    }

    boolean canPlayVideo() {
        return noVideo == null;
    }

    Alarm alarm() {
        return alarm;
    }

    /** Which ring this is: changes when a second alarm replaces the first. */
    int session() {
        return session;
    }

    long elapsed() {
        return SystemClock.elapsedRealtime() - startedAt;
    }

    /** Adds {@code what} to Settings' report of the last alarm (not for Test). */
    void report(String what) {
        if (alarm != null && !test) RingReport.add(this, elapsed(), what);
    }

    /** The in-app player's volume (1–100) now. */
    int playerVolume() {
        return ramp.playerVolume(elapsed());
    }

    void setListener(Listener l) {
        listener = l;
    }

    void clearListener(Listener l) {
        if (listener == l) listener = null;
    }

    // --- Reports from the alarm screen ---------------------------------------------------

    void onScreenShown() {
        if (!screenShown) {
            report("alarm screen shown");
            toForeground(session, Notifications.ringing(this, alarm, true));
        }
        screenShown = true;
        handler.removeCallbacks(screenCheck);
        if (!canPlayVideo() || handedOff) return;
        // The in-app player carries the ramp; the phone's media volume sits at the top level. Not
        // sooner: what another app was playing would be heard at it until that app had paused.
        setMediaStep(ramp.topStep());
        if (!videoPlaying) {
            handler.removeCallbacks(videoCheck);
            handler.postDelayed(videoCheck, videoEverPlayed ? STALL_TIMEOUT_MILLIS : VIDEO_START_TIMEOUT_MILLIS);
        }
    }

    /** The alarm screen went to the background without stopping the alarm: its video stops, the tone plays. */
    void onScreenHidden() {
        screenShown = false;
        if (handedOff) return; // the YouTube app plays; the alarm screen is meant to go
        stopVideoChecks();
        startTone("alarm screen left");
    }

    /** A YouTube player state: anything but playing for a while brings the tone. */
    void onPlayerState(int state) {
        // Paused for the YouTube app, or no longer heard: the tone rings whatever the player does.
        if (handedOff || !canPlayVideo()) return;
        if (state == VideoPlayer.PLAYING) {
            if (!videoEverPlayed || tone != null) report("video playing");
            videoPlaying = true;
            videoEverPlayed = true;
            handler.removeCallbacks(videoCheck);
            handler.removeCallbacks(stallCheck);
            stopTone();
        } else if (videoPlaying) {
            videoPlaying = false;
            handler.removeCallbacks(stallCheck);
            handler.postDelayed(stallCheck, STALL_TIMEOUT_MILLIS);
        }
    }

    void onPlayerError(int code) {
        Log.w(Scheduler.TAG, "player error " + code);
        if (handedOff) return;
        if (tone != null) report(RingReport.playerError(code));
        stopVideoChecks();
        startTone(RingReport.playerError(code));
    }

    /** WebView's own process ended, by a crash or for memory: the video will not play again in this ring. */
    void onPlayerDied() {
        // Moved to the YouTube app, it plays on there.
        if (canPlayVideo() && !handedOff) dropVideo(NoVideo.PLAYER_DIED, NoVideo.PLAYER_DIED.reason);
    }

    // --- The YouTube app ----------------------------------------------------------------------

    boolean handedOff() {
        return handedOff;
    }

    /**
     * Moves the video to the YouTube app at {@code positionSeconds}: it plays there with the
     * account signed in to that app (Premium: no ads). The ramp goes on through the phone's
     * media volume. Call it with the alarm screen on top and the phone unlocked. False, with
     * nothing changed, when the YouTube app does not open.
     */
    boolean handOff(int positionSeconds) {
        if (!canPlayVideo() || !youTube.play(alarm.videoId, positionSeconds)) return false;
        Log.i(Scheduler.TAG, "handing the video to the YouTube app at " + positionSeconds + " s");
        report("video handed to the YouTube app");
        handedOff = true;
        handler.removeCallbacks(screenCheck);
        stopVideoChecks();
        stopTone();
        setMediaStep(ramp.streamStep(elapsed()));
        handler.postDelayed(externalCheck, VIDEO_START_TIMEOUT_MILLIS);
        return true;
    }

    /** After the handoff: is anything playing media? If not (no network there, paused), the tone. */
    private void checkExternal() {
        if (alarm == null || !handedOff) return;
        if (audio.isMusicActive()) {
            stopTone();
        } else {
            startTone("nothing playing after the handoff");
        }
        handler.postDelayed(externalCheck, STALL_TIMEOUT_MILLIS);
    }

    /** Sets the phone's media volume for the video, unless this ring has it there already. */
    private void setMediaStep(int step) {
        if (step == mediaStep) return;
        Log.i(Scheduler.TAG, "media volume step " + step);
        mediaStep = step;
        volume.set(step);
    }

    // --- Stop and snooze ------------------------------------------------------------------

    void stop() {
        if (alarm != null) {
            Log.i(Scheduler.TAG, "alarm " + alarm.id + " stopped");
            report("stopped");
            endRinging();
        }
        leave();
    }

    void snooze() {
        if (alarm == null || alarm.snoozeMinutes <= 0) {
            stop();
            return;
        }
        long until = System.currentTimeMillis() + alarm.snoozeMinutes * 60_000L;
        if (!test) {
            Alarm stored = AlarmStore.get(this, alarm.id);
            if (stored != null) {
                stored.snoozedUntil = until;
                Scheduler.save(this, stored, ZonedDateTime.now());
            }
        }
        Log.i(Scheduler.TAG, "alarm " + alarm.id + " snoozed for " + alarm.snoozeMinutes + " min");
        report("snoozed for " + alarm.snoozeMinutes + " min");
        endRinging();
        leave();
    }

    private void stopByLimit() {
        if (alarm == null) return;
        Log.i(Scheduler.TAG, "alarm " + alarm.id + " reached the ring limit");
        report("ring limit reached");
        stop();
    }

    /** Ends the current ring: sound, vibration, timers. The service stays: for a replacing alarm, or to {@link #leave}. */
    private void endRinging() {
        handler.removeCallbacksAndMessages(null);
        Listener l = listener;
        listener = null;
        alarm = null;
        if (l != null) l.onRingEnded(); // the alarm screen stops its video at once
        stopTone();
        endHandOff();
        vibrator.cancel();
    }

    /** After the ring: the service goes once the phone's own media volume is back, or is booked to be. */
    private void leave() {
        Ringer.unguard(this);
        volume.putBack(this::shutDown);
    }

    /**
     * Other apps may play on, and the notification goes; the service too, or stays unseen while a
     * pause waits for YouTube to start.
     */
    private void shutDown() {
        audio.abandonAudioFocusRequest(focus);
        stopForeground(STOP_FOREGROUND_REMOVE);
        youTube.whenPaused(() -> stopSelf(lastStart));
    }

    @Override
    public void onDestroy() {
        if (alarm != null) {
            endRinging();
            volume.restore();
            audio.abandonAudioFocusRequest(focus);
        }
        if (current == this) current = null;
        if (wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // --- Sound ------------------------------------------------------------------------------

    private void tick() {
        if (tone != null) tone.setGain(ramp.gain(elapsed()));
        if (canPlayVideo()) checkHearing();
        // The YouTube app's own volume is out of reach: the ramp goes on through the phone's.
        if (handedOff) setMediaStep(ramp.streamStep(elapsed()));
        handler.postDelayed(tick, TICK_MILLIS);
    }

    /**
     * Headphones connected, or Do Not Disturb turned on, during the ring: the video would no
     * longer be heard from the phone.
     */
    private void checkHearing() {
        MediaOutput media = MediaOutput.now(this);
        NoVideo why = NoVideo.unheard(media);
        if (why != null) dropVideo(why, media.toString());
    }

    /**
     * The video no longer carries the ring: the tone takes over for the rest of it, the alarm
     * screen stops its video, and the YouTube app is paused. {@code what} happened, for the log
     * and the report.
     */
    private void dropVideo(NoVideo why, String what) {
        noVideo = why;
        Log.i(Scheduler.TAG, "the video no longer carries the ring: " + what);
        handler.removeCallbacks(screenCheck);
        stopVideoChecks();
        endHandOff();
        startTone(what);
        if (listener != null) listener.onVideoDropped(why);
    }

    /** The in-app video counts as not playing, and no check waits for it to. */
    private void stopVideoChecks() {
        videoPlaying = false;
        handler.removeCallbacks(videoCheck);
        handler.removeCallbacks(stallCheck);
    }

    /** The YouTube app no longer carries the ring: it is paused, and nothing checks on it. */
    private void endHandOff() {
        if (!handedOff) return;
        handedOff = false;
        handler.removeCallbacks(externalCheck);
        youTube.pause();
    }

    private void startTone(String why) {
        if (tone != null || alarm == null) return;
        Log.i(Scheduler.TAG, "backup tone: " + why);
        report("backup tone: " + why);
        tone = new BackupTone(this, AlarmStore.backupTone(this));
        tone.start(ramp.gain(elapsed()));
    }

    private void stopTone() {
        if (tone == null) return;
        Log.i(Scheduler.TAG, "backup tone stopped");
        tone.stop();
        tone = null;
    }
}
