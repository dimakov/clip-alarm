package app.clipalarm;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;

/** The alarm list: each alarm with its switch, the time to the next ring, and setup warnings. */
public class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 1;
    private static final long TICK_MILLIS = 30_000;
    private static final int OPTION_CANCEL_SNOOZE = 1;
    private static final int OPTION_SKIP = 2;
    private static final int OPTION_TEST = 3;
    private static final int OPTION_DUPLICATE = 4;
    private static final int OPTION_DELETE = 5;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            showNext();
            handler.postDelayed(this, TICK_MILLIS);
        }
    };

    // A field: SharedPreferences holds its listeners weakly. An alarm that rings while the list
    // is open switches itself off (one-time) or moves its snooze; the rows follow.
    private final SharedPreferences.OnSharedPreferenceChangeListener storeChanged =
            (prefs, key) -> handler.post(this::refresh);

    private LinearLayout list;
    private LinearLayout warnings;
    private TextView next;
    private TextView empty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        Ui.bottomBar(this, findViewById(R.id.bottom_bar));
        list = findViewById(R.id.alarm_list);
        warnings = findViewById(R.id.warnings);
        next = findViewById(R.id.next_alarm);
        empty = findViewById(R.id.empty);
        Button add = findViewById(R.id.add_alarm);
        Ui.icon(add, R.drawable.ic_add, 0);
        add.setOnClickListener(v -> startActivity(new Intent(this, EditActivity.class)));
        findViewById(R.id.open_settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && savedInstanceState == null
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // An alarm still ringing (its screen left, or no notification to reach it by when
        // notifications are off): back to its screen, where Stop and Snooze are.
        RingService ringing = RingService.current();
        if (ringing != null && ringing.alarm() != null) {
            startActivity(new Intent(this, RingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        // Cheap, and repairs bookings lost to a force stop.
        Scheduler.scheduleAll(this);
        AlarmStore.prefs(this).registerOnSharedPreferenceChangeListener(storeChanged);
        refresh();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        AlarmStore.prefs(this).unregisterOnSharedPreferenceChangeListener(storeChanged);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        refresh();
    }

    private void refresh() {
        List<Alarm> alarms = AlarmStore.all(this);
        alarms.sort(Comparator.comparingInt((Alarm a) -> a.hour * 60 + a.minute).thenComparingInt(a -> a.id));
        list.removeAllViews();
        LayoutInflater inflater = getLayoutInflater();
        for (Alarm alarm : alarms) list.addView(row(inflater, alarm));
        empty.setVisibility(alarms.isEmpty() ? View.VISIBLE : View.GONE);
        showNext();
        showWarnings();
    }

    private View row(LayoutInflater inflater, Alarm alarm) {
        View row = inflater.inflate(R.layout.item_alarm, list, false);
        TextView time = row.findViewById(R.id.alarm_time);
        TextView days = row.findViewById(R.id.alarm_days);
        TextView video = row.findViewById(R.id.alarm_video);
        ImageView thumbnail = row.findViewById(R.id.alarm_thumbnail);
        Switch toggle = row.findViewById(R.id.alarm_switch);

        time.setText(Format.time(this, alarm.hour, alarm.minute));
        String when = Format.days(this, alarm.days);
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime snoozed = Schedule.snoozed(alarm, now);
        if (snoozed != null) when += " · " + getString(R.string.snoozed_until, Format.time(this, snoozed));
        ZonedDateTime skipped = Schedule.skipped(alarm, now);
        if (skipped != null) {
            when += " · " + getString(R.string.skips_day, Format.dayShort(skipped.getDayOfWeek()));
        }
        if (!alarm.label.isEmpty()) when += " · " + alarm.label;
        days.setText(when);
        video.setText(videoLine(alarm));
        toggle.setChecked(alarm.enabled);
        toggle.setContentDescription(getString(R.string.alarm_switch_description,
                Format.time(this, alarm.hour, alarm.minute)));
        if (alarm.hasVideo()) {
            thumbnail.setClipToOutline(true);
            Thumbnails.show(thumbnail, alarm.videoId);
        } else {
            thumbnail.setVisibility(View.GONE);
        }
        // An alarm that is off steps down: no card fill, muted text.
        if (!alarm.enabled) {
            row.setBackgroundResource(R.drawable.bg_card_off);
            int muted = getColor(R.color.on_surface_variant);
            time.setTextColor(muted);
            video.setTextColor(muted);
            thumbnail.setImageAlpha(204);
        }

        toggle.setOnCheckedChangeListener((button, checked) -> {
            Alarm current = AlarmStore.get(this, alarm.id);
            if (current == null) return;
            current.enabled = checked;
            current.snoozedUntil = 0;
            current.skippedDay = 0;
            AlarmStore.save(this, current);
            Scheduler.schedule(this, current, ZonedDateTime.now());
        });
        row.setOnClickListener(v -> startActivity(
                new Intent(this, EditActivity.class).putExtra(EditActivity.EXTRA_ID, alarm.id)));
        row.setOnLongClickListener(v -> {
            showOptions(v, alarm.id);
            return true;
        });
        // Screen readers name the long press after what it opens.
        row.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                        AccessibilityNodeInfo.ACTION_LONG_CLICK, getString(R.string.alarm_options)));
            }
        });
        return row;
    }

    /**
     * The long press on an alarm: cancel its snooze while it is snoozed, skip its next ring
     * (repeating alarms that are on) or take the skip back, test it, duplicate it (a new alarm,
     * in the editor), delete it.
     */
    private void showOptions(View anchor, int id) {
        Alarm alarm = AlarmStore.get(this, id);
        if (alarm == null) return;
        PopupMenu popup = new PopupMenu(this, anchor, Gravity.END);
        popup.setForceShowIcon(true);
        Menu menu = popup.getMenu();
        ZonedDateTime now = ZonedDateTime.now();
        if (Schedule.snoozed(alarm, now) != null) {
            option(menu, OPTION_CANCEL_SNOOZE, getString(R.string.menu_cancel_snooze), R.drawable.ic_snooze);
        }
        ZonedDateTime skipped = Schedule.skipped(alarm, now);
        if (skipped != null) {
            option(menu, OPTION_SKIP, getString(R.string.menu_unskip, Format.dayShort(skipped.getDayOfWeek())),
                    R.drawable.ic_skip_next);
        } else if (alarm.enabled && alarm.repeats()) {
            ZonedDateTime ring = Schedule.nextRegular(alarm, now);
            if (ring != null) {
                option(menu, OPTION_SKIP, getString(R.string.menu_skip, Format.dayShort(ring.getDayOfWeek())),
                        R.drawable.ic_skip_next);
            }
        }
        option(menu, OPTION_TEST, getString(R.string.test), R.drawable.ic_play);
        option(menu, OPTION_DUPLICATE, getString(R.string.menu_duplicate), R.drawable.ic_content_copy);
        SpannableString delete = new SpannableString(getString(R.string.menu_delete));
        delete.setSpan(new ForegroundColorSpan(getColor(R.color.error)), 0, delete.length(), 0);
        option(menu, OPTION_DELETE, delete, R.drawable.ic_delete)
                .setIconTintList(ColorStateList.valueOf(getColor(R.color.error)));
        popup.setOnMenuItemClickListener(item -> {
            onOption(item.getItemId(), id);
            return true;
        });
        popup.show();
    }

    private MenuItem option(Menu menu, int id, CharSequence title, int icon) {
        MenuItem item = menu.add(Menu.NONE, id, menu.size(), title);
        item.setIcon(icon);
        item.setIconTintList(ColorStateList.valueOf(getColor(R.color.on_surface_variant)));
        return item;
    }

    private void onOption(int option, int id) {
        Alarm alarm = AlarmStore.get(this, id);
        if (alarm == null) return;
        ZonedDateTime now = ZonedDateTime.now();
        switch (option) {
            case OPTION_CANCEL_SNOOZE:
                alarm.snoozedUntil = 0;
                book(alarm, now);
                break;
            case OPTION_SKIP:
                if (Schedule.skipped(alarm, now) != null) {
                    alarm.skippedDay = 0;
                } else {
                    ZonedDateTime ring = Schedule.nextRegular(alarm, now);
                    if (ring == null) return;
                    alarm.skippedDay = ring.toLocalDate().toEpochDay();
                }
                book(alarm, now);
                break;
            case OPTION_TEST:
                RingService.test(this, alarm);
                break;
            case OPTION_DUPLICATE:
                startActivity(new Intent(this, EditActivity.class).putExtra(EditActivity.EXTRA_COPY_OF, id));
                break;
            case OPTION_DELETE:
                new AlertDialog.Builder(this)
                        .setMessage(R.string.delete_question)
                        .setPositiveButton(R.string.delete, (d, w) -> Scheduler.delete(this, id))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
                break;
            default:
                break;
        }
    }

    /** Saves {@code alarm}, books its next ring and says when that is. */
    private void book(Alarm alarm, ZonedDateTime now) {
        AlarmStore.save(this, alarm);
        Scheduler.schedule(this, alarm, now);
        ZonedDateTime next = Schedule.next(alarm, now);
        if (next != null) {
            Toast.makeText(this, getString(R.string.saved_rings, Format.until(this, now, next)), Toast.LENGTH_LONG)
                    .show();
        }
    }

    private String videoLine(Alarm alarm) {
        if (!alarm.hasVideo()) return getString(R.string.no_video_backup_tone);
        String title = alarm.videoTitle.isEmpty() ? alarm.videoId : alarm.videoTitle;
        return alarm.player == Alarm.PLAY_YOUTUBE_APP ? getString(R.string.video_in_youtube_app, title) : title;
    }

    private void showNext() {
        ZonedDateTime now = ZonedDateTime.now();
        ZonedDateTime soonest = Scheduler.soonest(AlarmStore.all(this), now);
        if (soonest == null) {
            next.setText(R.string.no_alarm_on);
        } else {
            next.setText(getString(R.string.next_alarm,
                    Format.time(this, soonest), Format.until(this, now, soonest)));
        }
    }

    /** A line and a button for each setting the alarms need and do not have. */
    private void showWarnings() {
        warnings.removeAllViews();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) {
            addWarning(R.string.warn_notifications_title, R.string.warn_notifications,
                    appSettings(Settings.ACTION_APP_NOTIFICATION_SETTINGS));
        }
        if (!Notifications.fullScreenAllowed(this)) {
            // Android may keep the switch off as a "restricted setting" for an app installed
            // from a file; App info's ⋮ menu lifts that, once the switch has been tried.
            View card = addWarning(R.string.warn_full_screen_title, R.string.warn_full_screen,
                    new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName())));
            Button more = card.findViewById(R.id.warning_more);
            more.setText(R.string.app_info);
            more.setVisibility(View.VISIBLE);
            more.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()))));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !Scheduler.canScheduleExact(this)) {
            addWarning(R.string.warn_exact_alarms_title, R.string.warn_exact_alarms,
                    new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())));
        }
        warnings.setVisibility(warnings.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private Intent appSettings(String action) {
        return new Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
    }

    private View addWarning(int title, int text, Intent fix) {
        View view = getLayoutInflater().inflate(R.layout.item_warning, warnings, false);
        ((TextView) view.findViewById(R.id.warning_title)).setText(title);
        ((TextView) view.findViewById(R.id.warning_text)).setText(text);
        Button button = view.findViewById(R.id.warning_fix);
        button.setOnClickListener(v -> {
            try {
                startActivity(fix);
            } catch (android.content.ActivityNotFoundException e) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        warnings.addView(view);
        return view;
    }
}
