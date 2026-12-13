package app.clipalarm;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.content.res.ColorStateList;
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
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** YouTube account, ring limit, backup tone, and the phone settings alarms depend on. */
public class SettingsActivity extends Activity {
    private static final int REQUEST_TONE = 1;

    private TextView accountStatus;
    private TextView accountDetail;
    private Button signIn;
    private Button signOut;
    private TextView ringLimit;
    private Button tone;
    private LinearLayout checks;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        Ui.header(this, R.string.settings, this::finish);
        accountStatus = findViewById(R.id.account_status);
        accountDetail = findViewById(R.id.account_detail);
        signIn = findViewById(R.id.account_sign_in);
        signOut = findViewById(R.id.account_sign_out);
        ringLimit = findViewById(R.id.ring_limit);
        tone = findViewById(R.id.tone_choose);
        checks = findViewById(R.id.checks);

        signIn.setOnClickListener(v -> startActivity(
                new Intent(this, BrowseActivity.class).putExtra(BrowseActivity.EXTRA_SIGN_IN, true)));
        signOut.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage(R.string.sign_out_question)
                .setPositiveButton(R.string.sign_out, (d, w) -> signOut())
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        tone.setOnClickListener(v -> chooseTone());
        findViewById(R.id.ring_limit_row).setOnClickListener(v -> chooseRingLimit());
        showRingLimit();
        ((TextView) findViewById(R.id.version)).setText(versionText());
    }

    @Override
    protected void onResume() {
        super.onResume();
        showAccount();
        showTone();
        showChecks();
        String report = RingReport.read(this);
        ((TextView) findViewById(R.id.last_ring)).setText(report.isEmpty() ? getString(R.string.last_ring_none) : report);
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
        accountDetail.setText(in ? R.string.account_detail_in : R.string.account_detail_out);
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

    private void showRingLimit() {
        String value = getString(R.string.duration_minutes, AlarmStore.ringLimitMinutes(this));
        ringLimit.setText(value);
        findViewById(R.id.ring_limit_row).setContentDescription(getString(R.string.ring_limit_description, value));
    }

    private void chooseRingLimit() {
        int[] choices = AlarmStore.RING_LIMIT_CHOICES;
        String[] labels = new String[choices.length];
        int selected = -1;
        int current = AlarmStore.ringLimitMinutes(this);
        for (int i = 0; i < choices.length; i++) {
            labels[i] = getString(R.string.duration_minutes, choices[i]);
            if (choices[i] == current) selected = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.ring_limit_question)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    AlarmStore.setRingLimitMinutes(this, choices[which]);
                    showRingLimit();
                    dialog.dismiss();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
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
            Toast.makeText(this, R.string.tone_picker_missing, Toast.LENGTH_LONG).show();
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
        String name;
        if (chosen == null) {
            name = getString(R.string.tone_default);
        } else {
            Ringtone ringtone = RingtoneManager.getRingtone(this, Uri.parse(chosen));
            name = ringtone == null ? chosen : ringtone.getTitle(this);
        }
        tone.setText(name);
        tone.setContentDescription(getString(R.string.backup_tone_description, name));
    }

    // --- Phone settings -------------------------------------------------------------------------

    private void showChecks() {
        checks.removeAllViews();
        NotificationManager nm = getSystemService(NotificationManager.class);
        addCheck(R.string.check_notifications, nm.areNotificationsEnabled(), R.string.check_allowed,
                R.string.check_blocked,
                new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        boolean fullScreen = Notifications.fullScreenAllowed(this);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            addCheck(R.string.check_full_screen, fullScreen, R.string.check_allowed,
                    R.string.check_blocked, new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri()));
        }
        findViewById(R.id.full_screen_note).setVisibility(fullScreen ? View.GONE : View.VISIBLE);
        View appInfo = findViewById(R.id.full_screen_app_info);
        appInfo.setVisibility(fullScreen ? View.GONE : View.VISIBLE);
        appInfo.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri())));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            addCheck(R.string.check_exact, Scheduler.canScheduleExact(this), R.string.check_allowed,
                    R.string.check_blocked, new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri()));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        addCheck(R.string.check_battery, pm.isIgnoringBatteryOptimizations(getPackageName()),
                R.string.check_unrestricted, R.string.check_restricted,
                new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    private Uri packageUri() {
        return Uri.parse("package:" + getPackageName());
    }

    /** A green row with a check mark when the setting is as alarms need it, a red one with Fix when it is not. */
    private void addCheck(int title, boolean ok, int okState, int badState, Intent fix) {
        View row = getLayoutInflater().inflate(R.layout.item_check, checks, false);
        int color = getColor(ok ? R.color.on_success_container : R.color.on_warning_card);
        row.setBackgroundResource(ok ? R.drawable.bg_check_ok : R.drawable.bg_check_missing);
        ImageView icon = row.findViewById(R.id.check_icon);
        icon.setImageResource(ok ? R.drawable.ic_check_circle : R.drawable.ic_cancel);
        icon.setImageTintList(ColorStateList.valueOf(color));
        TextView name = row.findViewById(R.id.check_title);
        name.setText(title);
        name.setTextColor(color);
        TextView state = row.findViewById(R.id.check_state);
        state.setText(ok ? okState : badState);
        state.setTextColor(color);
        ImageView done = row.findViewById(R.id.check_done);
        Button fixButton = row.findViewById(R.id.check_fix);
        if (ok) {
            done.setImageTintList(ColorStateList.valueOf(color));
        } else {
            done.setVisibility(View.GONE);
            fixButton.setVisibility(View.VISIBLE);
            fixButton.setContentDescription(getString(R.string.check_button_description, fixButton.getText(), name.getText()));
            fixButton.setOnClickListener(v -> {
                try {
                    startActivity(fix);
                } catch (ActivityNotFoundException e) {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri()));
                }
            });
        }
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
