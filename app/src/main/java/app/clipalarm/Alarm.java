package app.clipalarm;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** One alarm and everything about how it rings. Plain data with a JSON form. */
public final class Alarm {
    public static final int[] RAMP_CHOICES = {15, 30, 60, 120, 180, 300, 600};
    public static final int[] SNOOZE_CHOICES = {0, 3, 5, 9, 10, 15, 20, 30};

    public int id;
    public int hour = 7;
    public int minute = 0;
    /** Repeat days: bit (DayOfWeek.getValue() - 1), so Monday is bit 0. 0 rings once. */
    public int days;
    public boolean enabled = true;
    public String label = "";
    public String videoId = "";
    public String videoTitle = "";
    public int startSeconds;
    /**
     * Hand the video to the YouTube app once the phone is unlocked (its sign-in, so Premium). Else it
     * plays on the alarm screen, which works on the lock screen.
     */
    public boolean inYouTubeApp;
    public int rampSeconds = 60;
    /** Loudness at the start and at the top of the ramp, in percent of the phone's media range. */
    public int startVolume = 5;
    public int maxVolume = 70;
    /** 0 turns snooze off. */
    public int snoozeMinutes = 9;
    public boolean vibrate = true;
    /** For heavy sleepers: the alarm stops only once a sum is solved on its screen. */
    public boolean solveToStop;
    /** When a snoozed ring comes back, epoch milliseconds; 0 when not snoozed. */
    public long snoozedUntil;
    /**
     * The date of a ring left out ("Skip next ring"), an epoch day; 0 when none is. A date, not
     * an instant: after a time-zone change the same ring (Monday 7:00) is still the one skipped.
     */
    public long skippedDay;

    public boolean repeats() {
        return days != 0;
    }

    public boolean hasDay(DayOfWeek day) {
        return (days & bit(day)) != 0;
    }

    public static int bit(DayOfWeek day) {
        return 1 << (day.getValue() - 1);
    }

    public boolean hasVideo() {
        return VideoLink.isValidId(videoId);
    }

    /** Switches it on or off: a snooze or a skip from before is over. */
    public void switchTo(boolean on) {
        enabled = on;
        snoozedUntil = 0;
        skippedDay = 0;
    }

    /**
     * Its ring booked for {@code booked} (epoch ms) has come: a snooze is over, and a one-time
     * alarm is done. Not after its snooze, though: it was off by then, so one that is on was
     * switched on again since, for its next time.
     */
    public void comeDue(long booked) {
        boolean snooze = booked == snoozedUntil;
        snoozedUntil = 0;
        if (!repeats() && !snooze) enabled = false;
    }

    public Alarm copy() {
        return fromJson(toJson());
    }

    /** Puts every value back in its range, so a damaged store cannot break ringing. */
    public void clamp() {
        hour = clamp(hour, 0, 23);
        minute = clamp(minute, 0, 59);
        days &= 0x7f;
        if (label == null) label = "";
        if (videoTitle == null) videoTitle = "";
        if (!VideoLink.isValidId(videoId)) videoId = "";
        startSeconds = clamp(startSeconds, 0, 24 * 3600);
        rampSeconds = clamp(rampSeconds, 0, 3600);
        maxVolume = clamp(maxVolume, 1, 100);
        startVolume = clamp(startVolume, 1, maxVolume);
        snoozeMinutes = clamp(snoozeMinutes, 0, 120);
        if (snoozedUntil < 0) snoozedUntil = 0;
        if (skippedDay < 0) skippedDay = 0;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private JSONObject toJson() {
        try {
            return new JSONObject()
                    .put("id", id)
                    .put("hour", hour)
                    .put("minute", minute)
                    .put("days", days)
                    .put("enabled", enabled)
                    .put("label", label)
                    .put("videoId", videoId)
                    .put("videoTitle", videoTitle)
                    .put("startSeconds", startSeconds)
                    .put("player", inYouTubeApp ? 1 : 0)
                    .put("rampSeconds", rampSeconds)
                    .put("startVolume", startVolume)
                    .put("maxVolume", maxVolume)
                    .put("snoozeMinutes", snoozeMinutes)
                    .put("vibrate", vibrate)
                    .put("solveToStop", solveToStop)
                    .put("snoozedUntil", snoozedUntil)
                    .put("skippedDay", skippedDay);
        } catch (JSONException e) {
            throw new IllegalStateException(e); // for a number that is not finite: there is none
        }
    }

    /** Missing fields take their defaults, so older stores keep loading. */
    private static Alarm fromJson(JSONObject o) {
        Alarm a = new Alarm();
        a.id = o.optInt("id", 0);
        a.hour = o.optInt("hour", a.hour);
        a.minute = o.optInt("minute", a.minute);
        a.days = o.optInt("days", a.days);
        a.enabled = o.optBoolean("enabled", a.enabled);
        a.label = o.optString("label", a.label);
        a.videoId = o.optString("videoId", a.videoId);
        a.videoTitle = o.optString("videoTitle", a.videoTitle);
        a.startSeconds = o.optInt("startSeconds", a.startSeconds);
        a.inYouTubeApp = o.optInt("player", 0) == 1;
        a.rampSeconds = o.optInt("rampSeconds", a.rampSeconds);
        a.startVolume = o.optInt("startVolume", a.startVolume);
        a.maxVolume = o.optInt("maxVolume", a.maxVolume);
        a.snoozeMinutes = o.optInt("snoozeMinutes", a.snoozeMinutes);
        a.vibrate = o.optBoolean("vibrate", a.vibrate);
        a.solveToStop = o.optBoolean("solveToStop", a.solveToStop);
        a.snoozedUntil = o.optLong("snoozedUntil", a.snoozedUntil);
        a.skippedDay = o.optLong("skippedDay", a.skippedDay);
        long skippedRing = o.optLong("skippedRing", 0); // before 0.13: the ring's instant
        if (!o.has("skippedDay") && skippedRing > 0) {
            a.skippedDay = Instant.ofEpochMilli(skippedRing).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();
        }
        a.clamp();
        return a;
    }

    /** This alarm as text, for an intent or a screen's saved state; {@link #fromText} reads it. */
    public String toText() {
        return toJson().toString();
    }

    public static Alarm fromText(String text) {
        try {
            return fromJson(new JSONObject(text));
        } catch (JSONException e) {
            throw new IllegalArgumentException(text, e);
        }
    }

    public static String listToJson(List<Alarm> alarms) {
        JSONArray array = new JSONArray();
        for (Alarm a : alarms) array.put(a.toJson());
        return array.toString();
    }

    /** The alarms in {@code json}; an unreadable store gives an empty list rather than a crash. */
    public static List<Alarm> listFromJson(String json) {
        List<Alarm> alarms = new ArrayList<>();
        if (json == null || json.isEmpty()) return alarms;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.optJSONObject(i);
                if (o != null) alarms.add(fromJson(o));
            }
        } catch (JSONException e) {
            return new ArrayList<>();
        }
        return alarms;
    }
}
