package com.focuslock.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** The settings screen. */
public class MainActivity extends Activity {

    private TextView statusText;
    private TextView enableHelp;
    private TextView lockedNote;
    private Button btnEnable;
    private Button btnStart;
    private Button btnEnd;
    private Switch switchReels;
    private Switch switchShorts;
    private Switch switchHide;
    private Switch switchSchedule;
    private Switch switchDebug;

    /** True while the screen is being filled in, so switch listeners don't save half-loaded values. */
    private boolean refreshing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        enableHelp = findViewById(R.id.enableHelp);
        lockedNote = findViewById(R.id.lockedNote);
        btnEnable = findViewById(R.id.btnEnable);
        btnStart = findViewById(R.id.btnStart);
        btnEnd = findViewById(R.id.btnEnd);
        switchReels = findViewById(R.id.switchReels);
        switchShorts = findViewById(R.id.switchShorts);
        switchHide = findViewById(R.id.switchHide);
        switchSchedule = findViewById(R.id.switchSchedule);
        switchDebug = findViewById(R.id.switchDebug);

        btnEnable.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        findViewById(R.id.btnAppSettings).setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))));

        switchReels.setOnCheckedChangeListener((v, on) -> save(Prefs.BLOCK_REELS, on));
        switchShorts.setOnCheckedChangeListener((v, on) -> save(Prefs.BLOCK_SHORTS, on));
        switchHide.setOnCheckedChangeListener((v, on) -> save(Prefs.HIDE_BUTTONS, on));
        switchSchedule.setOnCheckedChangeListener((v, on) -> save(Prefs.SCHEDULE_ON, on));
        switchDebug.setOnCheckedChangeListener((v, on) -> save(Prefs.DEBUG_MODE, on));

        btnStart.setOnClickListener(v -> pickTime(true));
        btnEnd.setOnClickListener(v -> pickTime(false));
        findViewById(R.id.btnShowScan).setOnClickListener(v -> showRecording());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(); // Also picks up the blocker being switched on in Settings.
    }

    private void save(String key, boolean value) {
        if (refreshing) {
            return;
        }
        Prefs.get(this).edit().putBoolean(key, value).apply();
        refresh();
    }

    private void pickTime(boolean isStart) {
        int current = isStart ? Prefs.startMin(this) : Prefs.endMin(this);
        new TimePickerDialog(this, (view, hour, minute) -> {
            // No loosening the rules while the lock is running.
            if (!Prefs.isInstagramLockedNow(this)) {
                Prefs.get(this).edit()
                        .putInt(isStart ? Prefs.START_MIN : Prefs.END_MIN, hour * 60 + minute)
                        .apply();
            }
            refresh();
        }, current / 60, current % 60, DateFormat.is24HourFormat(this)).show();
    }

    private void showRecording() {
        String recording = Prefs.lastScan(this);
        if (recording.isEmpty()) {
            Toast.makeText(this, R.string.scan_empty, Toast.LENGTH_LONG).show();
            return;
        }
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16, getResources().getDisplayMetrics());
        TextView text = new TextView(this);
        text.setText(recording);
        text.setTextIsSelectable(true);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        text.setTypeface(android.graphics.Typeface.MONOSPACE);
        text.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);

        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_show_scan)
                .setView(scroll)
                .setPositiveButton(R.string.btn_copy, (d, w) -> {
                    ClipboardManager clipboard = getSystemService(ClipboardManager.class);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(ClipData.newPlainText("FocusLock recording", recording));
                        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.btn_close, null)
                .show();
    }

    private void refresh() {
        refreshing = true;

        boolean on = isBlockerOn();
        statusText.setText(on ? R.string.status_on : R.string.status_off);
        statusText.setTextColor(getColor(on ? R.color.ok : R.color.warn));
        enableHelp.setVisibility(on ? View.GONE : View.VISIBLE);
        btnEnable.setText(on ? R.string.btn_enable_again : R.string.btn_enable);

        switchReels.setChecked(Prefs.blockReels(this));
        switchShorts.setChecked(Prefs.blockShorts(this));
        switchHide.setChecked(Prefs.hideButtons(this));
        switchSchedule.setChecked(Prefs.scheduleOn(this));
        switchDebug.setChecked(Prefs.debugMode(this));

        String from = Prefs.format(this, Prefs.startMin(this));
        String until = Prefs.format(this, Prefs.endMin(this));
        btnStart.setText(getString(R.string.btn_from, from));
        btnEnd.setText(getString(R.string.btn_until, until));

        // While Instagram is locked, the lock hours can't be switched off or changed.
        boolean locked = Prefs.isInstagramLockedNow(this);
        switchSchedule.setEnabled(!locked);
        btnStart.setEnabled(!locked);
        btnEnd.setEnabled(!locked);
        if (locked) {
            lockedNote.setText(getString(R.string.locked_note, until));
            lockedNote.setVisibility(View.VISIBLE);
        } else {
            lockedNote.setVisibility(View.GONE);
        }

        refreshing = false;
    }

    /** Checks Android's list of switched-on accessibility services for ours. */
    private boolean isBlockerOn() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) {
            return false;
        }
        ComponentName me = new ComponentName(this, BlockerService.class);
        for (String entry : enabled.split(":")) {
            if (me.equals(ComponentName.unflattenFromString(entry))) {
                return true;
            }
        }
        return false;
    }
}
