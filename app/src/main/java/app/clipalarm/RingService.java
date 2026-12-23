package app.clipalarm;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

/**
 * The foreground service that rings: it holds the {@link Ring} going on and what a ring needs
 * around it. That is a phone kept awake, the ringing notification (its full-screen intent opens
 * {@link RingActivity}), other apps' sound paused, and, once the ring is over, the phone's own
 * media volume back and the YouTube app quiet, for which it stays.
 *
 * <p>Everything runs on the main thread.
 */
public class RingService extends Service {
    private static final String ACTION_RING = "app.clipalarm.action.RING";
    static final String ACTION_STOP = "app.clipalarm.action.STOP";
    static final String ACTION_SNOOZE = "app.clipalarm.action.SNOOZE";
    private static final String ACTION_PUT_VOLUME_BACK = "app.clipalarm.action.PUT_VOLUME_BACK";
    private static final String EXTRA_ALARM = "app.clipalarm.extra.ALARM";
    private static final String EXTRA_KIND = "app.clipalarm.extra.KIND";

    /** The service while it runs, else null. */
    private static RingService running;

    /**
     * The audio focus, from a ring's start until the phone's own media volume is back: other apps
     * pause what they play, and go on at that volume. The video takes it over when it plays, and
     * nothing takes it from the video: one that has only stalled, here or in the YouTube app, would
     * pause and wait to get it back, which would only happen once it plays again.
     */
    private final AudioFocusRequest focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(BackupTone.attributes())
            .build();
    AudioManager audio;
    MediaVolume volume;
    YouTubeApp youTube;
    private PowerManager.WakeLock wakeLock;
    /** The ring going on, or null. */
    private Ring ring;
    /**
     * Counts rings: the ringing notification's id. Each ring has one of its own, since Android opens
     * the alarm screen, or shows the pop-up, for a new notification only, and not for one that
     * changes from one alarm to the next.
     */
    private int rings;
    /** The latest start: stopping by it leaves alone an alarm that started the service a moment ago. */
    private int lastStart;

    /** Rings {@code alarm} now, in place of one that rings. From an alarm broadcast, or as a test from a screen. */
    static void ring(Context context, Alarm alarm, Ring.Kind kind) {
        context.startForegroundService(new Intent(context, RingService.class)
                .setAction(ACTION_RING)
                .putExtra(EXTRA_ALARM, alarm.toText())
                .putExtra(EXTRA_KIND, kind.name()));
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

    /** The ring going on, or null when nothing rings. */
    static Ring current() {
        return running == null ? null : running.ring;
    }

    /** Whether the service is there: to ring, or to see to what a ring left. */
    static boolean running() {
        return running != null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = this;
        Notifications.createChannels(this);
        audio = getSystemService(AudioManager.class);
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
                ring(Alarm.fromText(intent.getStringExtra(EXTRA_ALARM)),
                        Ring.Kind.valueOf(intent.getStringExtra(EXTRA_KIND)));
                Ringer.releaseAwake(); // a ring holds its own wake lock by now
                break;
            case ACTION_PUT_VOLUME_BACK:
                putVolumeBack();
                break;
            case ACTION_STOP:
                if (ring != null) ring.stop();
                else leave();
                break;
            case ACTION_SNOOZE:
                if (ring != null) ring.snooze();
                else leave();
                break;
            default:
                throw new IllegalArgumentException(action);
        }
        return START_NOT_STICKY;
    }

    private void ring(Alarm next, Ring.Kind kind) {
        if (kind == Ring.Kind.TEST && ring != null && ring.kind != Ring.Kind.TEST) {
            openScreen(); // a test does not end a real alarm: it leads there
            return;
        }
        if (!toForeground(rings + 1, Notifications.ringing(this, next, false))) {
            if (kind != Ring.Kind.TEST) Ringer.couldNotRing(this, next);
            if (ring == null) stopSelf(lastStart);
            return;
        }
        rings++;
        if (ring != null) ring.silence();
        youTube.forgetPause();
        volume.takeOver();
        audio.requestAudioFocus(focus);
        ring = new Ring(this, next, kind);
        wakeLock.acquire(ring.limitMillis + 60_000);
        openScreen();
    }

    /** Started for a media volume to put back. A ring going on sees to it as it ends. */
    private void putVolumeBack() {
        if (ring != null) return;
        toForeground(rings + 1, Notifications.unseen(this));
        volume.takeOver();
        volume.restore();
        shutDown();
    }

    /** The alarm screen is up: its notification need not open it any more, nor cover it. */
    void quietNotification() {
        toForeground(rings, Notifications.ringing(this, ring.alarm, true));
    }

    /**
     * Shows the service's notification, which Android asks for within seconds of its start, in place
     * of the one it showed. False when Android refuses.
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

    /** The ring is over: the service goes once the phone's own media volume is back, or is booked to be. */
    void leave() {
        ring = null;
        Ringer.unguard(this);
        volume.putBack(this::shutDown);
    }

    /**
     * The notification goes, and the service, with which other apps may play on. While it looks
     * after a video that YouTube still loads, it stays, unseen.
     */
    private void shutDown() {
        stopForeground(STOP_FOREGROUND_REMOVE);
        youTube.whenPaused(() -> {
            audio.abandonAudioFocusRequest(focus);
            stopSelf(lastStart);
        });
    }

    @Override
    public void onDestroy() {
        if (ring != null) {
            ring.silence();
            volume.restore();
            audio.abandonAudioFocusRequest(focus);
        }
        running = null;
        if (wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
