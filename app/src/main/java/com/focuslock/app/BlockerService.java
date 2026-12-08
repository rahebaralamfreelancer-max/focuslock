package com.focuslock.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The blocker. Every time the screen changes, Android sends this service a short notice.
 * For any app other than Instagram or YouTube it only uses the notice to take the cover away;
 * it never reads those apps' screens. For Instagram and YouTube it checks, in order:
 *  1. Instagram during lock hours?        -> go Home and show the "locked" screen.
 *  2. Reels viewer / Shorts player open?  -> press Back.
 *  3. Reels / Shorts button on screen?    -> cover it with a plain box.
 *
 * WHEN AN UPDATE BREAKS SOMETHING: turn on debug mode in the app, open the broken screen,
 * copy the recording, and update the names in the "screen element names" section below.
 */
public class BlockerService extends AccessibilityService {

    private static final String INSTAGRAM = "com.instagram.android";
    private static final String YOUTUBE = "com.google.android.youtube";

    // ---- Screen element names (update these if Instagram or YouTube change their apps) ----

    /** The full-screen Reels viewer (Reels tab, or a Reel opened from the feed or Explore). */
    private static final String REELS_VIEWER = INSTAGRAM + ":id/clips_viewer_view_pager";
    /** The full-screen Shorts player (Shorts tab, or a Short opened from Home or search). */
    private static final String SHORTS_PLAYER = YOUTUBE + ":id/reel_player_page_container";

    /**
     * A Reel a friend sent in a chat shows the sender's name, the time it was sent and a reply box.
     * When you scroll on to Instagram's own suggestions, those disappear and a "suggested" title shows up.
     */
    private static final String[] DM_REEL_MUST_SHOW = {
            INSTAGRAM + ":id/sender_username_or_fullname",
            INSTAGRAM + ":id/sender_timestamp",
            INSTAGRAM + ":id/reply_bar_edittext",
    };
    private static final String[] DM_REEL_MUST_NOT_SHOW = {
            INSTAGRAM + ":id/suggested_title",
    };

    /** The Reels button in Instagram's bottom bar, found by its name first and its label second. */
    private static final String[] REELS_BUTTON_IDS = {INSTAGRAM + ":id/clips_tab"};
    private static final String REELS_BUTTON_LABEL = "Reels";
    /** The Shorts button in YouTube's bottom bar has no stable name, so it is found by its label. */
    private static final String[] SHORTS_BUTTON_IDS = {};
    private static final String SHORTS_BUTTON_LABEL = "Shorts";

    // ---- Timing ----

    /** Screens change many times a second; checking at most this often keeps the battery happy. */
    private static final long SCAN_GAP_MS = 300;
    /** After pressing Back or Home, give the app this long to react before acting again. */
    private static final long ACTION_GAP_MS = 1200;
    /** Debug mode saves a recording at most this often. */
    private static final long DEBUG_SAVE_GAP_MS = 2000;
    /** A Reel opened from a chat takes a moment to show the sender's name; wait this long before judging it. */
    private static final long DM_CHECK_GRACE_MS = 700;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Integer> coverColors = new HashMap<>();
    private Cover cover;
    private String pendingPackage;
    private boolean scanQueued;
    private boolean colorCheckRunning;
    private long lastScanAt;
    private long lastActionAt;
    private long lastDebugSaveAt;
    /** When the Reels viewer last appeared on screen (0 = not on screen). */
    private long reelsViewerSince;

