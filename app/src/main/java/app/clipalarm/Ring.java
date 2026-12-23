package app.clipalarm;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import java.time.ZonedDateTime;

/**
 * One ring of an alarm, from its start until it is stopped, snoozed, out of time or replaced by
 * another alarm's: what sounds, and how loud. The video carries it, on the alarm screen or in the
 * YouTube app, and the backup tone whenever no video is heard ({@link ToneRule}).
 *
 * <p>{@link RingService} holds it and what outlasts it: the phone's media volume, the YouTube app,
 * the notification. {@link RingActivity} shows it and tells it what the screen and its video do;
 * once the ring is over, it takes no more of that. Main thread only.
 */
final class Ring {
    /** What it rings for. */
    enum Kind {
        /** Its time has come, or its snooze is over. */
        DUE,
        /** The app died in the alarm's ring: this one goes on without the video, the likeliest cause. */
        AGAIN,
        /** The editor's or the list's Test: it books nothing, and Settings' report leaves it out. */
        TEST
    }

    /** The alarm screen, told what changes during the ring. */
    interface Listener {
        /** Stopped, snoozed, out of time, or replaced by another alarm. */
        void onRingEnded();

        /** The video no longer carries the ring ({@code why}): the backup tone does. */
        void onVideoDropped(NoVideo why);
    }

    private static final long TICK_MILLIS = 250;
    /** How often the ring's guard ({@link Ringer#guard}) is moved ahead: well before it comes due. */
    private static final long GUARD_EVERY_MILLIS = 10_000;
    private static final long[] VIBRATION = {0, 600, 900};

