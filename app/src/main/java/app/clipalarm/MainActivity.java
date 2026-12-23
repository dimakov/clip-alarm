package app.clipalarm;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** The alarm list: each alarm with its switch, the time to the next ring, and setup warnings. */
public class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 1;
    private static final long TICK_MILLIS = 30_000;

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
        if (RingService.current() != null) {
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
        TextView video = row.findViewById(R.id.alarm_video);
        ImageView thumbnail = row.findViewById(R.id.alarm_thumbnail);
        Switch toggle = row.findViewById(R.id.alarm_switch);

        time.setText(Format.time(this, alarm.hour, alarm.minute));
        ((TextView) row.findViewById(R.id.alarm_days)).setText(dayLine(alarm));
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
            current.switchTo(checked);
            Scheduler.save(this, current, ZonedDateTime.now());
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
            option(menu, R.drawable.ic_snooze, getString(R.string.menu_cancel_snooze),
                    () -> change(id, a -> a.snoozedUntil = 0));
        }
        ZonedDateTime skipped = Schedule.skipped(alarm, now);
        if (skipped != null) {
            option(menu, R.drawable.ic_skip_next, getString(R.string.menu_unskip, Format.dayShort(skipped.getDayOfWeek())),
                    () -> change(id, a -> a.skippedDay = 0));
        } else if (alarm.enabled && alarm.repeats()) {
            ZonedDateTime ring = Schedule.nextRegular(alarm, now);
            option(menu, R.drawable.ic_skip_next, getString(R.string.menu_skip, Format.dayShort(ring.getDayOfWeek())),
                    () -> change(id, a -> a.skippedDay = ring.toLocalDate().toEpochDay()));
        }
        option(menu, R.drawable.ic_play, getString(R.string.test),
                () -> RingService.ring(this, alarm, Ring.Kind.TEST));
        option(menu, R.drawable.ic_content_copy, getString(R.string.menu_duplicate),
                () -> startActivity(new Intent(this, EditActivity.class).putExtra(EditActivity.EXTRA_COPY_OF, id)));
        SpannableString delete = new SpannableString(getString(R.string.menu_delete));
        delete.setSpan(new ForegroundColorSpan(getColor(R.color.error)), 0, delete.length(), 0);
        option(menu, R.drawable.ic_delete, delete,
                () -> Ui.confirm(this, R.string.delete_question, R.string.delete, () -> Scheduler.delete(this, id)))
                .setIconTintList(ColorStateList.valueOf(getColor(R.color.error)));
        popup.show();
    }

    private MenuItem option(Menu menu, int icon, CharSequence title, Runnable action) {
        return menu.add(title)
                .setIcon(icon)
                .setIconTintList(ColorStateList.valueOf(getColor(R.color.on_surface_variant)))
                .setOnMenuItemClickListener(item -> {
                    action.run();
                    return true;
                });
    }

    /** Changes alarm {@code id} as it is stored by now, unless it was deleted. */
    private void change(int id, Consumer<Alarm> edit) {
        Alarm alarm = AlarmStore.get(this, id);
        if (alarm == null) return;
        edit.accept(alarm);
        Ui.save(this, alarm);
    }

    /** "Mon–Fri · snoozed until 7:10 · Work". */
    private String dayLine(Alarm alarm) {
        ZonedDateTime now = ZonedDateTime.now();
        List<String> parts = new ArrayList<>();
        parts.add(Format.days(this, alarm.days));
        ZonedDateTime snoozed = Schedule.snoozed(alarm, now);
        if (snoozed != null) parts.add(getString(R.string.snoozed_until, Format.time(this, snoozed)));
        ZonedDateTime skipped = Schedule.skipped(alarm, now);
        if (skipped != null) parts.add(getString(R.string.skips_day, Format.dayShort(skipped.getDayOfWeek())));
        if (!alarm.label.isEmpty()) parts.add(alarm.label);
        return String.join(" · ", parts);
    }

    private String videoLine(Alarm alarm) {
        if (!alarm.hasVideo()) return getString(R.string.no_video_backup_tone);
        String title = alarm.videoTitle.isEmpty() ? alarm.videoId : alarm.videoTitle;
        return alarm.inYouTubeApp ? getString(R.string.video_in_youtube_app, title) : title;
    }

    private void showNext() {
        ZonedDateTime now = ZonedDateTime.now();
        Alarm soonest = Schedule.soonest(AlarmStore.all(this), now);
        if (soonest == null) {
            next.setText(R.string.no_alarm_on);
        } else {
            ZonedDateTime ring = Schedule.next(soonest, now);
            next.setText(getString(R.string.next_alarm, Format.time(this, ring), Format.until(this, now, ring)));
        }
    }

    /** A line and a button for each setting that keeps an alarm from ringing as it should. */
    private void showWarnings() {
        warnings.removeAllViews();
        warn(PhoneSetting.NOTIFICATIONS, R.string.warn_notifications_title, R.string.warn_notifications);
        warn(PhoneSetting.FULL_SCREEN, R.string.warn_full_screen_title, R.string.warn_full_screen);
        warn(PhoneSetting.EXACT_ALARMS, R.string.warn_exact_alarms_title, R.string.warn_exact_alarms);
        warnings.setVisibility(warnings.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private void warn(PhoneSetting setting, int title, int text) {
        if (setting.ok(this)) return;
        View card = getLayoutInflater().inflate(R.layout.item_warning, warnings, false);
        ((TextView) card.findViewById(R.id.warning_title)).setText(title);
        ((TextView) card.findViewById(R.id.warning_text)).setText(text);
        card.findViewById(R.id.warning_fix).setOnClickListener(v -> setting.open(this));
        if (setting == PhoneSetting.FULL_SCREEN) {
            // Android may keep the switch off as a "restricted setting" for an app installed
            // from a file; App info's ⋮ menu lifts that, once the switch has been tried.
            Button more = card.findViewById(R.id.warning_more);
            more.setText(R.string.app_info);
            more.setVisibility(View.VISIBLE);
            more.setOnClickListener(v -> PhoneSetting.openAppInfo(this));
        }
        warnings.addView(card);
    }
}
