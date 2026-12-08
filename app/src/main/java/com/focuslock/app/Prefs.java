package com.focuslock.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateFormat;

import java.util.Calendar;

/** Saved settings and the lock-hours maths. Times are stored as minutes after midnight. */
final class Prefs {

    static final String BLOCK_REELS = "block_reels";
    static final String BLOCK_SHORTS = "block_shorts";
    static final String HIDE_BUTTONS = "hide_buttons";
    static final String ALLOW_DM_REELS = "allow_dm_reels";
    static final String SCHEDULE_ON = "schedule_on";
    static final String START_MIN = "start_min";
    static final String END_MIN = "end_min";
    static final String DEBUG_MODE = "debug_mode";
    static final String LAST_SCAN = "last_scan";

    private static final String FILE = "focuslock";

    private Prefs() {
    }

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean blockReels(Context c) {
        return get(c).getBoolean(BLOCK_REELS, true);
    }

    static boolean blockShorts(Context c) {
        return get(c).getBoolean(BLOCK_SHORTS, true);
    }

    static boolean hideButtons(Context c) {
        return get(c).getBoolean(HIDE_BUTTONS, true);
    }

    /** Reels a friend sends in a chat can be watched; scrolling on to other Reels is still blocked. */
    static boolean allowDmReels(Context c) {
        return get(c).getBoolean(ALLOW_DM_REELS, true);
    }

    static boolean scheduleOn(Context c) {
        return get(c).getBoolean(SCHEDULE_ON, false);
    }

    /** Default lock hours: 10:00 PM to 7:00 AM. */
    static int startMin(Context c) {
        return get(c).getInt(START_MIN, 22 * 60);
    }

    static int endMin(Context c) {
        return get(c).getInt(END_MIN, 7 * 60);
    }

    static boolean debugMode(Context c) {
        return get(c).getBoolean(DEBUG_MODE, false);
    }

    static String lastScan(Context c) {
        return get(c).getString(LAST_SCAN, "");
    }

    static boolean isInstagramLockedNow(Context c) {
        if (!scheduleOn(c)) {
            return false;
        }
        Calendar now = Calendar.getInstance();
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        return inWindow(minute, startMin(c), endMin(c));
    }

    /** True when {@code now} falls in [start, end). Handles windows that cross midnight, like 10 PM to 7 AM. */
    static boolean inWindow(int now, int start, int end) {
        if (start == end) {
            return false;
        }
        if (start < end) {
            return now >= start && now < end;
        }
        return now >= start || now < end;
    }

    /** Formats minutes after midnight in the phone's own 12- or 24-hour style. */
    static String format(Context c, int minutes) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, minutes / 60);
        cal.set(Calendar.MINUTE, minutes % 60);
        return DateFormat.getTimeFormat(c).format(cal.getTime());
    }
}