    private final Runnable scan = () -> {
        scanQueued = false;
        lastScanAt = SystemClock.elapsedRealtime();
        check(pendingPackage);
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        cover = new Cover(this);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null || cover == null) {
            return;
        }
        String pkg = event.getPackageName().toString();
        if (pkg.equals(getPackageName())) {
            return; // Our own cover, toast or screen: ignore, so the cover doesn't flicker.
        }
        if (!INSTAGRAM.equals(pkg) && !YOUTUBE.equals(pkg)) {
            // Another app, the keyboard, or the notification shade took over: take the cover away.
            if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                cover.hide();
            }
            return;
        }
        pendingPackage = pkg;
        queueScan(Math.max(0, SCAN_GAP_MS - (SystemClock.elapsedRealtime() - lastScanAt)));
    }

    private void queueScan(long delayMs) {
        if (scanQueued) {
            return;
        }
        scanQueued = true;
        handler.postDelayed(scan, delayMs);
    }

    private void check(String pkg) {
        if (pkg == null || cover == null) {
            return;
        }

        long sinceAction = SystemClock.elapsedRealtime() - lastActionAt;
        if (sinceAction < ACTION_GAP_MS) {
            // Just acted. Look again once the app has had time to react.
            queueScan(ACTION_GAP_MS - sinceAction);
            return;
        }

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) {
            return; // That app isn't the one in front right now.
        }

        if (Prefs.debugMode(this)) {
            saveRecording(root, pkg);
        }

        if (INSTAGRAM.equals(pkg)) {
            if (Prefs.isInstagramLockedNow(this)) {
                cover.hide();
                lastActionAt = SystemClock.elapsedRealtime();
                lockInstagram();
                return;
            }
            boolean blockReels = Prefs.blockReels(this);
            if (blockReels && isShowing(root, REELS_VIEWER)) {
                cover.hide();
                long now = SystemClock.elapsedRealtime();
                if (reelsViewerSince == 0) {
                    reelsViewerSince = now;
                }
                if (Prefs.allowDmReels(this)) {
                    if (isDmReel(root)) {
                        return; // A Reel a friend sent: let it play.
                    }
                    long shownFor = now - reelsViewerSince;
                    if (shownFor < DM_CHECK_GRACE_MS) {
                        queueScan(DM_CHECK_GRACE_MS - shownFor); // Give the sender's name a moment to appear.
                        return;
                    }
                }
                reelsViewerSince = 0;
                goBack(R.string.toast_reels);
                return;
            }
            reelsViewerSince = 0;
            updateCover(root, pkg, blockReels && Prefs.hideButtons(this), REELS_BUTTON_IDS, REELS_BUTTON_LABEL);
        } else {
            boolean blockShorts = Prefs.blockShorts(this);
            if (blockShorts && isShowing(root, SHORTS_PLAYER)) {
                goBack(R.string.toast_shorts);
                return;
            }
            updateCover(root, pkg, blockShorts && Prefs.hideButtons(this), SHORTS_BUTTON_IDS, SHORTS_BUTTON_LABEL);
        }
    }

    // ---- Actions ----

    private void goBack(int messageRes) {
        cover.hide();
        lastActionAt = SystemClock.elapsedRealtime();
        performGlobalAction(GLOBAL_ACTION_BACK);
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show();
    }

    private void lockInstagram() {
        performGlobalAction(GLOBAL_ACTION_HOME);
        Intent intent = new Intent(this, BlockedActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        try {
            startActivity(intent);
        } catch (RuntimeException ignored) {
            // Going Home has already closed Instagram, which is what matters.
        }
    }

    // ---- Hiding the button ----

    private void updateCover(AccessibilityNodeInfo root, String pkg, boolean wanted, String[] ids, String label) {
        if (!wanted) {
            cover.hide();
            return;
        }
        Rect button = findBottomBarButton(root, ids, label);
        if (button == null) {
            cover.hide(); // Button not on screen (keyboard open, full-screen video, another page...).
            return;
        }
        String colorKey = pkg + (isDarkMode() ? ":dark" : ":light");
        Integer color = coverColors.get(colorKey);
        if (color != null) {
            cover.show(button, color);
        } else if (!colorCheckRunning) {
            learnColor(colorKey, button);
        }
    }

    /**
     * Finds the button in the app's bottom bar, first by its internal name, then by its label.
     * Only things sitting in the bottom bar count, so a "Shorts" heading in the feed is ignored.
     */
    private static Rect findBottomBarButton(AccessibilityNodeInfo root, String[] ids, String label) {
        Rect window = new Rect();
        root.getBoundsInScreen(window);
        if (window.isEmpty()) {
            return null;
        }

        for (String id : ids) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(id);
            if (nodes == null) {
                continue;
            }
            for (AccessibilityNodeInfo node : nodes) {
                Rect r = visibleBounds(node);
                if (r != null && inBottomBar(r, window)) {
                    return r;
                }
            }
        }

        Rect found = null;
        List<AccessibilityNodeInfo> matches = root.findAccessibilityNodeInfosByText(label);
        if (matches == null) {
            return null;
        }
        for (AccessibilityNodeInfo node : matches) {
            if (!labelMatches(node.getContentDescription(), label) && !labelMatches(node.getText(), label)) {
                continue;
            }
            Rect r = visibleBounds(node);
            if (r == null || !inBottomBar(r, window)) {
                continue;
            }
            // Grow to the whole tappable tab (icon + label), but never wider than a tab.
            AccessibilityNodeInfo parent = node.getParent();
            for (int depth = 0; parent != null && depth < 4; depth++) {
                Rect p = visibleBounds(parent);
                if (p == null || !inBottomBar(p, window) || p.width() > window.width() * 0.4f) {
                    break;
                }
                if (parent.isClickable()) {
                    r = p;
                }
                parent = parent.getParent();
            }
            if (found == null) {
                found = new Rect(r);
            } else {
                found.union(r);
            }
        }
        return found;
    }

    private static boolean labelMatches(CharSequence value, String label) {
        if (value == null) {
            return false;
        }
        String v = value.toString().trim();
        return v.equalsIgnoreCase(label)
                || v.regionMatches(true, 0, label + ",", 0, label.length() + 1)
                || v.regionMatches(true, 0, label + " ", 0, label.length() + 1);
    }

    /** The bottom bar sits in the lowest slice of the window. */
    private static boolean inBottomBar(Rect r, Rect window) {
        int h = window.height();
        return r.top >= window.top + h * 0.82f
                && r.bottom >= window.top + h * 0.90f
                && r.height() <= h * 0.15f;
    }

    private static Rect visibleBounds(AccessibilityNodeInfo node) {
        if (node == null || !node.isVisibleToUser()) {
            return null;
        }
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        return (r.width() > 0 && r.height() > 0) ? r : null;
    }

    private boolean isDarkMode() {
        int mode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * Learns the bottom bar's exact colour once per app and theme by checking a single pixel
     * of the screen (Android 11 and newer). Nothing is saved except that one colour.
     * Older phones fall back to plain white or black.
     */
    private void learnColor(String colorKey, Rect button) {
        final int fallback = isDarkMode() ? Color.BLACK : Color.WHITE;
        if (Build.VERSION.SDK_INT < 30) {
            coverColors.put(colorKey, fallback);
            queueScan(0);
            return;
        }
        colorCheckRunning = true;
        final int x = button.left + 4;
        final int y = button.top + 4;
        try {
            takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                @Override
                public void onSuccess(ScreenshotResult result) {
                    int color = fallback;
                    HardwareBuffer buffer = result.getHardwareBuffer();
                    try {
                        Bitmap shot = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                        if (shot != null) {
                            Bitmap readable = shot.copy(Bitmap.Config.ARGB_8888, false);
                            if (readable != null) {
                                if (x >= 0 && y >= 0 && x < readable.getWidth() && y < readable.getHeight()) {
                                    color = readable.getPixel(x, y) | 0xFF000000;
                                }
                                readable.recycle();
                            }
                            shot.recycle();
                        }
                    } catch (RuntimeException ignored) {
                        // Keep the fallback colour.
                    } finally {
                        buffer.close();
                    }
                    colorLearned(colorKey, color);
                }

                @Override
                public void onFailure(int errorCode) {
                    if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT) {
                        colorCheckRunning = false; // Asked too soon. Try again shortly.
                        queueScan(500);
                    } else {
                        colorLearned(colorKey, fallback);
                    }
                }
            });
        } catch (RuntimeException e) {
            colorLearned(colorKey, fallback);
        }
    }

    private void colorLearned(String colorKey, int color) {
        colorCheckRunning = false;
        coverColors.put(colorKey, color);
        queueScan(0); // Look again, now with the colour known.
    }

    // ---- Debug mode ----

    /** Saves the names and labels of what's on screen, so a breakage can be diagnosed. No typed text is saved. */
    private void saveRecording(AccessibilityNodeInfo root, String pkg) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastDebugSaveAt < DEBUG_SAVE_GAP_MS) {
            return;
        }
        lastDebugSaveAt = now;

        Set<String> lines = new LinkedHashSet<>();
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        Rect r = new Rect();
        int visited = 0;
        while (!queue.isEmpty() && visited < 600 && lines.size() < 150) {
            AccessibilityNodeInfo node = queue.poll();
            visited++;
            if (node == null) {
                continue;
            }
            for (int i = 0; i < node.getChildCount(); i++) {
                queue.add(node.getChild(i));
            }
            if (!node.isVisibleToUser()) {
                continue;
            }
            String id = node.getViewIdResourceName();
            CharSequence desc = node.getContentDescription();
            if (id == null && desc == null) {
                continue;
            }
            node.getBoundsInScreen(r);
            String shortId = id == null ? "-" : id.substring(id.indexOf('/') + 1);
            String label = desc == null ? "" : clip(desc.toString(), 40);
            lines.add(shortId + " | " + label + " | " + r.toShortString() + (node.isSelected() ? " | selected" : ""));
        }

        StringBuilder out = new StringBuilder();
        out.append("App: ").append(pkg).append('\n');
        out.append("App version: ").append(appVersion(pkg)).append('\n');
        out.append("Recorded: ")
                .append(new SimpleDateFormat("d MMM yyyy, HH:mm:ss", Locale.US).format(new Date()))
                .append('\n');
        out.append("Android: ").append(Build.VERSION.RELEASE).append(", ").append(Build.MANUFACTURER)
                .append(' ').append(Build.MODEL).append('\n');
        out.append("Cover showing: ").append(cover.isShowing()).append("\n\n");
        out.append("name | label | position\n");
        for (String line : lines) {
            out.append(line).append('\n');
        }
        Prefs.get(this).edit().putString(Prefs.LAST_SCAN, out.toString()).apply();
    }

    private String appVersion(String pkg) {
        try {
            return getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (Exception e) {
            return "unknown";
        }
    }

    private static String clip(String s, int max) {
        s = s.replace('\n', ' ');
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    // ---- Helpers ----

    /** True while the Reel on screen is one a friend sent in a chat (not one you scrolled on to). */
    private static boolean isDmReel(AccessibilityNodeInfo root) {
        for (String id : DM_REEL_MUST_NOT_SHOW) {
            if (isShowing(root, id)) {
                return false;
            }
        }
        for (String id : DM_REEL_MUST_SHOW) {
            if (!isShowing(root, id)) {
                return false;
            }
        }
        return true;
    }

    /** True if a view with this name is actually visible on screen (not just preloaded in the background). */
    private static boolean isShowing(AccessibilityNodeInfo root, String viewId) {
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByViewId(viewId);
        if (nodes == null) {
            return false;
        }
        for (AccessibilityNodeInfo node : nodes) {
            if (visibleBounds(node) != null) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onInterrupt() {
        // Nothing to stop: this service never speaks or vibrates.
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (cover != null) {
            cover.hide();
        }
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(scan);
        if (cover != null) {
            cover.hide();
        }
        super.onDestroy();
    }
}
