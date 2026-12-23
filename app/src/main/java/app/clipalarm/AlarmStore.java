package app.clipalarm;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.Comparator;
import java.util.List;

/**
 * The alarms and app settings, in device-protected storage so they can be read before the
 * first unlock after a reboot (an alarm must still ring then).
 *
 * <p>Writes use {@code commit()}: they happen in receivers and the service, which can be
 * killed right after.
 */
@SuppressLint("ApplySharedPref")
final class AlarmStore {
    private static final String PREFS = "alarms";
    private static final String KEY_LIST = "list";
    private static final String KEY_NEXT_ID = "nextId";
    private static final String KEY_BOOKED = "booked.";
    static final String KEY_RING_LIMIT = "ringLimitMinutes";
    static final String KEY_BACKUP_TONE = "backupTone";

    static final int[] RING_LIMIT_CHOICES = {1, 3, 5, 10, 15, 20, 30, 60};
    static final int DEFAULT_RING_LIMIT = 10;

    private AlarmStore() {}

    static SharedPreferences prefs(Context context) {
        Context storage = context.createDeviceProtectedStorageContext();
        return storage.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The alarms, by their time of day. */
    static synchronized List<Alarm> all(Context context) {
        List<Alarm> list = Alarm.listFromJson(prefs(context).getString(KEY_LIST, ""));
        list.sort(Comparator.comparingInt((Alarm a) -> a.hour * 60 + a.minute).thenComparingInt(a -> a.id));
        return list;
    }

    static synchronized Alarm get(Context context, int id) {
        for (Alarm a : all(context)) {
            if (a.id == id) return a;
        }
        return null;
    }

    /** Saves {@code alarm}, giving it an id first when it is new (id 0). */
    static synchronized void save(Context context, Alarm alarm) {
        SharedPreferences prefs = prefs(context);
        List<Alarm> list = all(context);
        SharedPreferences.Editor edit = prefs.edit();
        if (alarm.id == 0) {
            int next = Math.max(1, prefs.getInt(KEY_NEXT_ID, 1));
            for (Alarm a : list) next = Math.max(next, a.id + 1);
            alarm.id = next;
            edit.putInt(KEY_NEXT_ID, next + 1);
        }
        alarm.clamp();
        list.removeIf(a -> a.id == alarm.id);
        list.add(alarm);
        edit.putString(KEY_LIST, Alarm.listToJson(list)).commit();
    }

    /** The ring booked in AlarmManager for alarm {@code id}, epoch ms, or 0 when none. */
    static long booked(Context context, int id) {
        return prefs(context).getLong(KEY_BOOKED + id, 0);
    }

    static void setBooked(Context context, int id, long at) {
        SharedPreferences.Editor edit = prefs(context).edit();
        if (at > 0) edit.putLong(KEY_BOOKED + id, at);
        else edit.remove(KEY_BOOKED + id);
        edit.commit();
    }

    static synchronized void delete(Context context, int id) {
        List<Alarm> list = all(context);
        list.removeIf(a -> a.id == id);
        prefs(context).edit().putString(KEY_LIST, Alarm.listToJson(list)).remove(KEY_BOOKED + id).commit();
    }

    static int ringLimitMinutes(Context context) {
        return prefs(context).getInt(KEY_RING_LIMIT, DEFAULT_RING_LIMIT);
    }

    static void setRingLimitMinutes(Context context, int minutes) {
        prefs(context).edit().putInt(KEY_RING_LIMIT, minutes).commit();
    }

    /** The backup tone chosen in Settings, or null for the phone's default alarm sound. */
    static String backupTone(Context context) {
        return prefs(context).getString(KEY_BACKUP_TONE, null);
    }

    static void setBackupTone(Context context, String uri) {
        prefs(context).edit().putString(KEY_BACKUP_TONE, uri).commit();
    }
}
