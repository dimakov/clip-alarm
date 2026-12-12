package app.clipalarm;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** YouTube account, ring limit, backup tone, and the phone settings alarms depend on. */
public class SettingsActivity extends Activity {
    private static final int REQUEST_TONE = 1;

    private TextView accountStatus;
    private Button signIn;
    private Button signOut;
    private TextView toneName;
    private LinearLayout checks;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        Ui.header(this, R.string.settings, this::finish);
        accountStatus = findViewById(R.id.account_status);
        signIn = findViewById(R.id.account_sign_in);
        signOut = findViewById(R.id.account_sign_out);
        toneName = findViewById(R.id.tone_name);
        checks = findViewById(R.id.checks);

        signIn.setOnClickListener(v -> startActivity(
                new Intent(this, BrowseActivity.class).putExtra(BrowseActivity.EXTRA_SIGN_IN, true)));
        signOut.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage(R.string.sign_out_question)
                .setPositiveButton(R.string.sign_out, (d, w) -> signOut())
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        findViewById(R.id.tone_choose).setOnClickListener(v -> chooseTone());
        buildRingLimit();
        ((TextView) findViewById(R.id.version)).setText(versionText());
    }

    @Override
    protected void onResume() {
        super.onResume();
        showAccount();
        showTone();
        showChecks();
    }

    // --- YouTube account ------------------------------------------------------------------------

    /**
     * Whether YouTube's sign-in cookies are in the app's cookie store, where the alarm player
     * reads them. Only cookie names are looked at; nothing leaves the phone.
     */
    static boolean signedIn() {
        String cookies = CookieManager.getInstance().getCookie("https://www.youtube.com");
        if (cookies == null) return false;
        for (String part : cookies.split(";")) {
            String name = part.trim().split("=", 2)[0];
            if (name.equals("LOGIN_INFO") || name.equals("SAPISID") || name.equals("__Secure-3PAPISID")) return true;
        }
        return false;
    }

    private void showAccount() {
        boolean in = signedIn();
        accountStatus.setText(in ? R.string.account_signed_in : R.string.account_signed_out);
        signIn.setText(in ? R.string.account_switch : R.string.sign_in);
        signOut.setVisibility(in ? View.VISIBLE : View.GONE);
    }

    private void signOut() {
        CookieManager cookies = CookieManager.getInstance();
        cookies.removeAllCookies(done -> {
            cookies.flush();
            showAccount();
        });
        WebStorage.getInstance().deleteAllData();
    }

    // --- Ring limit and backup tone -------------------------------------------------------------

    private void buildRingLimit() {
        Spinner limit = findViewById(R.id.ring_limit);
        List<String> labels = new ArrayList<>();
        int selected = 0;
        int current = AlarmStore.ringLimitMinutes(this);
        for (int i = 0; i < AlarmStore.RING_LIMIT_CHOICES.length; i++) {
            int m = AlarmStore.RING_LIMIT_CHOICES[i];
            labels.add(getString(R.string.duration_minutes, m));
            if (m == current) selected = i;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        limit.setAdapter(adapter);
        limit.setSelection(selected);
        limit.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                AlarmStore.setRingLimitMinutes(SettingsActivity.this, AlarmStore.RING_LIMIT_CHOICES[position]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    @SuppressWarnings("deprecation")
    private void chooseTone() {
        String current = AlarmStore.backupTone(this);
        Intent pick = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, getString(R.string.backup_tone))
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                        current == null ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) : Uri.parse(current));
        try {
            startActivityForResult(pick, REQUEST_TONE);
        } catch (ActivityNotFoundException e) {
            toneName.setText(R.string.tone_picker_missing);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_TONE || resultCode != RESULT_OK || data == null) return;
        Uri picked = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        boolean isDefault = picked == null || picked.equals(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (!isDefault && !canRead(picked)) {
            // A sound from the phone's own files, say: the app has no permission to read those,
            // and the alarm would quietly fall back to the default sound.
            Toast.makeText(this, R.string.tone_unreadable, Toast.LENGTH_LONG).show();
            return;
        }
        AlarmStore.setBackupTone(this, isDefault ? null : picked.toString());
        showTone();
    }

    private boolean canRead(Uri uri) {
        try (AssetFileDescriptor fd = getContentResolver().openAssetFileDescriptor(uri, "r")) {
            return fd != null;
        } catch (Exception e) {
            return false;
        }
    }

    private void showTone() {
        String chosen = AlarmStore.backupTone(this);
        if (chosen == null) {
            toneName.setText(R.string.tone_default);
            return;
        }
        Ringtone tone = RingtoneManager.getRingtone(this, Uri.parse(chosen));
        toneName.setText(tone == null ? chosen : tone.getTitle(this));
    }

    // --- Phone settings -------------------------------------------------------------------------

    private void showChecks() {
        checks.removeAllViews();
        NotificationManager nm = getSystemService(NotificationManager.class);
        addCheck(R.string.check_notifications, nm.areNotificationsEnabled(),
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            addCheck(R.string.check_full_screen, nm.canUseFullScreenIntent(),
                    new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri()));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            addCheck(R.string.check_exact, Scheduler.canScheduleExact(this),
                    new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri()));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        addCheck(R.string.check_battery, pm.isIgnoringBatteryOptimizations(getPackageName()),
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    private Uri packageUri() {
        return Uri.parse("package:" + getPackageName());
    }

    private void addCheck(int label, boolean ok, Intent fix) {
        View row = getLayoutInflater().inflate(R.layout.item_check, checks, false);
        TextView text = row.findViewById(R.id.check_text);
        text.setText(getString(ok ? R.string.check_ok : R.string.check_missing, getString(label)));
        Button open = row.findViewById(R.id.check_open);
        open.setOnClickListener(v -> {
            try {
                startActivity(fix);
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()));
            }
        });
        checks.addView(row);
    }

    private String versionText() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return getString(R.string.version, info.versionName, info.getLongVersionCode());
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }
}
