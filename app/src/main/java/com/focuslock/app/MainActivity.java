package com.focuslock.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.View;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** The settings screen. */
public class MainActivity extends Activity {

    private View statusCard;
    private View statusDot;
    private TextView statusState;
    private TextView statusTitle;
    private TextView statusHint;
    private TextView statusAction;

    private Switch switchReels;
    private Switch switchShorts;
    private Switch switchHide;
    private Switch switchSchedule;
    private Switch switchDebug;

    private View timeRow;
    private View tileStart;
    private View tileEnd;
    private TextView timeStart;
    private TextView timeEnd;
    private TextView lockedNote;

    private View dividerShowScan;
    private View rowShowScan;

    /** True while the screen is being filled in, so switch listeners don't save half-loaded values. */
    private boolean refreshing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusCard = findViewById(R.id.statusCard);
        statusDot = findViewById(R.id.statusDot);
        statusState = findViewById(R.id.statusState);
        statusTitle = findViewById(R.id.statusTitle);
        statusHint = findViewById(R.id.statusHint);
        statusAction = findViewById(R.id.statusAction);

        switchReels = findViewById(R.id.switchReels);
        switchShorts = findViewById(R.id.switchShorts);
        switchHide = findViewById(R.id.switchHide);
        switchSchedule = findViewById(R.id.switchSchedule);
        switchDebug = findViewById(R.id.switchDebug);

        timeRow = findViewById(R.id.timeRow);
        tileStart = findViewById(R.id.tileStart);
        tileEnd = findViewById(R.id.tileEnd);
        timeStart = findViewById(R.id.timeStart);
        timeEnd = findViewById(R.id.timeEnd);
        lockedNote = findViewById(R.id.lockedNote);

        dividerShowScan = findViewById(R.id.dividerShowScan);
        rowShowScan = findViewById(R.id.rowShowScan);

        // Status card: opens Accessibility settings, where the blocker is switched on or off.
        View.OnClickListener openAccessibility =
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        statusCard.setOnClickListener(openAccessibility);
        statusAction.setOnClickListener(openAccessibility);

        // Switches save straight away. Tapping anywhere on a row flips its switch.
        bind(R.id.rowReels, switchReels, Prefs.BLOCK_REELS);
        bind(R.id.rowShorts, switchShorts, Prefs.BLOCK_SHORTS);
        bind(R.id.rowHide, switchHide, Prefs.HIDE_BUTTONS);
        bind(R.id.rowSchedule, switchSchedule, Prefs.SCHEDULE_ON);
        bind(R.id.rowDebug, switchDebug, Prefs.DEBUG_MODE);

        tileStart.setOnClickListener(v -> pickTime(true));
        tileEnd.setOnClickListener(v -> pickTime(false));

        findViewById(R.id.rowBattery).setOnClickListener(v -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", getPackageName(), null))));
        rowShowScan.setOnClickListener(v -> showRecording());
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh(); // Also picks up the blocker being switched on in Settings.
    }

    private void bind(int rowId, Switch toggle, String key) {
        toggle.setOnCheckedChangeListener((v, on) -> {
            if (refreshing) {
                return;
            }
            Prefs.get(this).edit().putBoolean(key, on).apply();
            refresh();
        });
        findViewById(rowId).setOnClickListener(v -> {
            if (toggle.isEnabled()) {
                toggle.toggle();
            }
        });
    }

    private void pickTime(boolean isStart) {
        if (Prefs.isInstagramLockedNow(this)) {
            return; // No loosening the rules while the lock is running.
        }
        int current = isStart ? Prefs.startMin(this) : Prefs.endMin(this);
        new TimePickerDialog(this, (view, hour, minute) -> {
            if (!Prefs.isInstagramLockedNow(this)) {
                Prefs.get(this).edit()
                        .putInt(isStart ? Prefs.START_MIN : Prefs.END_MIN, hour * 60 + minute)
                        .apply();
            }
            refresh();
        }, current / 60, current % 60, DateFormat.is24HourFormat(this)).show();
    }

    private void refresh() {
        refreshing = true;

        // Status card
        boolean on = isBlockerOn();
        statusCard.setBackgroundResource(on ? R.drawable.status_on : R.drawable.status_off);
        statusDot.setBackgroundResource(on ? R.drawable.dot_light : R.drawable.dot_grey);
        statusState.setText(on ? R.string.state_active : R.string.state_off);
        statusState.setTextColor(getColor(on ? R.color.grey_light : R.color.grey));
        statusTitle.setText(on ? R.string.status_on : R.string.status_off);
        statusTitle.setTextColor(getColor(on ? R.color.paper : R.color.ink));
        statusHint.setText(on ? R.string.status_on_hint : R.string.status_off_hint);
        statusHint.setTextColor(getColor(on ? R.color.grey_light : R.color.grey));
        statusAction.setVisibility(on ? View.GONE : View.VISIBLE);

        // Switches
        switchReels.setChecked(Prefs.blockReels(this));
        switchShorts.setChecked(Prefs.blockShorts(this));
        switchHide.setChecked(Prefs.hideButtons(this));
        switchSchedule.setChecked(Prefs.scheduleOn(this));
        boolean debug = Prefs.debugMode(this);
        switchDebug.setChecked(debug);
        dividerShowScan.setVisibility(debug ? View.VISIBLE : View.GONE);
        rowShowScan.setVisibility(debug ? View.VISIBLE : View.GONE);

        // Lock hours
        String until = Prefs.format(this, Prefs.endMin(this));
        timeStart.setText(Prefs.format(this, Prefs.startMin(this)));
        timeEnd.setText(until);
        boolean scheduleOn = Prefs.scheduleOn(this);
        boolean locked = Prefs.isInstagramLockedNow(this);
        timeRow.setAlpha(scheduleOn ? 1f : 0.4f);
        switchSchedule.setEnabled(!locked);
        tileStart.setEnabled(!locked);
        tileEnd.setEnabled(!locked);
        if (locked) {
            lockedNote.setText(getString(R.string.locked_note, until));
            lockedNote.setVisibility(View.VISIBLE);
        } else {
            lockedNote.setVisibility(View.GONE);
        }

        refreshing = false;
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
        text.setTypeface(Typeface.MONOSPACE);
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
