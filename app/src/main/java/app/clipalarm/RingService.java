package app.clipalarm;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.UserManager;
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
    static final String ACTION_RING = "app.clipalarm.action.RING";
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
    private static final long[] VIBRATION = {0, 600, 900};

    /** The alarm screen, told what changes during the ring. */
    interface Listener {
        /** Stopped, snoozed, or replaced by another alarm. */
        void onRingEnded();

        /** The video no longer carries the ring ({@code why}): the backup tone does. */
        void onVideoDropped(NoVideo why);
    }

    /** Why the video does not carry the ring: the backup tone does, and the alarm screen says why. */
    enum NoVideo {
        NO_VIDEO("no video", R.string.status_no_video),
        LOCKED_SINCE_BOOT("phone not unlocked since reboot", R.string.status_locked_since_boot),
        MEDIA_SILENCED("Do Not Disturb silences media", R.string.status_media_silenced),
        MEDIA_ELSEWHERE("media not on the phone's speaker", R.string.status_media_elsewhere);

        /** For the log and Settings' report of the last alarm. */
        final String reason;
        /** The alarm screen's status line. */
        final int status;

        NoVideo(String reason, int status) {
            this.reason = reason;
            this.status = status;
        }
    }

    private static RingService current;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable screenCheck = () -> {
        if (!this.screenShown) {
            startTone(PhoneSetting.FULL_SCREEN.ok(this)
                    ? "alarm screen not shown"
                    : "alarm screen not shown: full-screen alarms are off");
        }
    };
    private final Runnable videoCheck = () -> {
        if (!this.videoPlaying) startTone("video did not start");
    };
    private final Runnable stallCheck = () -> {
        if (!this.videoPlaying) startTone("video stopped playing");
    };
    private final Runnable limit = this::stopByLimit;

    private Alarm alarm;
    /** Counts rings, so an alarm screen can tell its ring from one that replaced it. */
    private int session;
    private boolean test;
    private long startedAt;
    private VolumeRamp ramp;
    private boolean screenShown;
    private boolean videoPlaying;
    private boolean videoEverPlayed;
    private Listener listener;

    private AudioManager audio;
    private BackupTone tone;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private MediaVolume volume;
    private YouTubeApp youTube;
    /** Where media played at the last look: the video carries the ring only from the speaker. */
    private MediaOutput media;
    /** The video went to the YouTube app: the ramp moves to the phone's media volume. */
    private boolean handedOff;
    private int lastStreamIndex = -1;
    private final Runnable externalCheck = this::checkExternal;
    /** The latest start: stopping by it leaves alone an alarm that started the service a moment ago. */
    private int lastStart;

    /** Rings the stored alarm {@code id} now. Called from the alarm broadcast. */
    static void ring(Context context, int id) {
        Intent intent = new Intent(context, RingService.class).setAction(ACTION_RING).putExtra(Scheduler.EXTRA_ID, id);
        context.startForegroundService(intent);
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

    /** The ringing service, or null when nothing rings. Main thread only. */
    static RingService current() {
        return current;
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
        switch (intent.getAction()) { // never null: not sticky, so nothing restarts it without an intent
            case ACTION_RING:
                ring(AlarmStore.get(this, intent.getIntExtra(Scheduler.EXTRA_ID, 0)), false);
                Ringer.releaseAwake(); // a ring holds its own wake lock by now
                break;
            case ACTION_TEST:
                ring(draftFrom(intent), true);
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
                throw new IllegalArgumentException(intent.getAction());
        }
        return START_NOT_STICKY;
    }

    /** Rings {@code next}, in place of the alarm that rings now, if one does. */
    private void ring(Alarm next, boolean test) {
        if (next == null) { // deleted since it came due
            nothingToRing();
            return;
        }
        if (!toForeground(Notifications.ringing(this, next, false))) {
            if (!test) Ringer.couldNotRing(this, next);
            if (alarm == null) stopSelf(lastStart);
            return;
        }
        if (alarm != null) endRinging();
        begin(next, test);
    }

    /** Started for a media volume to put back, or an alarm that is gone. What rings already, rings on. */
    private void nothingToRing() {
        if (alarm != null) return;
        toForeground(Notifications.unseen(this));
        volume.takeOver();
        volume.restore();
        shutDown();
    }

    /** Shows the service's notification, which Android asks for within seconds of its start. False when it refuses. */
    private boolean toForeground(Notification notification) {
        try {
            startForeground(Notifications.ID_RINGING, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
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

    private void begin(Alarm alarm, boolean test) {
        media = MediaOutput.now(this);
        this.alarm = alarm;
        this.test = test;
        session++;
        current = this;
        startedAt = SystemClock.elapsedRealtime();
        ramp = VolumeRamp.of(alarm, VolumeCurve.of(audio));
        screenShown = false;
        videoPlaying = false;
        videoEverPlayed = false;
        handedOff = false;
        lastStreamIndex = -1;
        Log.i(Scheduler.TAG, "ringing alarm " + alarm.id + (test ? " (test)" : "") + ", " + media
                + ", volume " + ramp.describe());
        if (!test) RingReport.begin(this, alarm);

        int limitMinutes = AlarmStore.ringLimitMinutes(this);
        wakeLock.acquire((limitMinutes + 1) * 60_000L);
        if (alarm.vibrate) {
            vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION, 0), BackupTone.attributes());
        }
        handler.postDelayed(limit, limitMinutes * 60_000L);
        handler.post(tick);

        youTube.forgetPause();
        volume.takeOver();
        NoVideo why = noVideo();
        if (why != null) {
            startTone(why.reason);
        } else {
            // The in-app player carries the ramp; the phone's media volume sits at the top level.
            volume.set(ramp.topStep());
            handler.postDelayed(screenCheck, SCREEN_TIMEOUT_MILLIS);
        }
        openScreen();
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
     * Why the video does not carry the ring, or null while it does: there is one, WebView can run
     * (not before the first unlock), and media can be heard from the phone.
     */
    NoVideo noVideo() {
        if (alarm == null || !alarm.hasVideo()) return NoVideo.NO_VIDEO;
        if (!getSystemService(UserManager.class).isUserUnlocked()) return NoVideo.LOCKED_SINCE_BOOT;
        switch (media.hearing) {
            case SILENCED:
                return NoVideo.MEDIA_SILENCED;
            case ELSEWHERE:
                return NoVideo.MEDIA_ELSEWHERE;
            default:
                return null;
        }
    }

    boolean canPlayVideo() {
        return noVideo() == null;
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
            toForeground(Notifications.ringing(this, alarm, true));
        }
        screenShown = true;
        handler.removeCallbacks(screenCheck);
        if (canPlayVideo() && !videoPlaying && !handedOff) {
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
        applyStreamRamp();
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

    /** The ramp on the phone's media volume, step by step (the YouTube app's own volume is out of reach). */
    private void applyStreamRamp() {
        int index = ramp.streamStep(elapsed());
        if (index != lastStreamIndex) {
            Log.i(Scheduler.TAG, "media volume step " + index);
            lastStreamIndex = index;
            volume.set(index);
        }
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
        volume.putBack(this::shutDown);
    }

    /** The notification goes; the service too, or stays unseen while a pause waits for YouTube to start. */
    private void shutDown() {
        stopForeground(STOP_FOREGROUND_REMOVE);
        youTube.whenPaused(() -> stopSelf(lastStart));
    }

    @Override
    public void onDestroy() {
        if (alarm != null) {
            endRinging();
            volume.restore();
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
        if (handedOff) applyStreamRamp();
        handler.postDelayed(tick, TICK_MILLIS);
    }

    /**
     * Headphones connected, or Do Not Disturb turned on, during the ring: the video would no
     * longer be heard from the phone. The tone takes over for the rest of the ring; the alarm
     * screen stops its video, and the YouTube app is paused.
     */
    private void checkHearing() {
        MediaOutput now = MediaOutput.now(this);
        if (now.hearing == MediaOutput.Hearing.SPEAKER) return;
        media = now;
        Log.i(Scheduler.TAG, "the video no longer carries the ring: " + now);
        handler.removeCallbacks(screenCheck);
        stopVideoChecks();
        endHandOff();
        startTone(now.toString());
        if (listener != null) listener.onVideoDropped(noVideo());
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
        // After a handoff without the audio focus: the YouTube app pauses for a focus loss and
        // would wait for the focus to come back, which only happens once it plays again.
        tone.start(ramp.gain(elapsed()), !handedOff);
    }

    private void stopTone() {
        if (tone == null) return;
        Log.i(Scheduler.TAG, "backup tone stopped");
        tone.stop();
        tone = null;
    }
}
