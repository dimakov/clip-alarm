package app.clipalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Books every alarm again when the bookings may be gone or wrong: after a reboot (also before
 * the first unlock) or an app update, which may also have made a ring pass unheard, and after a
 * clock, time-zone or exact-alarm permission change.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = String.valueOf(intent.getAction());
        Log.i(Scheduler.TAG, "rescheduling after " + action);
        boolean boot = action.equals(Intent.ACTION_LOCKED_BOOT_COMPLETED)
                || action.equals(Intent.ACTION_BOOT_COMPLETED)
                || action.equals(Intent.ACTION_MY_PACKAGE_REPLACED);
        Scheduler.scheduleAll(context, boot ? Scheduler.REASON_BOOT : Scheduler.REASON_CHANGE);
    }
}
