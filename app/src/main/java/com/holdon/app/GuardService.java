package com.holdon.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import com.holdon.app.core.LockState;
import com.holdon.app.core.Matcher;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;

/**
 * Watches WhatsApp, Instagram and browsers. While locked, if the person shows up in a
 * chat header, profile header, search box or address bar, it backs out and shows
 * {@link BlockedActivity}. Reads the screen in memory only; stores and sends nothing.
 */
public class GuardService extends AccessibilityService {

    /** Chat and profile headers sit above this line (in dp from the top of the screen). */
    private static final int HEADER_BAND_DP = 115;
    /** Search boxes and "To:" fields sit above this line. Message composers sit lower. */
    private static final int TYPING_BAND_DP = 220;
    /** Longer text in the header area is a member list or a caption, not a name. */
    private static final int MAX_HEADER_TEXT = 60;
    private static final int MAX_NODES = 1500;
    private static final long SCAN_THROTTLE_MS = 350;
    private static final long BLOCK_DEBOUNCE_MS = 2000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Rect rect = new Rect();
    private final Runnable pendingScan = () -> {
        scanPending = false;
        scanNow();
    };

    private Prefs prefs;
    private Matcher matcher;
    private String matcherSource;
    private long lastScan;
    private long lastBlock;
    private boolean scanPending;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
    }

    @Override
    public void onInterrupt() {
        // Nothing to stop: the service only reacts to events.
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (pkg.equals(getPackageName())) return;

        long now = System.currentTimeMillis();
        LockState lock = prefs.lock();
        if (!lock.isProtectionOn(now)) return;

        if (Apps.SYSTEM_GUARDED.contains(pkg)) {
            requestScan();
            return;
        }
        boolean browser = Apps.BROWSERS.contains(pkg);
        if (!browser && !Apps.MESSAGING.contains(pkg)) return;
        if (!lock.isLocked(now)) return;

        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) {
            onTyped(event, browser);
        } else {
            requestScan();
        }
    }

    // ---- typing ------------------------------------------------------------

    private void onTyped(AccessibilityEvent event, boolean browser) {
        Matcher m = matcher();
        if (m.isEmpty()) return;
        AccessibilityNodeInfo src = event.getSource();
        String typed = null;
        if (src != null && src.getText() != null && !src.isShowingHintText()) {
            typed = src.getText().toString();
        } else if (src == null) {
            typed = join(event.getText());
        }
        if (typed == null || !m.matchesTyped(typed)) return;
        boolean inTypingArea = true;
        if (src != null && !browser) {
            src.getBoundsInScreen(rect);
            inTypingArea = rect.top < dp(TYPING_BAND_DP);
        }
        if (inTypingArea) block(src);
    }

    // ---- screen scans --------------------------------------------------------

    /** Scans now, or once the throttle window ends, so the final screen is never missed. */
    private void requestScan() {
        long since = SystemClock.uptimeMillis() - lastScan;
        if (since >= SCAN_THROTTLE_MS) {
            scanNow();
        } else if (!scanPending) {
            scanPending = true;
            handler.postDelayed(pendingScan, SCAN_THROTTLE_MS - since);
        }
    }

    private void scanNow() {
        lastScan = SystemClock.uptimeMillis();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) return;
        String pkg = root.getPackageName().toString();
        long now = System.currentTimeMillis();
        LockState lock = prefs.lock();
        if (!lock.isProtectionOn(now)) return;

        if (Apps.SYSTEM_GUARDED.contains(pkg)) {
            guardSettings(root);
            return;
        }
        boolean browser = Apps.BROWSERS.contains(pkg);
        if (!browser && !Apps.MESSAGING.contains(pkg)) return;
        if (!lock.isLocked(now)) return;

        Matcher m = matcher();
        if (m.isEmpty()) return;
        AccessibilityNodeInfo hit = findPerson(root, m, browser);
        if (hit != null) block(hit);
    }

    private AccessibilityNodeInfo findPerson(AccessibilityNodeInfo root, Matcher m, boolean browser) {
        int headerLimit = dp(HEADER_BAND_DP);
        int typingLimit = dp(TYPING_BAND_DP);
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int seen = 0;
        while (!queue.isEmpty() && seen++ < MAX_NODES) {
            AccessibilityNodeInfo n = queue.poll();
            if (n.isVisibleToUser()) {
                n.getBoundsInScreen(rect);
                CharSequence t = n.getText();
                if (t != null && t.length() > 0) {
                    String s = t.toString();
                    if (n.isEditable()) {
                        if (!n.isShowingHintText() && (browser || rect.top < typingLimit) && m.matchesTyped(s)) {
                            return n;
                        }
                    } else if (rect.bottom > 0 && rect.top < headerLimit
                            && s.length() <= MAX_HEADER_TEXT && !isListOrStatusLine(s)
                            && m.matchesTitle(s)) {
                        return n;
                    }
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) queue.add(c);
            }
        }
        return null;
    }

    // ---- tamper guard --------------------------------------------------------

    /**
     * While protection is on, backs out of the screens that would switch this app off
     * (its accessibility toggle, App info with Uninstall / Force stop, the uninstall
     * dialog). The in-app "Turn off" with its waiting period is the way out.
     */
    private void guardSettings(AccessibilityNodeInfo root) {
        String label = getString(R.string.app_name).toLowerCase(Locale.ROOT);
        String[] danger = {
                "uninstall", "force stop", "turn off", "use " + label, label + " shortcut",
                "stop " + label, "clear storage", "clear data", "deactivate", "disable"
        };
        boolean mentionsUs = false;
        boolean dangerous = false;
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int seen = 0;
        while (!queue.isEmpty() && seen++ < MAX_NODES && !(mentionsUs && dangerous)) {
            AccessibilityNodeInfo n = queue.poll();
            CharSequence t = n.getText();
            if (t != null) {
                String s = t.toString().toLowerCase(Locale.ROOT);
                if (s.contains(label)) mentionsUs = true;
                for (String d : danger) {
                    if (s.contains(d)) {
                        dangerous = true;
                        break;
                    }
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) queue.add(c);
            }
        }
        if (mentionsUs && dangerous) {
            long t = SystemClock.uptimeMillis();
            if (t - lastBlock < BLOCK_DEBOUNCE_MS) return;
            lastBlock = t;
            performGlobalAction(GLOBAL_ACTION_BACK);
            Toast.makeText(this, R.string.tamper_toast, Toast.LENGTH_LONG).show();
        }
    }

    // ---- blocking ------------------------------------------------------------

    private void block(AccessibilityNodeInfo node) {
        long t = SystemClock.uptimeMillis();
        if (t - lastBlock < BLOCK_DEBOUNCE_MS) return;
        lastBlock = t;
        if (node != null && node.isEditable()) {
            Bundle args = new Bundle();
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "");
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        }
        // Two backs: closes the keyboard or search, then leaves the chat or profile.
        performGlobalAction(GLOBAL_ACTION_BACK);
        handler.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_BACK), 180);
        handler.postDelayed(() -> {
            Intent i = new Intent(this, BlockedActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
        }, 360);
    }

    // ---- helpers -------------------------------------------------------------

    private Matcher matcher() {
        String src = prefs.getKeywordsText();
        if (matcher == null || !src.equals(matcherSource)) {
            matcher = new Matcher(prefs.getKeywords());
            matcherSource = src;
        }
        return matcher;
    }

    /**
     * Group chat subtitles ("Riya, Rohan, You") and "Riya is typing..." lines sit in the
     * header too. They mean a shared group, not her chat, so they must not trigger.
     */
    private static boolean isListOrStatusLine(String s) {
        String l = s.toLowerCase(Locale.ROOT);
        return l.contains(",") || l.contains("typing") || l.contains("recording");
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics());
    }

    private static String join(List<CharSequence> parts) {
        StringBuilder b = new StringBuilder();
        for (CharSequence p : parts) {
            if (p != null) b.append(p);
        }
        return b.toString();
    }
}
