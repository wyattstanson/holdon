package com.holdon.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Opaque boxes drawn over every row where the person appears (chat list, DM inbox,
 * share and forward lists). They swallow taps, so the row can't be opened or selected.
 * Accessibility overlays need no extra permission and disappear with the service.
 */
final class Overlays {

    private final AccessibilityService service;
    private final WindowManager wm;
    private final List<View> views = new ArrayList<>();

    Overlays(AccessibilityService service) {
        this.service = service;
        this.wm = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
    }

    boolean isShowing() {
        return !views.isEmpty();
    }

    void show(List<Rect> rects) {
        while (views.size() > rects.size()) {
            remove(views.remove(views.size() - 1));
        }
        for (int i = 0; i < rects.size(); i++) {
            WindowManager.LayoutParams lp = params(rects.get(i));
            if (i < views.size()) {
                try {
                    wm.updateViewLayout(views.get(i), lp);
                } catch (IllegalArgumentException e) {
                    views.set(i, add(lp));
                }
            } else {
                View v = add(lp);
                if (v != null) views.add(v);
            }
        }
        views.removeIf(v -> v == null);
    }

    void clear() {
        for (View v : views) remove(v);
        views.clear();
    }

    private View add(WindowManager.LayoutParams lp) {
        TextView v = new TextView(service);
        boolean night = (service.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        v.setBackgroundColor(night ? Color.rgb(28, 28, 30) : Color.rgb(242, 242, 242));
        v.setTextColor(night ? Color.rgb(120, 120, 128) : Color.rgb(150, 150, 150));
        v.setTextSize(12);
        v.setGravity(Gravity.CENTER);
        v.setText("Hidden");
        v.setClickable(true);       // swallow taps and long-presses on the row underneath
        v.setLongClickable(true);
        v.setOnClickListener(x -> { });
        v.setOnLongClickListener(x -> true);
        try {
            wm.addView(v, lp);
            return v;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private void remove(View v) {
        if (v == null) return;
        try {
            wm.removeViewImmediate(v);
        } catch (RuntimeException ignored) {
            // Already gone.
        }
    }

    private static WindowManager.LayoutParams params(Rect r) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                r.width(), r.height(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = r.left;
        lp.y = r.top;
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return lp;
    }
}