    final Alarm alarm;
    final Kind kind;
    /** After this it stops by itself (Settings' ring limit). */
    final long limitMillis;
    private final RingService service;
    private final Vibrator vibrator;
    private final VolumeRamp ramp;
    private final ToneRule rule = new ToneRule();
    private final long startedAt = SystemClock.elapsedRealtime();
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** See {@link #noVideo()}. */
    private NoVideo noVideo;
    /** See {@link #handedOff()}. */
    private boolean handedOff;
    private boolean screenShown;
    /** The backup tone while it sounds, else null. */
    private BackupTone tone;
    /** The phone's media volume step this ring has set, or -1. */
    private int mediaStep = -1;
    private long guardAt;
    private Listener listener;
    private boolean over;

    /** Starts ringing. */
    Ring(RingService service, Alarm alarm, Kind kind) {
        this.service = service;
        this.alarm = alarm;
        this.kind = kind;
        limitMillis = AlarmStore.ringLimitMinutes(service) * 60_000L;
        vibrator = service.getSystemService(Vibrator.class);
        ramp = VolumeRamp.of(alarm, VolumeCurve.of(service.audio));
        MediaOutput media = MediaOutput.now(service);
        noVideo = NoVideo.at(service, alarm, media);
        if (kind == Kind.AGAIN && noVideo == null) noVideo = NoVideo.PLAYER_DIED;
        Log.i(Scheduler.TAG, "ringing alarm " + alarm.id + " (" + kind + "), " + media + ", volume " + ramp.describe());

        if (kind == Kind.DUE) RingReport.begin(service, alarm);
        if (kind == Kind.AGAIN) report("ringing again: the app had stopped");
        if (alarm.vibrate) {
            vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION, 0), BackupTone.attributes());
        }
        if (noVideo != null) fail(noVideo.reason);
        tick();
    }

    private long elapsed() {
        return SystemClock.elapsedRealtime() - startedAt;
    }

    /** What changes with time: the volume, and what no one tells the ring. */
    private void tick() {
        long now = elapsed();
        if (now >= limitMillis) {
            end("ring limit reached");
            return;
        }
        if (kind == Kind.DUE && now >= guardAt) {
            Ringer.guard(service, alarm.id);
            guardAt = now + GUARD_EVERY_MILLIS;
        }
        if (noVideo == null) {
            // Headphones connected, or Do Not Disturb turned on: a video would go on unheard.
            MediaOutput media = MediaOutput.now(service);
            if (media.unheard != null) dropVideo(media.unheard, media.toString());
        }
        if (handedOff) {
            // The YouTube app's own volume is out of reach: the ramp goes on through the phone's.
            setMediaStep(ramp.streamStep(now));
            onVideo(service.youTube.playing());
        }
        sound();
        handler.postDelayed(this::tick, TICK_MILLIS);
    }

    // --- What the alarm screen shows -------------------------------------------------------------

    /**
     * Why the video does not carry the ring, or null while it does. Decided as the ring starts, and
     * when the video is dropped during it: from then on the tone rings to the end.
     */
    NoVideo noVideo() {
        return noVideo;
    }

    /** The video went to the YouTube app. */
    boolean handedOff() {
        return handedOff;
    }

    /** Whether the video is the alarm screen's to play. */
    boolean videoHere() {
        return !over && noVideo == null && !handedOff;
    }

    boolean over() {
        return over;
    }

    /** The in-app player's volume (1–100) now. */
    int playerVolume() {
        return ramp.playerVolume(elapsed());
    }

    void setListener(Listener screen) {
        listener = screen;
    }

    // --- What the alarm screen tells -------------------------------------------------------------

    void onScreenShown() {
        if (over || screenShown) return;
        screenShown = true;
        report("alarm screen shown");
        service.quietNotification();
        if (!videoHere()) return;
        // The in-app player carries the ramp; the phone's media volume sits at the top level. Not
        // sooner: what another app was playing would be heard at it until that app had paused.
        setMediaStep(ramp.topStep());
        rule.screenShown(elapsed());
    }

    /** The screen went to the background, and its video stopped. In the YouTube app it plays on. */
    void onScreenHidden() {
        if (over || !screenShown) return;
        screenShown = false;
        if (!handedOff) fail("alarm screen left");
    }

    /** {@code screen} closed. One that opened since may show the ring by now. */
    void onScreenClosed(Listener screen) {
        if (listener != screen) return;
        listener = null;
        onScreenHidden();
    }

    /** A YouTube player state. One that comes late, from a video just paused, counts for nothing. */
    void onPlayerState(int state) {
        if (videoHere()) onVideo(screenShown && state == VideoPlayer.PLAYING);
    }

    void onPlayerError(PlayerError error) {
        if (videoHere()) fail(error.toString());
    }

    void onPlayerReload() {
        if (videoHere()) report("loading the video again");
    }

    /** WebView's own process ended, by a crash or for memory: the video will not play again in this ring. */
    void onPlayerDied() {
        if (videoHere()) dropVideo(NoVideo.PLAYER_DIED, NoVideo.PLAYER_DIED.reason);
    }

    /**
     * Moves the video ({@link #videoHere}) to the YouTube app at {@code seconds}: it plays there
     * with the account signed in to that app (Premium: no ads), and the ramp goes on through the
     * phone's media volume. Only with the alarm screen showing and the phone unlocked: from
     * anywhere else Android opens nothing, and says nothing. False, with nothing changed, when
     * the YouTube app does not open.
     */
    boolean handOff(int seconds) {
        if (!service.youTube.play(alarm.videoId, seconds)) return false;
        report("video handed to the YouTube app at " + seconds + " s");
        handedOff = true;
        rule.handedOff(elapsed());
        setMediaStep(ramp.streamStep(elapsed()));
        sound();
        return true;
    }

    // --- Sound -----------------------------------------------------------------------------------

    /** Whether the video is heard now, here or in the YouTube app. */
    private void onVideo(boolean heard) {
        if (heard && (tone != null || !rule.played())) report("video playing");
        rule.video(elapsed(), heard);
        sound();
    }

    /** There is no video to wait for ({@code why}): the tone starts now, or goes on. */
    private void fail(String why) {
        if (tone != null) report(why);
        rule.fail(elapsed(), why);
        sound();
    }

    /** The video no longer carries the ring: the tone does, to its end. {@code what} happened, for the report. */
    private void dropVideo(NoVideo why, String what) {
        noVideo = why;
        leaveYouTube();
        fail(what);
        if (listener != null) listener.onVideoDropped(why);
    }

    private void leaveYouTube() {
        if (handedOff) service.youTube.pause();
        handedOff = false;
    }

    /** The tone sounds or not, as the rule says, and as loud as the ramp says. */
    private void sound() {
        long now = elapsed();
        if (!rule.sounds(now)) {
            stopTone();
        } else if (tone != null) {
            tone.setGain(ramp.gain(now));
        } else {
            report("backup tone: " + rule.why());
            tone = new BackupTone(service, AlarmStore.backupTone(service));
            tone.start(ramp.gain(now));
        }
    }

    private void stopTone() {
        if (tone == null) return;
        Log.i(Scheduler.TAG, "backup tone stopped");
        tone.stop();
        tone = null;
    }

    /** Sets the phone's media volume for the video, unless this ring has it there already. */
    private void setMediaStep(int step) {
        if (step == mediaStep) return;
        Log.i(Scheduler.TAG, "media volume step " + step);
        mediaStep = step;
        service.volume.set(step);
    }

    // --- The end ---------------------------------------------------------------------------------

    void stop() {
        end("stopped");
    }

    /** Stops now, to ring again after the alarm's snooze. An alarm with snooze off rings on. */
    void snooze() {
        if (over || alarm.snoozeMinutes == 0) return;
        Alarm stored = kind == Kind.TEST ? null : AlarmStore.get(service, alarm.id);
        if (stored != null) { // it may have been edited, or deleted, during the ring
            stored.snoozedUntil = System.currentTimeMillis() + alarm.snoozeMinutes * 60_000L;
            Scheduler.save(service, stored, ZonedDateTime.now());
        }
        end("snoozed for " + alarm.snoozeMinutes + " min");
    }

    private void end(String how) {
        if (over) return;
        report(how);
        silence();
        service.leave();
    }

    /** The ring is over, and nothing sounds. What comes next is the service's: a ring that replaces it, say. */
    void silence() {
        over = true;
        handler.removeCallbacksAndMessages(null);
        if (listener != null) listener.onRingEnded(); // the alarm screen stops its video at once
        listener = null;
        stopTone();
        leaveYouTube();
        vibrator.cancel();
    }

    /** Into the log, and into Settings' report of the last alarm. */
    private void report(String what) {
        Log.i(Scheduler.TAG, "alarm " + alarm.id + ": " + what);
        if (kind != Kind.TEST) RingReport.add(service, elapsed(), what);
    }
}
