package app.clipalarm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ToggleButton;
import java.text.DateFormatSymbols;
import java.time.DayOfWeek;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Creates or edits one alarm. Back or Cancel leaves without saving. */
public class EditActivity extends Activity {
    static final String EXTRA_ID = "app.clipalarm.extra.ALARM_ID";
    static final String EXTRA_VIDEO_ID = "app.clipalarm.extra.VIDEO_ID";
    static final String EXTRA_VIDEO_START = "app.clipalarm.extra.VIDEO_START";
    private static final String STATE_ALARM = "alarm";

    private static final int REQUEST_BROWSE = 1;

    /** How fast a held arrow steps the time. */
    private static final long STEP_REPEAT_MILLIS = 90;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Alarm alarm;
    /** What the lookup found about the video (channel, or why it cannot play), or null. */
    private String infoText;
    /** The time the form shows; the alarm keeps its own until saved. */
    private int hour;
    private int minute;
    private TextView hourBox;
    private TextView minuteBox;
    private Button amPm;
    private final List<ToggleButton> dayButtons = new ArrayList<>();
    private TextView repeatSummary;
    private final List<DayOfWeek> dayOrder = Format.weekOrder();
    private EditText label;
    private TextView videoTitle;
    private TextView videoInfo;
    private ImageView videoThumbnail;
    private EditText link;
    private EditText start;
    private RadioGroup player;
    private TextView playerHint;
    private Choices ramp;
    private SeekBar startVolume;
    private SeekBar topVolume;
    private TextView startVolumeValue;
    private TextView topVolumeValue;
    private Choices snooze;
    private Switch vibrate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);

        alarm = loadAlarm(savedInstanceState);
        Ui.header(this, alarm.id == 0 ? R.string.title_new_alarm : R.string.title_edit_alarm, this::finish);

        hourBox = findViewById(R.id.hour_box);
        minuteBox = findViewById(R.id.minute_box);
        amPm = findViewById(R.id.am_pm);
        label = findViewById(R.id.label);
        videoTitle = findViewById(R.id.video_title);
        videoInfo = findViewById(R.id.video_info);
        videoThumbnail = findViewById(R.id.video_thumbnail);
        videoThumbnail.setClipToOutline(true);
        link = findViewById(R.id.video_link);
        start = findViewById(R.id.video_start);
        player = findViewById(R.id.player);
        playerHint = findViewById(R.id.player_hint);
        startVolume = findViewById(R.id.start_volume);
        topVolume = findViewById(R.id.top_volume);
        startVolumeValue = findViewById(R.id.start_volume_value);
        topVolumeValue = findViewById(R.id.top_volume_value);
        vibrate = findViewById(R.id.vibrate);
        repeatSummary = findViewById(R.id.repeat_summary);

        buildTime();
        buildDayButtons();
        buildChoices();
        buildVolume();
        player.setOnCheckedChangeListener((group, checked) -> playerHint.setText(
                checked == R.id.player_youtube_app ? R.string.player_youtube_app_hint : R.string.player_in_app_hint));
        Ui.icon(findViewById(R.id.browse), R.drawable.ic_smart_display, R.color.accent_red);
        Ui.icon(findViewById(R.id.paste_link), R.drawable.ic_link, 0);
        Ui.icon(findViewById(R.id.test), R.drawable.ic_play, 0);

        findViewById(R.id.paste_link).setOnClickListener(v -> pasteLink());
        findViewById(R.id.browse).setOnClickListener(v ->
                startActivityForResult(new android.content.Intent(this, BrowseActivity.class), REQUEST_BROWSE));
        findViewById(R.id.clear_video).setOnClickListener(v -> {
            // Empty the link field too, or restoring its text after a rotation picks the video again.
            link.setText("");
            setVideo("", 0, "");
        });
        findViewById(R.id.save).setOnClickListener(v -> save());
        findViewById(R.id.test).setOnClickListener(v -> RingService.test(this, readForm()));
        findViewById(R.id.cancel).setOnClickListener(v -> finish());
        View delete = findViewById(R.id.delete);
        delete.setVisibility(alarm.id == 0 ? View.GONE : View.VISIBLE);
        delete.setOnClickListener(v -> confirmDelete());
        link.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {}

            @Override
            public void afterTextChanged(Editable s) {
                VideoLink found = VideoLink.parse(s.toString());
                if (found == null) return;
                if (!found.id.equals(alarm.videoId)) {
                    setVideo(found.id, found.startSeconds, "");
                } else if (found.startSeconds != alarm.startSeconds) {
                    // Same video, another t=: take the new start time, keep the title.
                    setVideo(found.id, found.startSeconds, alarm.videoTitle);
                }
            }
        });

        showAlarm();
        // A shared video, or a stored one from before titles were looked up.
        if (alarm.hasVideo() && alarm.videoTitle.isEmpty()) lookUp(alarm.videoId);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_BROWSE || resultCode != RESULT_OK || data == null) return;
        String id = data.getStringExtra(BrowseActivity.RESULT_VIDEO_ID);
        if (!VideoLink.isValidId(id)) return;
        link.setText("");
        setVideo(id, data.getIntExtra(BrowseActivity.RESULT_START, 0), "");
    }

    private Alarm loadAlarm(Bundle state) {
        if (state != null && state.getString(STATE_ALARM) != null) {
            List<Alarm> saved = Alarm.listFromJson(state.getString(STATE_ALARM));
            if (!saved.isEmpty()) return saved.get(0);
        }
        int id = getIntent().getIntExtra(EXTRA_ID, 0);
        Alarm loaded = id == 0 ? null : AlarmStore.get(this, id);
        Alarm a = loaded != null ? loaded : new Alarm();
        String sharedId = getIntent().getStringExtra(EXTRA_VIDEO_ID);
        if (VideoLink.isValidId(sharedId)) {
            a.videoId = sharedId;
            a.videoTitle = "";
            a.startSeconds = getIntent().getIntExtra(EXTRA_VIDEO_START, 0);
        }
        return a;
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacksAndMessages(null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        // Always saved, even with an unreadable start time (the field keeps its own text), so a
        // rotation never loses the video or the days.
        out.putString(STATE_ALARM, Alarm.listToJson(java.util.Collections.singletonList(readForm())));
    }

    private void buildDayButtons() {
        LinearLayout row = findViewById(R.id.days);
        for (DayOfWeek day : dayOrder) {
            ToggleButton b = (ToggleButton) getLayoutInflater().inflate(R.layout.day_toggle, row, false);
            String narrow = Format.dayNarrow(day);
            b.setText(narrow);
            b.setTextOn(narrow);
            b.setTextOff(narrow);
            b.setContentDescription(day.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()));
            b.setOnCheckedChangeListener((button, checked) -> showRepeat());
            row.addView(b);
            dayButtons.add(b);
        }
        showRepeat();
    }

    /** The Repeat line above the day chips: "Once", "Mon–Fri", "Every day". */
    private void showRepeat() {
        repeatSummary.setText(Format.days(this, checkedDays()));
    }

    private int checkedDays() {
        int days = 0;
        for (int i = 0; i < dayOrder.size(); i++) {
            if (dayButtons.get(i).isChecked()) days |= Alarm.bit(dayOrder.get(i));
        }
        return days;
    }

    // --- Time ------------------------------------------------------------------------------------

    /**
     * The time as two boxes with arrows: a tap steps by one, holding keeps stepping, and a tap on
     * a box opens the phone's time picker to type or dial it.
     */
    private void buildTime() {
        stepper(R.id.hour_up, () -> hour = (hour + 1) % 24);
        stepper(R.id.hour_down, () -> hour = (hour + 23) % 24);
        stepper(R.id.minute_up, () -> minute = (minute + 1) % 60);
        stepper(R.id.minute_down, () -> minute = (minute + 59) % 60);
        View.OnClickListener pick = v -> new TimePickerDialog(this, (picker, h, m) -> {
            hour = h;
            minute = m;
            showTime();
        }, hour, minute, DateFormat.is24HourFormat(this)).show();
        hourBox.setOnClickListener(pick);
        minuteBox.setOnClickListener(pick);
        amPm.setOnClickListener(v -> {
            hour = (hour + 12) % 24;
            showTime();
        });
    }

    // The touch listener only ends a held repeat; clicks and long clicks stay the button's own.
    @SuppressLint("ClickableViewAccessibility")
    private void stepper(int id, Runnable step) {
        View button = findViewById(id);
        Runnable repeat = new Runnable() {
            @Override
            public void run() {
                step.run();
                showTime();
                handler.postDelayed(this, STEP_REPEAT_MILLIS);
            }
        };
        button.setOnClickListener(v -> {
            step.run();
            showTime();
        });
        button.setOnLongClickListener(v -> {
            handler.post(repeat);
            return true;
        });
        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) handler.removeCallbacks(repeat);
            return false;
        });
    }

    private void showTime() {
        boolean is24 = DateFormat.is24HourFormat(this);
        Locale locale = Locale.getDefault();
        int shownHour = is24 ? hour : (hour % 12 == 0 ? 12 : hour % 12);
        hourBox.setText(String.format(locale, is24 ? "%02d" : "%d", shownHour));
        minuteBox.setText(String.format(locale, "%02d", minute));
        String said = getString(R.string.time_description, Format.time(this, hour, minute));
        hourBox.setContentDescription(said);
        minuteBox.setContentDescription(said);
        amPm.setVisibility(is24 ? View.GONE : View.VISIBLE);
        if (!is24) amPm.setText(new DateFormatSymbols(locale).getAmPmStrings()[hour < 12 ? 0 : 1]);
    }

    // --- Choices ---------------------------------------------------------------------------------

    /** A grid of chips of which one is checked: the fade-in length, the snooze length. */
    private static final class Choices {
        final List<RadioButton> chips = new ArrayList<>();

        int selected() {
            for (int i = 0; i < chips.size(); i++) if (chips.get(i).isChecked()) return i;
            return 0;
        }

        void select(int index) {
            for (int i = 0; i < chips.size(); i++) chips.get(i).setChecked(i == index);
        }
    }

    private void buildChoices() {
        List<String> ramps = new ArrayList<>();
        for (int s : Alarm.RAMP_CHOICES) ramps.add(Format.seconds(this, s));
        ramp = choices(R.id.ramp, ramps);
        List<String> snoozes = new ArrayList<>();
        for (int m : Alarm.SNOOZE_CHOICES) snoozes.add(Format.snooze(this, m));
        snooze = choices(R.id.snooze, snoozes);
    }

    private Choices choices(int gridId, List<String> labels) {
        GridLayout grid = findViewById(gridId);
        Choices choices = new Choices();
        int margin = Math.round(4 * getResources().getDisplayMetrics().density);
        for (String text : labels) {
            RadioButton chip = (RadioButton) getLayoutInflater().inflate(R.layout.chip, grid, false);
            chip.setText(text);
            // The form's draft (onSaveInstanceState) restores the choice, not the view state.
            chip.setSaveEnabled(false);
            chip.setOnCheckedChangeListener((button, checked) -> {
                if (!checked) return;
                for (RadioButton other : choices.chips) if (other != button) other.setChecked(false);
            });
            GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
            params.width = 0;
            params.setMargins(margin, margin, margin, margin);
            grid.addView(chip, params);
            choices.chips.add(chip);
        }
        return choices;
    }

    private void buildVolume() {
        startVolume.setMin(1);
        startVolume.setMax(100);
        topVolume.setMin(1);
        topVolume.setMax(100);
        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                // The start can never be louder than the top.
                if (bar == topVolume && startVolume.getProgress() > value) startVolume.setProgress(value);
                if (bar == startVolume && value > topVolume.getProgress()) topVolume.setProgress(value);
                showVolumeValues();
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        };
        startVolume.setOnSeekBarChangeListener(listener);
        topVolume.setOnSeekBarChangeListener(listener);
    }

    private void showVolumeValues() {
        startVolumeValue.setText(getString(R.string.percent, startVolume.getProgress()));
        topVolumeValue.setText(getString(R.string.percent, topVolume.getProgress()));
    }

    private void showAlarm() {
        hour = alarm.hour;
        minute = alarm.minute;
        showTime();
        for (int i = 0; i < dayOrder.size(); i++) dayButtons.get(i).setChecked(alarm.hasDay(dayOrder.get(i)));
        label.setText(alarm.label);
        player.check(alarm.player == Alarm.PLAY_YOUTUBE_APP ? R.id.player_youtube_app : R.id.player_in_app);
        playerHint.setText(alarm.player == Alarm.PLAY_YOUTUBE_APP
                ? R.string.player_youtube_app_hint
                : R.string.player_in_app_hint);
        ramp.select(indexOf(Alarm.RAMP_CHOICES, alarm.rampSeconds, 2));
        snooze.select(indexOf(Alarm.SNOOZE_CHOICES, alarm.snoozeMinutes, 3));
        topVolume.setProgress(alarm.maxVolume);
        startVolume.setProgress(alarm.startVolume);
        showVolumeValues();
        vibrate.setChecked(alarm.vibrate);
        showVideo();
        showStart();
    }

    private static int indexOf(int[] choices, int value, int fallback) {
        for (int i = 0; i < choices.length; i++) if (choices[i] == value) return i;
        return fallback;
    }

    private void setVideo(String id, int startSeconds, String title) {
        alarm.videoId = id;
        alarm.startSeconds = startSeconds;
        alarm.videoTitle = title;
        infoText = null;
        showVideo();
        showStart();
        if (alarm.hasVideo()) lookUp(id);
    }

    /** Fills in the title and checks that the video can play in an app. */
    private void lookUp(String id) {
        VideoInfo.fetch(id, (videoId, info) -> {
            if (isDestroyed() || !videoId.equals(alarm.videoId)) return;
            switch (info.status) {
                case VideoInfo.OK:
                    alarm.videoTitle = info.title;
                    infoText = info.channel.isEmpty() ? null : getString(R.string.video_by, info.channel);
                    break;
                case VideoInfo.NOT_EMBEDDABLE:
                    infoText = getString(R.string.video_not_embeddable);
                    break;
                case VideoInfo.NOT_FOUND:
                    infoText = getString(R.string.video_not_found);
                    break;
                default:
                    infoText = getString(R.string.video_no_answer);
                    break;
            }
            showVideo();
        });
    }

    private void showVideo() {
        boolean has = alarm.hasVideo();
        videoTitle.setText(has
                ? (alarm.videoTitle.isEmpty() ? getString(R.string.video_id, alarm.videoId) : alarm.videoTitle)
                : getString(R.string.no_video_chosen));
        String info = has ? getString(R.string.video_chosen_hint) : getString(R.string.no_video_hint);
        if (has && infoText != null) info = infoText + "\n" + info;
        videoInfo.setText(info);
        findViewById(R.id.clear_video).setVisibility(has ? View.VISIBLE : View.GONE);
        videoThumbnail.setVisibility(has ? View.VISIBLE : View.GONE);
        if (has) Thumbnails.show(videoThumbnail, alarm.videoId);
    }

    /**
     * The start field, from the alarm. Only when the video or the alarm is shown anew: not when a
     * lookup returns, which would replace a start time typed meanwhile.
     */
    private void showStart() {
        start.setText(alarm.hasVideo() && alarm.startSeconds > 0 ? VideoLink.formatTime(alarm.startSeconds) : "");
    }

    private void pasteLink() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        ClipData clip = clipboard.getPrimaryClip();
        CharSequence text = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).coerceToText(this) : null;
        VideoLink found = text == null ? null : VideoLink.parse(text.toString());
        if (found == null) {
            Toast.makeText(this, R.string.no_link_in_clipboard, Toast.LENGTH_LONG).show();
            return;
        }
        link.setText("");
        setVideo(found.id, found.startSeconds, "");
    }

    /**
     * The alarm as the form shows it. An unreadable start time keeps the previous one; {@link
     * #save} checks it first.
     */
    private Alarm readForm() {
        Alarm a = alarm.copy();
        a.hour = hour;
        a.minute = minute;
        a.days = checkedDays();
        a.label = label.getText().toString().trim();
        a.player = player.getCheckedRadioButtonId() == R.id.player_youtube_app
                ? Alarm.PLAY_YOUTUBE_APP
                : Alarm.PLAY_IN_APP;
        a.rampSeconds = Alarm.RAMP_CHOICES[ramp.selected()];
        a.snoozeMinutes = Alarm.SNOOZE_CHOICES[snooze.selected()];
        a.startVolume = startVolume.getProgress();
        a.maxVolume = topVolume.getProgress();
        a.vibrate = vibrate.isChecked();
        int startAt = VideoLink.parseTypedTime(start.getText().toString());
        if (startAt >= 0) a.startSeconds = startAt;
        a.clamp();
        return a;
    }

    private void save() {
        if (VideoLink.parseTypedTime(start.getText().toString()) < 0) {
            start.setError(getString(R.string.bad_start_time));
            start.requestFocus();
            return;
        }
        Alarm a = readForm();
        // Compare with what is stored, not with the draft (which a rotation replaces).
        Alarm stored = a.id == 0 ? null : AlarmStore.get(this, a.id);
        boolean timeChanged = stored == null
                || a.hour != stored.hour || a.minute != stored.minute || a.days != stored.days;
        a.enabled = true;
        if (timeChanged) {
            a.snoozedUntil = 0;
            Notifications.cancelSnoozed(this, a.id);
        } else {
            // The form's copy is from when the editor opened: a snooze since then is kept.
            a.snoozedUntil = stored.snoozedUntil;
        }
        AlarmStore.save(this, a);
        ZonedDateTime now = ZonedDateTime.now();
        Scheduler.schedule(this, a, now);
        ZonedDateTime next = Schedule.next(a, now);
        if (next != null) {
            Toast.makeText(this, getString(R.string.saved_rings, Format.until(this, now, next)), Toast.LENGTH_LONG)
                    .show();
        }
        finish();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.delete_question)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    Scheduler.cancel(this, alarm.id);
                    AlarmStore.delete(this, alarm.id);
                    Notifications.cancelSnoozed(this, alarm.id);
                    finish();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
