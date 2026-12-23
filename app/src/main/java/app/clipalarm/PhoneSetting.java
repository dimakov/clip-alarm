package app.clipalarm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/**
 * The phone settings alarms depend on: whether each is as they need it, and where to change it.
 * One that an Android version does not have yet is fine there.
 */
enum PhoneSetting {
    /** The app's notifications, and among them the category of the ringing one, which opens the alarm screen. */
    NOTIFICATIONS {
        @Override
        boolean ok(Context context) {
            return Notifications.ringingOpensScreen(context);
        }

        @Override
        Intent screen(Context context) {
            // With the app's notifications on, only the category can be wrong: its own page.
            Intent page = context.getSystemService(NotificationManager.class).areNotificationsEnabled()
                    ? new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_CHANNEL_ID, Notifications.CHANNEL_RINGING)
                    : new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            return page.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        }
    },

    /**
     * Whether the ringing notification may open the alarm screen over the lock screen (Android
     * 14+ asks the user). Without it a ring on a locked phone stays a notification: the screen
     * stays dark, and the backup tone rings until the phone is unlocked and the alarm opened.
     */
    FULL_SCREEN {
        @Override
        boolean ok(Context context) {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                    || context.getSystemService(NotificationManager.class).canUseFullScreenIntent();
        }

        @SuppressLint("InlinedApi")
        @Override
        Intent screen(Context context) {
            return new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app(context));
        }
    },

    EXACT_ALARMS {
        @Override
        boolean ok(Context context) {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                    || context.getSystemService(AlarmManager.class).canScheduleExactAlarms();
        }

        @SuppressLint("InlinedApi")
        @Override
        Intent screen(Context context) {
            return new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app(context));
        }
    },

    BATTERY {
        @Override
        boolean ok(Context context) {
            return context.getSystemService(PowerManager.class)
                    .isIgnoringBatteryOptimizations(context.getPackageName());
        }

        @Override
        Intent screen(Context context) {
            return new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
        }
    };

    abstract boolean ok(Context context);

    /** Where to change it; asked for only when it is not {@link #ok}, so never where Android lacks it. */
    abstract Intent screen(Context context);

    /** Opens the setting, or the app's own page in the phone's settings when the phone has no such screen. */
    void open(Activity from) {
        try {
            from.startActivity(screen(from));
        } catch (ActivityNotFoundException e) {
            openAppInfo(from);
        }
    }

    static void openAppInfo(Activity from) {
        from.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app(from)));
    }

    private static Uri app(Context context) {
        return Uri.parse("package:" + context.getPackageName());
    }
}
