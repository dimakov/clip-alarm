package app.clipalarm;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.View;
import android.widget.RemoteViews;
import java.time.ZonedDateTime;

/**
 * The home-screen widget: the next alarm's time, with its day and label ("Sun · Weekend"), or
 * that no alarm is on; a tap opens the alarm list. It names the day of the week rather than
 * "tomorrow" or "in 8 h", so it stays right with no timed updates: it changes whenever an
 * alarm is booked or cancelled ({@link Scheduler}, which a clock or time-zone change also
 * goes through) and when the language changes.
 */
public class NextAlarmWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        manager.updateAppWidget(ids, views(context));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction())) refresh(context);
    }

    /** Shows the next alarm on every one of these widgets on the home screen, if any. */
    static void refresh(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            if (manager == null) return;
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, NextAlarmWidget.class));
            if (ids.length > 0) manager.updateAppWidget(ids, views(context));
        } catch (RuntimeException e) {
            // Before the first unlock, say. The launcher asks again once the phone is unlocked.
            Log.w(Scheduler.TAG, "widget not updated", e);
        }
    }

    private static RemoteViews views(Context context) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_next_alarm);
        ZonedDateTime now = ZonedDateTime.now();
        Alarm soonest = null;
        ZonedDateTime at = null;
        for (Alarm a : AlarmStore.all(context)) {
            ZonedDateTime next = Schedule.next(a, now);
            if (next != null && (at == null || next.isBefore(at))) {
                soonest = a;
                at = next;
            }
        }
        if (soonest == null) {
            views.setViewVisibility(R.id.widget_time, View.GONE);
            views.setTextViewText(R.id.widget_heading, context.getString(R.string.app_name));
            views.setTextViewText(R.id.widget_detail, context.getString(R.string.no_alarm_on));
        } else {
            String detail = Format.dayShort(at.getDayOfWeek());
            if (soonest.snoozedUntil == at.toInstant().toEpochMilli()) {
                detail += " · " + context.getString(R.string.widget_snoozed);
            }
            if (!soonest.label.isEmpty()) detail += " · " + soonest.label;
            views.setViewVisibility(R.id.widget_time, View.VISIBLE);
            views.setTextViewText(R.id.widget_time, Format.time(context, at));
            views.setTextViewText(R.id.widget_heading, context.getString(R.string.widget_heading));
            views.setTextViewText(R.id.widget_detail, detail);
        }
        Intent open = new Intent(context, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        views.setOnClickPendingIntent(android.R.id.background,
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE));
        return views;
    }
}
