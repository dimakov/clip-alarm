package app.clipalarm;

import android.app.KeyguardManager;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.PowerManager;
import android.os.UserManager;
import android.text.format.DateUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * What the last alarm did, for Settings → Last alarm: when it rang, how the phone was at that
 * moment (screen, lock, connection), and each change of what played, with the time into the
 * ring ("0:13 video playing"). It says why a ring played the backup tone, after the fact, and
 * is where an alarm that did not ring at all is found. Test rings are left out. Written as it
 * happens, to the device-protected store, so a ring before the first unlock is reported too.
 * In English, like the log it mirrors.
 */
final class RingReport {
    private static final String KEY = "lastRing";
    static final int MAX_LINES = 40;

    private RingReport() {}

    /** {@code alarm} starts ringing: {@link #add} goes on from here. */
    static void begin(Context context, Alarm alarm) {
        report(context, alarm, System.currentTimeMillis(), line(0, "ringing: " + phoneState(context)));
    }

    /** The ring booked for {@code booked} (epoch ms) was found too late to ring. */
    static void missed(Context context, Alarm alarm, long booked) {
        long late = (System.currentTimeMillis() - booked) / 60_000;
        report(context, alarm, booked, "missed: the phone was off or could not ring, until " + late + " min later");
    }

    /** Android did not let {@code alarm} start ringing. */
    static void couldNotRing(Context context, Alarm alarm) {
        report(context, alarm, System.currentTimeMillis(), "could not ring: Android did not let the app start");
    }

    private static void report(Context context, Alarm alarm, long at, String what) {
        String when = DateUtils.formatDateTime(context, at,
                DateUtils.FORMAT_SHOW_WEEKDAY | DateUtils.FORMAT_ABBREV_WEEKDAY | DateUtils.FORMAT_SHOW_DATE
                        | DateUtils.FORMAT_ABBREV_MONTH | DateUtils.FORMAT_SHOW_TIME);
        String player = !alarm.hasVideo() ? "no video"
                : alarm.player == Alarm.PLAY_YOUTUBE_APP ? "plays in the YouTube app" : "plays in this app";
        save(context, when + " · " + (alarm.label.isEmpty() ? "Alarm" : alarm.label)
                + " (" + Format.time(context, alarm.hour, alarm.minute) + ", " + player + ")\n" + what);
    }

    static void add(Context context, long elapsedMillis, String what) {
        save(context, append(read(context), line(elapsedMillis, what), MAX_LINES));
    }

    /** The report, or "" when no alarm has rung. */
    static String read(Context context) {
        return AlarmStore.prefs(context).getString(KEY, "");
    }

    private static void save(Context context, String report) {
        AlarmStore.prefs(context).edit().putString(KEY, report).apply();
    }

    /** What a player error code means, for the report: "player error -2 (no connection)". */
    static String playerError(int code) {
        String meaning;
        switch (code) {
            case -2:
                meaning = "no connection";
                break;
            case 2:
                meaning = "not a valid video";
                break;
            case 5:
                meaning = "YouTube's player failed";
                break;
            case 100:
                meaning = "video removed or private";
                break;
            case 101:
            case 150:
                meaning = "not allowed in other apps";
                break;
            case 153:
                meaning = "no Referer";
                break;
            default:
                return "player error " + code;
        }
        return "player error " + code + " (" + meaning + ")";
    }

    /** "0:13 what": minutes and seconds into the ring. */
    static String line(long elapsedMillis, String what) {
        long seconds = Math.max(0, elapsedMillis / 1000);
        return String.format(Locale.ROOT, "%d:%02d %s", seconds / 60, seconds % 60, what);
    }

    /**
     * {@code report} with {@code line} added. Past {@code max} lines it keeps the first two (when
     * and which alarm, and how the phone was when it rang: the clue to why the tone played) and
     * the latest ones, with "…" between.
     */
    static String append(String report, String line, int max) {
        List<String> lines = new ArrayList<>(report.isEmpty() ? List.of() : Arrays.asList(report.split("\n")));
        lines.add(line);
        if (lines.size() > max) {
            List<String> kept = new ArrayList<>(lines.subList(0, 2));
            kept.add("…");
            kept.addAll(lines.subList(lines.size() - (max - 3), lines.size()));
            lines = kept;
        }
        return String.join("\n", lines);
    }

    private static String phoneState(Context context) {
        List<String> parts = new ArrayList<>();
        parts.add(context.getSystemService(PowerManager.class).isInteractive() ? "screen on" : "screen off");
        parts.add(context.getSystemService(KeyguardManager.class).isKeyguardLocked() ? "locked" : "unlocked");
        if (!context.getSystemService(UserManager.class).isUserUnlocked()) {
            parts.add("not unlocked since the phone restarted");
        }
        if (!PhoneSetting.NOTIFICATIONS.ok(context)) parts.add("notifications off or silent");
        if (!PhoneSetting.FULL_SCREEN.ok(context)) parts.add("full-screen alarms off");
        ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities network = connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
        parts.add(network == null ? "no connection"
                : network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                        ? "connected" : "connection not working yet");
        parts.add(MediaOutput.now(context).toString());
        return String.join(", ", parts);
    }
}
