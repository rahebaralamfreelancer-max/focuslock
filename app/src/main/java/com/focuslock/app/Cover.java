package com.focuslock.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/**
 * A plain, tap-swallowing box drawn on top of another app, used to hide the Reels and Shorts buttons.
 * It exists only on your screen. Instagram and YouTube never see it.
 */
final class Cover {

    private final AccessibilityService service;
    private final WindowManager windowManager;
    private final Rect shownAt = new Rect();
    private View view;
    private int shownColor;

    Cover(AccessibilityService service) {
        this.service = service;
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    void show(Rect bounds, int color) {
        if (bounds.isEmpty()) {
            hide();
            return;
        }
        try {
            if (view == null) {
                view = new View(service);
                view.setClickable(true); // Taps land on the box, not on the button underneath.
                view.setBackgroundColor(color);
                windowManager.addView(view, layoutFor(bounds));
            } else if (!bounds.equals(shownAt) || color != shownColor) {
                view.setBackgroundColor(color);
                windowManager.updateViewLayout(view, layoutFor(bounds));
            }
            shownAt.set(bounds);
            shownColor = color;
        } catch (RuntimeException e) {
            // The system refused the window (rare). Fail quietly; the Back-press still protects you.
            view = null;
            shownAt.setEmpty();
        }
    }

    void hide() {
        if (view == null) {
            return;
        }
        try {
            windowManager.removeView(view);
        } catch (RuntimeException ignored) {
            // Already gone.
        }
        view = null;
        shownAt.setEmpty();
    }

    boolean isShowing() {
        return view != null;
    }

    private static WindowManager.LayoutParams layoutFor(Rect b) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                b.width(),
                b.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = b.left;
        lp.y = b.top;
        // Use real screen coordinates even on phones with a notch or punch-hole camera.
        if (Build.VERSION.SDK_INT >= 30) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return lp;
    }
}
