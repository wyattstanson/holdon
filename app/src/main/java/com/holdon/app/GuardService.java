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

import com.holdon.app.core.FieldKind;
import com.holdon.app.core.LockState;
import com.holdon.app.core.Matcher;

import java.util.ArrayDeque;
import java.util.ArrayList;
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
    private static final long SCAN_THROTTLE_MS = 200;
    private static final long WATCHDOG_MS = 400;
    private static final long BLOCK_DEBOUNCE_MS = 2000;
    /** A list row taller than this is a message bubble or a post, not a row to hide. */
    private static final int MAX_ROW_DP = 220;
    private static final int MAX_OVERLAYS = 12;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Rect rect = new Rect();
    private final Runnable pendingScan = () -> {
        scanPending = false;
        scanNow();
    };
    private final Runnable watchdog = () -> {
        watchdogPosted = false;
        scanNow();
    };

    private Prefs prefs;
    private Overlays overlays;
    private Matcher matcher;
    private String matcherSource;
    private long lastScan;
    private long lastBlock;
    private boolean scanPending;
    private boolean watchdogPosted;

    /** The running service, so the app's screen can ask it to pause. Null when it's off. */
    private static volatile GuardService running;

    /**
     * Switches this service off so payment apps that refuse to run alongside Accessibility
     * apps will work. Android won't let an app switch it back on by itself, so a
     * notification stays up pointing at the switch.
     *
     * @return false if the service wasn't running
     */
    static boolean pauseForPayment(android.content.Context c) {
        GuardService s = running;
        if (s == null) return false;
        PauseNotice.show(c);
        s.overlays.clear();
        s.disableSelf();
        return true;
    }

    /** Checks the screen again now, so "Lock now" takes effect without waiting for a tap. */
    static void rescan() {
        GuardService s = running;
        if (s != null) s.handler.post(s::requestScan);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        overlays = new Overlays(this);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        running = this;
        PauseNotice.clear(this);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (running == this) running = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onInterrupt() {
        overlays.clear();
    }

    @Override
    public void onDestroy() {
        if (running == this) running = null;
        handler.removeCallbacksAndMessages(null);
        overlays.clear();
        super.onDestroy();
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
        if (src == null) {
            // Can't tell which box this is. A full scan can, so let it decide.
            requestScan();
            return;
        }
        if (src.getText() == null || src.isShowingHintText()) return;
        if (!m.matchesTyped(src.getText().toString())) return;
        src.getBoundsInScreen(rect);
        if (isSearchBox(src, browser, rect)) block(src);
    }

    /**
     * Search boxes, "To:" fields and address bars count. A message you're writing to
     * someone else does not, even if it has her name in it.
     */
    private boolean isSearchBox(AccessibilityNodeInfo n, boolean browser, Rect bounds) {
        CharSequence hint = n.getHintText();
        FieldKind kind = FieldKind.classify(hint == null ? null : hint.toString(),
                n.getViewIdResourceName());
        if (kind == FieldKind.SEARCH) return true;
        if (kind == FieldKind.MESSAGE) return false;
        return browser || bounds.top < dp(TYPING_BAND_DP);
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
        String pkg = root == null || root.getPackageName() == null ? null : root.getPackageName().toString();
        long now = System.currentTimeMillis();
        LockState lock = prefs.lock();
        if (pkg == null || !lock.isProtectionOn(now)) {
            overlays.clear();
            return;
        }
        if (Apps.SYSTEM_GUARDED.contains(pkg)) {
            overlays.clear();
            guardSettings(root);
            return;
        }
        boolean browser = Apps.BROWSERS.contains(pkg);
        boolean messaging = Apps.MESSAGING.contains(pkg);
        Matcher m = matcher();
        if ((!browser && !messaging) || !lock.isLocked(now) || m.isEmpty()) {
            overlays.clear();
            return;
        }
        AccessibilityNodeInfo hit = findPerson(root, m, browser);
        if (hit != null) {
            overlays.clear();
            block(hit);
            return;
        }
        if (messaging) {
            overlays.show(findRows(root, m));
        } else {
            overlays.clear();
        }
        // While boxes are up, keep re-checking: they must follow scrolling and vanish
        // when you leave the app (the launcher sends no events to this service).
        if (overlays.isShowing() && !watchdogPosted) {
            watchdogPosted = true;
            handler.postDelayed(watchdog, WATCHDOG_MS);
        }
    }

    /**
     * Rows where the person is the whole label: chat list entries, DM inbox rows,
     * share and forward targets, call log entries, story bubbles, search results.
     */
    private List<Rect> findRows(AccessibilityNodeInfo root, Matcher m) {
        List<Rect> out = new ArrayList<>();
        int maxRow = dp(MAX_ROW_DP);
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        int seen = 0;
        while (!queue.isEmpty() && seen++ < MAX_NODES && out.size() < MAX_OVERLAYS) {
            AccessibilityNodeInfo n = queue.poll();
            if (n.isVisibleToUser() && !n.isEditable()) {
                CharSequence t = n.getText();
                CharSequence cd = n.getContentDescription();
                if ((t != null && m.isExactly(t.toString())) || (cd != null && m.isExactly(cd.toString()))) {
                    Rect r = rowBounds(n, maxRow);
                    if (r.width() > 0 && r.height() > 0 && !containsSame(out, r)) out.add(r);
                }
            }
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) queue.add(c);
            }
        }
        return out;
    }

    /** The tappable row around a label, or the label itself padded a little. */
    private Rect rowBounds(AccessibilityNodeInfo label, int maxRow) {
        AccessibilityNodeInfo p = label;
        for (int i = 0; i < 5 && p != null; i++) {
            if (p.isClickable() || p.isLongClickable()) {
                Rect r = new Rect();
                p.getBoundsInScreen(r);
                if (r.height() > 0 && r.height() <= maxRow) return r;
                break;
            }
            p = p.getParent();
        }
        Rect r = new Rect();
        label.getBoundsInScreen(r);
        int pad = dp(6);
        r.set(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad);
        return r;
    }

    private static boolean containsSame(List<Rect> list, Rect r) {
        for (Rect x : list) {
            if (x.contains(r) || r.contains(x)) return true;
        }
        return false;
    }

    private AccessibilityNodeInfo findPerson(AccessibilityNodeInfo root, Matcher m, boolean browser) {
        int headerLimit = dp(HEADER_BAND_DP);
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        // Parallel to queue: whether that node sits inside a list (messages, results, rows).
        ArrayDeque<Boolean> inList = new ArrayDeque<>();
        queue.add(root);
        inList.add(false);
        int seen = 0;
        boolean searching = false;
        boolean chatScreen = false;
        AccessibilityNodeInfo headerHit = null;
        AccessibilityNodeInfo listHeaderHit = null;
        while (!queue.isEmpty() && seen++ < MAX_NODES) {
            AccessibilityNodeInfo n = queue.poll();
            boolean listed = inList.poll();
            if (n.isVisibleToUser()) {
                n.getBoundsInScreen(rect);
                if (n.isEditable() && isMessageBox(n)) chatScreen = true;
                CharSequence t = n.getText();
                if (t != null && t.length() > 0) {
                    String s = t.toString();
                    if (n.isEditable()) {
                        if (!n.isShowingHintText() && isSearchBox(n, browser, rect)) {
                            if (m.matchesTyped(s)) return n;
                            searching = true;
                        }
                    } else if (rect.bottom > 0 && rect.top < headerLimit
                            && s.length() <= MAX_HEADER_TEXT && !isListOrStatusLine(s)
                            && m.matchesTitle(s)) {
                        if (!listed && headerHit == null) headerHit = n;
                        if (listed && listHeaderHit == null) listHeaderHit = n;
                    }
                }
            }
            boolean childListed = listed || isList(n);
            for (int i = 0; i < n.getChildCount(); i++) {
                AccessibilityNodeInfo c = n.getChild(i);
                if (c != null) {
                    queue.add(c);
                    inList.add(childListed);
                }
            }
        }
        // While you're typing a search for someone else, their row can land near the top of
        // the results. That is a list, not their chat: the overlay hides it instead.
        if (searching) return null;
        if (headerHit != null) return headerHit;
        // In a chat with someone else, a message that mentions her can scroll up under the
        // title bar. That is a message, not the title of her chat.
        return chatScreen ? null : listHeaderHit;
    }

    private boolean isMessageBox(AccessibilityNodeInfo n) {
        CharSequence hint = n.getHintText();
        return FieldKind.classify(hint == null ? null : hint.toString(),
                n.getViewIdResourceName()) == FieldKind.MESSAGE;
    }

    private static boolean isList(AccessibilityNodeInfo n) {
        if (n.getCollectionInfo() != null) return true;
        CharSequence cls = n.getClassName();
        if (cls == null) return false;
        String c = cls.toString();
        return c.endsWith("RecyclerView") || c.endsWith("ListView");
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
}
