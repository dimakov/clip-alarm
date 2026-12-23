package app.clipalarm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Creates or edits one alarm. Back or Cancel leaves without saving. */
public class EditActivity extends Activity {
    static final String EXTRA_ID = "app.clipalarm.extra.ALARM_ID";
    /** Opens a new alarm with everything copied from this one ("Duplicate" in the list). */
    static final String EXTRA_COPY_OF = "app.clipalarm.extra.COPY_OF";
    static final String EXTRA_VIDEO_ID = "app.clipalarm.extra.VIDEO_ID";
    static final String EXTRA_VIDEO_START = "app.clipalarm.extra.VIDEO_START";
    /** The form's alarm. Up to 0.14 it was "alarm", a list: a screen left open over the update has that. */
    private static final String STATE_DRAFT = "draft";

    private static final int REQUEST_BROWSE = 1;

    private Alarm alarm;
    /** What the lookup found about the video (channel, or why it cannot play), or null. */
    private String infoText;
    private TimeEditor time;
    private DayPicker days;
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
    private Switch solveToStop;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_edit);
        Ui.bottomBar(this, findViewById(R.id.bottom_bar));

        alarm = loadAlarm(savedInstanceState);
        Ui.header(this, alarm.id == 0 ? R.string.title_new_alarm : R.string.title_edit_alarm, this::finish);

        time = new TimeEditor(this);
        days = new DayPicker(findViewById(R.id.days), findViewById(R.id.repeat_summary));
        label = findViewById(R.id.label);
        videoTitle = findViewById(R.id.video_title);
        videoInfo = findViewById(R.id.video_info);
        videoThumbnail = findViewById(R.id.video_thumbnail);
        videoThumbnail.setClipToOutline(true);
        link = findViewById(R.id.video_link);
        start = findViewById(R.id.video_start);
        player = findViewById(R.id.player);
        playerHint = findViewById(R.id.player_hint);
        ramp = new Choices(findViewById(R.id.ramp), Alarm.RAMP_CHOICES, s -> Format.seconds(this, s));
        startVolume = findViewById(R.id.start_volume);
        topVolume = findViewById(R.id.top_volume);
        startVolumeValue = findViewById(R.id.start_volume_value);
        topVolumeValue = findViewById(R.id.top_volume_value);
        snooze = new Choices(findViewById(R.id.snooze), Alarm.SNOOZE_CHOICES, m -> Format.snooze(this, m));
        vibrate = findViewById(R.id.vibrate);
        solveToStop = findViewById(R.id.solve_to_stop);

        buildVolume();
        player.setOnCheckedChangeListener((group, checked) -> playerHint.setText(
                checked == R.id.player_youtube_app ? R.string.player_youtube_app_hint : R.string.player_in_app_hint));
        Ui.icon(findViewById(R.id.browse), R.drawable.ic_smart_display, R.color.accent_red);
        Ui.icon(findViewById(R.id.paste_link), R.drawable.ic_link, 0);
        Ui.icon(findViewById(R.id.test), R.drawable.ic_play, 0);
        Ui.icon(findViewById(R.id.delete), R.drawable.ic_delete, 0);

        findViewById(R.id.paste_link).setOnClickListener(v -> pasteLink());
        findViewById(R.id.browse).setOnClickListener(v ->
                startActivityForResult(new Intent(this, BrowseActivity.class), REQUEST_BROWSE));
        findViewById(R.id.clear_video).setOnClickListener(v -> {
            // Empty the link field too, or restoring its text after a rotation picks the video again.
            link.setText("");
            setVideo("", 0, "");
        });
        findViewById(R.id.save).setOnClickListener(v -> save());
        findViewById(R.id.test).setOnClickListener(v -> RingService.ring(this, readForm(), Ring.Kind.TEST));
        findViewById(R.id.cancel).setOnClickListener(v -> finish());
        View delete = findViewById(R.id.delete);
        delete.setVisibility(alarm.id == 0 ? View.GONE : View.VISIBLE);
        delete.setOnClickListener(v -> confirmDelete());
        Ui.onText(link, text -> {
            VideoLink found = VideoLink.parse(text.toString());
            if (found == null) return;
            if (!found.id.equals(alarm.videoId)) {
                setVideo(found.id, found.startSeconds, "");
            } else if (found.startSeconds != alarm.startSeconds) {
                // Same video, another t=: take the new start time, keep the title.
                setVideo(found.id, found.startSeconds, alarm.videoTitle);
            }
        });

        showAlarm();
        // A shared video, or a stored one from before titles were looked up.
        if (alarm.hasVideo() && alarm.videoTitle.isEmpty()) lookUp(alarm.videoId);
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_BROWSE || resultCode != RESULT_OK || data == null) return;
        String id = data.getStringExtra(BrowseActivity.RESULT_VIDEO_ID);
        if (!VideoLink.isValidId(id)) return;
        link.setText("");
        setVideo(id, data.getIntExtra(BrowseActivity.RESULT_START, 0), "");
    }

    private Alarm loadAlarm(Bundle state) {
        String draft = state == null ? null : state.getString(STATE_DRAFT);
        if (draft != null) return Alarm.fromText(draft);
        int id = getIntent().getIntExtra(EXTRA_ID, 0);
        Alarm loaded = id == 0 ? null : AlarmStore.get(this, id);
        Alarm a = loaded != null ? loaded : new Alarm();
        Alarm original = AlarmStore.get(this, getIntent().getIntExtra(EXTRA_COPY_OF, 0));
        if (loaded == null && original != null) {
            // A new alarm like the original, with nothing of its ringing state.
            a = original.copy();
            a.id = 0;
            a.enabled = true;
            a.snoozedUntil = 0;
            a.skippedDay = 0;
        }
        String sharedId = getIntent().getStringExtra(EXTRA_VIDEO_ID);
        if (VideoLink.isValidId(sharedId)) {
            a.videoId = sharedId;
            a.videoTitle = "";
            a.startSeconds = getIntent().getIntExtra(EXTRA_VIDEO_START, 0);
        }
        return a;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        // Always saved, even with an unreadable start time (the field keeps its own text), so a
        // rotation never loses the video or the days.
        out.putString(STATE_DRAFT, readForm().toText());
    }

    private void buildVolume() {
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
        time.show(alarm.hour, alarm.minute);
        days.show(alarm.days);
        label.setText(alarm.label);
        player.check(alarm.inYouTubeApp ? R.id.player_youtube_app : R.id.player_in_app);
        ramp.choose(alarm.rampSeconds);
        snooze.choose(alarm.snoozeMinutes);
        topVolume.setProgress(alarm.maxVolume);
        startVolume.setProgress(alarm.startVolume);
        showVolumeValues();
        vibrate.setChecked(alarm.vibrate);
        solveToStop.setChecked(alarm.solveToStop);
        showVideo();
        showStart();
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
            if (info.problem != 0) {
                infoText = getString(info.problem);
            } else {
                alarm.videoTitle = info.title;
                infoText = info.channel.isEmpty() ? null : getString(R.string.video_by, info.channel);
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
        a.hour = time.hour();
        a.minute = time.minute();
        a.days = days.days();
        a.label = label.getText().toString().trim();
        a.inYouTubeApp = player.getCheckedRadioButtonId() == R.id.player_youtube_app;
        a.rampSeconds = ramp.chosen();
        a.snoozeMinutes = snooze.chosen();
        a.startVolume = startVolume.getProgress();
        a.maxVolume = topVolume.getProgress();
        a.vibrate = vibrate.isChecked();
        a.solveToStop = solveToStop.isChecked();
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
            a.skippedDay = 0;
        } else {
            // The form's copy is from when the editor opened: a snooze or skip since then is kept.
            a.snoozedUntil = stored.snoozedUntil;
            a.skippedDay = stored.skippedDay;
        }
        Ui.save(this, a);
        finish();
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.delete_question)
                .setPositiveButton(R.string.delete, (d, w) -> {
                    Scheduler.delete(this, alarm.id);
                    finish();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
