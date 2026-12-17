package app.clipalarm;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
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
import android.view.KeyEvent;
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
    static final String EXTRA_ALARM = "app.clipalarm.extra.ALARM";

    /** Without the alarm screen on top by then (the phone was in use: a heads-up instead), the tone. */
    private static final long SCREEN_TIMEOUT_MILLIS = 4_000;
    /** The video gets this long to start once the alarm screen shows (page, player, maybe an ad). */
    private static final long VIDEO_START_TIMEOUT_MILLIS = 40_000;
    /** A video that stops playing (buffering, network lost, paused) for this long brings the tone. */
    private static final long STALL_TIMEOUT_MILLIS = 20_000;
    private static final long TICK_MILLIS = 250;
    private static final long[] VIBRATION = {0, 600, 900};

    /** The alarm screen, told when ringing ends. */
    interface Listener {
        void onRingEnded();
    }

    private static RingService current;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private final Runnable screenCheck = () -> {
        if (!this.screenShown) {
            startTone(Notifications.fullScreenAllowed(this)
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
    private AudioFocusRequest toneFocus;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private int savedMusicVolume = -1;
    /** The output the saved media volume belongs to ({@link MediaOutput#routeId}). */
    private int savedMusicRoute;
    /** Whether the phone's media can be heard from the phone; the video carries the ring only then. */
    private MediaOutput.Hearing hearing = MediaOutput.Hearing.SPEAKER;
    /** The video went to the YouTube app: the ramp moves to the phone's media volume. */
    private boolean handedOff;
    private int lastStreamIndex = -1;
    private final Runnable externalCheck = this::checkExternal;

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

    /** The ringing service, or null when nothing rings. Main thread only. */
    static RingService current() {
        return current;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        audio = getSystemService(AudioManager.class);
        vibrator = getSystemService(Vibrator.class);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_RING.equals(action) || ACTION_TEST.equals(action)) {
            Alarm next = ACTION_RING.equals(action)
                    ? AlarmStore.get(this, intent.getIntExtra(Scheduler.EXTRA_ID, 0))
                    : draftFrom(intent);
            // startForeground first: a foreground-service start must reach it within seconds,
            // even when there turns out to be nothing to ring.
            Notifications.createChannels(this);
            Alarm shown = next != null ? next : alarm != null ? alarm : new Alarm();
            try {
                startForeground(Notifications.ID_RINGING, notification(shown), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } catch (RuntimeException e) {
                // Android refused the foreground start: nothing can ring from here.
                Log.w(Scheduler.TAG, "ringing service not allowed in the foreground", e);
                Ringer.releaseAwake();
                if (next != null && ACTION_RING.equals(action)) Notifications.couldNotRing(this, next);
                if (alarm == null) stopSelf();
                return START_NOT_STICKY;
            }
            if (next == null) {
                Ringer.releaseAwake();
                // The alarm was deleted meanwhile: keep ringing what rings, if anything.
                if (alarm == null) shutDown();
                return START_NOT_STICKY;
            }
            if (alarm != null) endRinging(); // a second alarm replaces the first
            begin(next, ACTION_TEST.equals(action));
        } else if (ACTION_STOP.equals(action)) {
            stop();
        } else if (ACTION_SNOOZE.equals(action)) {
            snooze();
        } else if (alarm == null) {
            // Restarted by the system with nothing to ring.
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private static Alarm draftFrom(Intent intent) {
        List<Alarm> list = Alarm.listFromJson(intent.getStringExtra(EXTRA_ALARM));
        return list.isEmpty() ? null : list.get(0);
    }

    private void begin(Alarm alarm, boolean test) {
        VolumeReturn.finishNow(); // a ring that just ended: its volume back, before this one saves it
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
        hearing = MediaOutput.check(this);
        Log.i(Scheduler.TAG, "ringing alarm " + alarm.id + (test ? " (test)" : "") + ", " + MediaOutput.describe(this)
                + ", volume " + ramp.describe());
        if (!test) RingReport.begin(this, alarm);

        int limitMinutes = AlarmStore.ringLimitMinutes(this);
        PowerManager pm = getSystemService(PowerManager.class);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClipAlarm:ring");
        wakeLock.acquire((limitMinutes + 1) * 60_000L);
        Ringer.releaseAwake();

        startForeground(Notifications.ID_RINGING, notification(alarm), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        if (alarm.vibrate) startVibration();
        handler.postDelayed(limit, limitMinutes * 60_000L);
        handler.post(tick);

        if (!canPlayVideo()) {
            startTone(!alarm.hasVideo() ? "no video"
                    : !userUnlocked() ? "phone not unlocked since reboot"
                    : MediaOutput.describe(this));
        } else {
            // The in-app player carries the ramp; the phone's media volume sits at the top level.
            setMusicVolume(ramp.topStep());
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
     * Whether the video carries the ring: there is one, WebView can run (not before the first
     * unlock), and media can be heard from the phone (not on headphones, not silenced).
     */
    boolean canPlayVideo() {
        return alarm != null && alarm.hasVideo() && userUnlocked() && hearing == MediaOutput.Hearing.SPEAKER;
    }

    private boolean userUnlocked() {
        return getSystemService(UserManager.class).isUserUnlocked();
    }

    /** The alarm screen's status line when the video does not play. */
    int statusWithoutVideo() {
        if (alarm == null || !alarm.hasVideo()) return R.string.status_no_video;
        if (!userUnlocked()) return R.string.status_locked_since_boot;
        return hearing == MediaOutput.Hearing.SILENCED ? R.string.status_media_silenced : R.string.status_media_elsewhere;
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

    /** The in-app player's volume (0–100) now. */
    int playerVolume() {
        return ramp == null ? 100 : ramp.playerVolume(elapsed());
    }

    void setListener(Listener l) {
        listener = l;
    }

    void clearListener(Listener l) {
        if (listener == l) listener = null;
    }

    // --- Reports from the alarm screen ---------------------------------------------------

    void onScreenShown() {
        if (!screenShown) report("alarm screen shown");
        if (!screenShown && alarm != null) {
            // The screen is up: the notification no longer needs to open it, and must not stay
            // a heads-up over the alarm screen's clock (it is one when the phone is in use, as
            // for Test). The quiet form takes the heads-up down.
            Notifications.notify(this, Notifications.ID_RINGING, notification(alarm, false));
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
        videoPlaying = false;
        handler.removeCallbacks(videoCheck);
        handler.removeCallbacks(stallCheck);
        startTone("alarm screen left");
    }

    /** A YouTube player state: 1 is playing; anything else for a while brings the tone. */
    void onPlayerState(int state) {
        // Paused for the YouTube app, or no longer heard: the tone rings whatever the player does.
        if (handedOff || !canPlayVideo()) return;
        if (state == 1) {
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
        videoPlaying = false;
        handler.removeCallbacks(videoCheck);
        handler.removeCallbacks(stallCheck);
        startTone(RingReport.playerError(code));
    }

    // --- The YouTube app ----------------------------------------------------------------------

    static final String YOUTUBE_PACKAGE = "com.google.android.youtube";

    boolean handedOff() {
        return handedOff;
    }

    /**
     * Moves the video to the YouTube app at {@code positionSeconds}: it plays there with the
     * account signed in to that app (Premium: no ads). The ramp goes on through the phone's
     * media volume. Must be called while the alarm screen is on top and the phone unlocked, so
     * Android lets the app start the YouTube app. False when the YouTube app is missing.
     */
    boolean handOff(int positionSeconds) {
        if (!canPlayVideo()) return false;
        Intent watch = new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse(VideoLink.watchUrl(alarm.videoId, Math.max(0, positionSeconds))))
                .setPackage(YOUTUBE_PACKAGE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (watch.resolveActivity(getPackageManager()) == null) return false;
        try {
            startActivity(watch);
        } catch (RuntimeException e) {
            // Nothing changed yet: the in-app player, its volume and its checks go on.
            Log.w(Scheduler.TAG, "YouTube app did not start", e);
            return false;
        }
        Log.i(Scheduler.TAG, "handing the video to the YouTube app at " + positionSeconds + " s");
        report("video handed to the YouTube app");
        handedOff = true;
        videoPlaying = false;
        handler.removeCallbacks(screenCheck);
        handler.removeCallbacks(videoCheck);
        handler.removeCallbacks(stallCheck);
        stopTone();
        applyStreamRamp();
        handler.postDelayed(externalCheck, VIDEO_START_TIMEOUT_MILLIS);
        return true;
    }

    static boolean youTubeInstalled(Context context) {
        try {
            context.getPackageManager().getPackageInfo(YOUTUBE_PACKAGE, 0);
            return true;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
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
            setMusicVolume(index);
        }
    }

    /**
     * Pauses the YouTube app. The pause key reaches its media session at once. Taking the audio
     * focus for good also pauses it, and keeps it paused, but Android first fades it out: on the
     * Android 16 emulator it played on for 2.4 s, at the media volume put back meanwhile.
     */
    private void pauseYouTube() {
        long now = SystemClock.uptimeMillis();
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
        audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0));
        AudioFocusRequest grab = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build())
                .build();
        audio.requestAudioFocus(grab);
        audio.abandonAudioFocusRequest(grab);
    }

    // --- Stop and snooze ------------------------------------------------------------------

    void stop() {
        if (alarm != null) Log.i(Scheduler.TAG, "alarm " + alarm.id + " stopped");
        report("stopped");
        endRinging();
        shutDown();
    }

    void snooze() {
        if (alarm == null) {
            shutDown();
            return;
        }
        if (alarm.snoozeMinutes <= 0) {
            stop();
            return;
        }
        long until = System.currentTimeMillis() + alarm.snoozeMinutes * 60_000L;
        if (!test) {
            Alarm stored = AlarmStore.get(this, alarm.id);
            if (stored != null) {
                stored.snoozedUntil = until;
                AlarmStore.save(this, stored);
                Scheduler.schedule(this, stored, ZonedDateTime.now());
                postSnoozed(stored, until);
            }
        }
        Log.i(Scheduler.TAG, "alarm " + alarm.id + " snoozed for " + alarm.snoozeMinutes + " min");
        report("snoozed for " + alarm.snoozeMinutes + " min");
        endRinging();
        shutDown();
    }

    private void stopByLimit() {
        if (alarm == null) return;
        int minutes = AlarmStore.ringLimitMinutes(this);
        Log.i(Scheduler.TAG, "alarm " + alarm.id + " reached the ring limit");
        report("ring limit reached");
        if (!test) Notifications.stoppedByLimit(this, alarm, minutes);
        stop();
    }

    /**
     * Ends the current ring: sound, vibration, volume, timers. The service stays for a replacing
     * alarm. Every sound stops before the media volume goes back: a video still playing then
     * would play on at the phone's own volume.
     */
    private void endRinging() {
        handler.removeCallbacksAndMessages(null);
        Listener l = listener;
        listener = null;
        alarm = null;
        if (l != null) l.onRingEnded(); // the alarm screen stops its video at once
        stopTone();
        if (handedOff) pauseYouTube();
        handedOff = false;
        vibrator.cancel();
        restoreMusicVolume();
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        wakeLock = null;
    }

    private void shutDown() {
        if (current == this) current = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (alarm != null) endRinging();
        if (current == this) current = null;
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
        MediaOutput.Hearing now = MediaOutput.check(this);
        if (now == MediaOutput.Hearing.SPEAKER) return;
        hearing = now;
        Log.i(Scheduler.TAG, "the video no longer carries the ring: " + MediaOutput.describe(this));
        handler.removeCallbacks(screenCheck);
        handler.removeCallbacks(videoCheck);
        handler.removeCallbacks(stallCheck);
        handler.removeCallbacks(externalCheck);
        videoPlaying = false;
        if (handedOff) pauseYouTube();
        handedOff = false;
        startTone(MediaOutput.describe(this));
    }

    private void startTone(String why) {
        if (tone != null || alarm == null) return;
        Log.i(Scheduler.TAG, "backup tone: " + why);
        report("backup tone: " + why);
        if (!handedOff) {
            // Not after a handoff: the YouTube app pauses for a focus loss and would wait for
            // the focus to come back, which only happens once it plays again: it never would.
            toneFocus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(BackupTone.attributes())
                    .build();
            audio.requestAudioFocus(toneFocus);
        }
        tone = new BackupTone(this, AlarmStore.backupTone(this));
        tone.start(ramp.gain(elapsed()));
    }

    private void stopTone() {
        if (tone == null) return;
        Log.i(Scheduler.TAG, "backup tone stopped");
        tone.stop();
        tone = null;
        if (toneFocus != null) audio.abandonAudioFocusRequest(toneFocus);
        toneFocus = null;
    }

    private void startVibration() {
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION, 0), attributes);
    }

    private void setMusicVolume(int index) {
        try {
            if (savedMusicVolume < 0) {
                savedMusicVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                savedMusicRoute = MediaOutput.routeId(audio);
            }
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0);
        } catch (SecurityException e) {
            Log.w(Scheduler.TAG, "cannot set media volume", e);
        }
    }

    /** Puts the media volume back once the video is quiet ({@link VolumeReturn}). */
    private void restoreMusicVolume() {
        if (savedMusicVolume < 0) return;
        VolumeReturn.start(this, savedMusicVolume, savedMusicRoute);
        savedMusicVolume = -1;
    }

    // --- Notifications ------------------------------------------------------------------------

    /** The group of the ringing notification once the alarm screen is up; nothing else is in it. */
    private static final String QUIET_GROUP = "ringing_quiet";

    private Notification notification(Alarm alarm) {
        return notification(alarm, true);
    }

    private Notification notification(Alarm alarm, boolean fullScreen) {
        Intent screen = new Intent(this, RingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        PendingIntent full = PendingIntent.getActivity(this, 0, screen,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String title = alarm.label.isEmpty() ? getString(R.string.ringing_title) : alarm.label;
        String text = Format.time(this, alarm.hour, alarm.minute)
                + (alarm.hasVideo() && !alarm.videoTitle.isEmpty() ? " · " + alarm.videoTitle : "");
        Notification.Builder b = new Notification.Builder(this, Notifications.CHANNEL_RINGING)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(full);
        if (fullScreen) {
            b.setFullScreenIntent(full, true);
        } else {
            // Quiet: a group child that leaves alerting to its summary (there is none) is never a
            // heads-up, and Android takes down the heads-up it was. Dropping only the full-screen
            // intent is not enough: the heads-up stays until it is swiped away.
            b.setGroup(QUIET_GROUP).setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY);
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        if (alarm.snoozeMinutes > 0) {
            b.addAction(new Notification.Action.Builder(null, getString(R.string.snooze), serviceAction(ACTION_SNOOZE)).build());
        }
        // A "solve a sum" alarm stops only on its screen, once the sum is solved.
        if (!alarm.solveToStop) {
            b.addAction(new Notification.Action.Builder(null, getString(R.string.stop), serviceAction(ACTION_STOP)).build());
        }
        return b.build();
    }

    private PendingIntent serviceAction(String action) {
        Intent intent = new Intent(this, RingService.class).setAction(action);
        return PendingIntent.getService(this, action.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE);
    }

    private void postSnoozed(Alarm alarm, long until) {
        Intent cancel = new Intent(this, AlarmReceiver.class)
                .setAction(AlarmReceiver.ACTION_CANCEL_SNOOZE)
                .putExtra(Scheduler.EXTRA_ID, alarm.id);
        PendingIntent cancelPending = PendingIntent.getBroadcast(this, alarm.id, cancel,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String time = Format.time(this, Scheduler.atMillis(until));
        Notifications.notify(this, Notifications.snoozedId(alarm.id),
                new Notification.Builder(this, Notifications.CHANNEL_SNOOZED)
                        .setSmallIcon(R.drawable.ic_stat_alarm)
                        .setContentTitle(getString(R.string.snoozed_title, time))
                        .setContentText(alarm.label.isEmpty() ? alarm.videoTitle : alarm.label)
                        .setCategory(Notification.CATEGORY_ALARM)
                        .setOngoing(true)
                        .setContentIntent(Notifications.openApp(this))
                        .addAction(new Notification.Action.Builder(null, getString(R.string.cancel_snooze), cancelPending)
                                .build())
                        .build());
    }
}
