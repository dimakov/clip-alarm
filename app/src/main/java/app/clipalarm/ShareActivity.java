package app.clipalarm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Receives a video shared from the YouTube app (Share → Clip Alarm) and asks which alarm it is
 * for: a new one, or one of the existing alarms. Opens the editor with the video filled in.
 */
public class ShareActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Some apps share styled text (a CharSequence), which getStringExtra reads as null.
        CharSequence text = getIntent().getCharSequenceExtra(Intent.EXTRA_TEXT);
        VideoLink link = VideoLink.parse(text == null ? null : text.toString());
        if (link == null) {
            Toast.makeText(this, R.string.share_no_video, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        List<Alarm> alarms = AlarmStore.all(this);
        alarms.sort(Comparator.comparingInt(a -> a.hour * 60 + a.minute));
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.share_new_alarm));
        for (Alarm a : alarms) {
            String line = Format.time(this, a.hour, a.minute) + " · " + Format.days(this, a.days);
            if (!a.label.isEmpty()) line += " · " + a.label;
            items.add(line);
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.share_title)
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    int id = which == 0 ? 0 : alarms.get(which - 1).id;
                    startActivity(new Intent(this, EditActivity.class)
                            .putExtra(EditActivity.EXTRA_ID, id)
                            .putExtra(EditActivity.EXTRA_VIDEO_ID, link.id)
                            .putExtra(EditActivity.EXTRA_VIDEO_START, link.startSeconds));
                    finish();
                })
                .setOnCancelListener(d -> finish())
                .show();
    }
}
