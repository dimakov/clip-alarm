package app.clipalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Books every alarm again when the bookings may be gone or wrong: after a reboot (also before
 * the first unlock), an app update, a clock or time-zone change, or a change to the exact-alarm
 * permission.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Log.i(Scheduler.TAG, "rescheduling after " + intent.getAction());
        Scheduler.scheduleAll(context);
    }
}
