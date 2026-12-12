package com.holdon.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.content.pm.PackageManager;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.holdon.app.core.LockState;
import com.holdon.app.core.PausePhrase;

import java.util.Date;
import java.util.List;

public class MainActivity extends Activity {

    private static final long[] UNLOCK_CHOICES_H = {6, 12, 24};
    private static final long[] COOLDOWN_CHOICES_H = {1, 6, 24};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            render();
            handler.postDelayed(this, 15_000);
        }
    };

    private Prefs prefs;
    private TextView status;
    private TextView statusDetail;
    private TextView a11yState;
    private TextView notifState;
    private EditText keywords;
    private RadioGroup unlockGroup;
    private RadioGroup cooldownGroup;
    private Button mainButton;
    private Button manualButton;
    private TextView manualNote;
    private TextView draftsTitle;
    private TextView draftsBody;
    private Button clearDrafts;
    private Button pauseButton;
    private Button lockNowButton;
    /** The unlock end time the "Lock now" notification currently shows; 0 when none. */
    private long noticeUntil;
    private EditText pausePhrase;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        setContentView(buildUi());
        keywords.setText(prefs.getKeywordsText());
        pausePhrase.setText(prefs.getPausePhrase());
        askForNotifications();
        selectChoice(unlockGroup, UNLOCK_CHOICES_H, prefs.lock().getUnlockWindowMs());
        selectChoice(cooldownGroup, COOLDOWN_CHOICES_H, prefs.lock().getCooldownMs());
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
        saveSettingsIfAllowed();
    }

    // ---- state -> screen -----------------------------------------------------

    private void render() {
        long now = System.currentTimeMillis();
        LockState lock = prefs.lock();
        boolean on = lock.isProtectionOn(now);
        boolean locked = lock.isLocked(now);
        boolean a11y = isAccessibilityOn();
        boolean notif = isNotificationAccessOn();

        a11yState.setText(a11y ? "On" : "Off");
        notifState.setText(notif ? "On" : "Off");

        if (!on) {
            status.setText("Protection is off");
            statusDetail.setText("Add who it's about below, then turn it on.");
        } else if (!a11y) {
            status.setText("Paused. Switch Steady back on.");
            statusDetail.setText("Accessibility is off, so nothing is blocked right now. Tap Open next to "
                    + "Accessibility below and turn Steady on.");
        } else if (locked) {
            status.setText("Locked. Wait for them to text first.");
            String extra = (!a11y || !notif)
                    ? "\n\nWarning: a permission above is off, so this isn't fully working."
                    : "";
            statusDetail.setText("The moment a message from them arrives on WhatsApp or Instagram, "
                    + "this unlocks by itself." + extra);
        } else {
            String src = prefs.getLastUnlockSource();
            status.setText("Unlocked until " + time(lock.getUnlockedUntil()));
            statusDetail.setText((src.isEmpty() ? "They reached out." : "They messaged you on " + src + ".")
                    + " Each new message from them extends this.");
        }

        keywords.setEnabled(!on);
        pausePhrase.setEnabled(!on);
        pauseButton.setVisibility(on && a11y ? View.VISIBLE : View.GONE);
        setGroupEnabled(unlockGroup, !on);
        setGroupEnabled(cooldownGroup, !on);

        long disableAt = lock.getDisableAt();
        if (!on) {
            mainButton.setText("Turn protection on");
        } else if (disableAt > 0) {
            mainButton.setText("Turning off at " + time(disableAt) + ". Keep it on instead");
        } else {
            mainButton.setText("Turn protection off (takes " + hours(lock.getCooldownMs()) + ")");
        }

        boolean unlocked = on && !locked;
        lockNowButton.setVisibility(unlocked ? View.VISIBLE : View.GONE);
        syncUnlockNotice(unlocked ? lock.getUnlockedUntil() : 0);

        long manualAt = lock.getManualUnlockAt();
        manualButton.setVisibility(on && locked && manualAt == 0 ? View.VISIBLE : View.GONE);
        manualNote.setVisibility(on && locked && manualAt > 0 ? View.VISIBLE : View.GONE);
        if (manualAt > 0) {
            manualNote.setText("Unlocking at " + time(manualAt) + " for 2 hours. If they really texted, "
                    + "it'll still be there.");
        }

        List<Object[]> drafts = prefs.getDrafts();
        draftsTitle.setText("Things you wrote instead of sending (" + drafts.size() + ")");
        StringBuilder b = new StringBuilder();
        for (Object[] d : drafts) {
            b.append(DateFormat.format("d MMM, h:mm a", new Date((Long) d[0]))).append("\n")
                    .append((String) d[1]).append("\n\n");
        }
        draftsBody.setText(b.length() == 0 ? "Nothing yet." : b.toString().trim());
        clearDrafts.setVisibility(drafts.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // ---- actions -------------------------------------------------------------

    private void onMainButton() {
        long now = System.currentTimeMillis();
        LockState lock = prefs.lock();
        if (!lock.isProtectionOn(now)) {
            saveSettingsIfAllowed();
            if (prefs.getKeywords().isEmpty()) {
                toast("Add at least one name, username or number first.");
                return;
            }
            if (!isAccessibilityOn() || !isNotificationAccessOn()) {
                toast("Turn on both permissions in step 1 first.");
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("Turn protection on?")
                    .setMessage("While it's on, you can't edit the list, and switching it off takes "
                            + hours(lock.getCooldownMs()) + ". That delay is the point: urges pass.")
                    .setPositiveButton("Turn on", (d, w) -> {
                        prefs.lock().turnOn(System.currentTimeMillis());
                        render();
                    })
                    .setNegativeButton("Not yet", null)
                    .show();
        } else if (lock.getDisableAt() > 0) {
            lock.cancelTurnOff();
            toast("Good call. It stays on.");
            render();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Start turning it off?")
                    .setMessage("It switches off in " + hours(lock.getCooldownMs())
                            + ". You can cancel any time before then.")
                    .setPositiveButton("Start timer", (d, w) -> {
                        prefs.lock().requestTurnOff(System.currentTimeMillis());
                        render();
                    })
                    .setNegativeButton("Keep it on", null)
                    .show();
        }
    }

    private void onManualUnlock() {
        new AlertDialog.Builder(this)
                .setTitle("Did they actually text you?")
                .setMessage("If a message from them came in while the app was open, the unlock can miss it. "
                        + "This unlocks after a 15 minute wait, for 2 hours.")
                .setPositiveButton("Yes, start the wait", (d, w) -> {
                    prefs.lock().requestManualUnlock(System.currentTimeMillis());
                    render();
                })
                .setNegativeButton("No", null)
                .show();
    }

    /**
     * Payment apps such as Paytm refuse to pay while any Accessibility app is on. Typing the
     * phrase switches Steady's Accessibility off; switching it back on is one tap in Settings.
     */
    private void onPauseToPay() {
        String phrase = prefs.getPausePhrase();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, dp(8), pad, 0);
        box.addView(text("Type this to pause:", 14, false));
        box.addView(text(phrase, 16, true));
        EditText typed = new EditText(this);
        // No suggestions or paste: the point is to type it yourself.
        typed.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        typed.setLongClickable(false);
        box.addView(typed);
        box.addView(text("After paying, tap the \"Steady is paused\" notification and switch it back on.",
                13, false));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Pause to pay")
                .setView(box)
                .setPositiveButton("Pause", (d, w) -> {
                    if (!PausePhrase.matches(phrase, typed.getText().toString())) return;
                    if (GuardService.pauseForPayment(this)) {
                        toast("Paused. Paytm will work now. Switch Steady back on after paying.");
                    } else {
                        toast("Steady's Accessibility is already off.");
                    }
                    render();
                })
                .setNegativeButton("Cancel", null)
                .show();
        Button pause = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        pause.setEnabled(false);
        typed.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                pause.setEnabled(PausePhrase.matches(phrase, e.toString()));
            }
        });
    }

    /** Ends the unlock now, after you've replied. Only a new message from them reopens it. */
    private void onLockNow() {
        new AlertDialog.Builder(this)
                .setTitle("Lock now?")
                .setMessage("Their chat, profile and search lock again, and their message "
                        + "notifications are cleared. It opens again when they send a new message.")
                .setPositiveButton("Lock now", (d, w) -> {
                    if (Relock.now(this)) toast("Locked.");
                    render();
                })
                .setNegativeButton("Not yet", null)
                .show();
    }

    /** Keeps the notification's "Lock now" button in step with the screen, posting only on change. */
    private void syncUnlockNotice(long until) {
        if (until == noticeUntil) return;
        if (until > 0) UnlockNotice.show(this, until);
        else UnlockNotice.clear(this);
        noticeUntil = until;
    }

    /** Android 13+ needs permission for the "switch it back on" reminder. */
    private void askForNotifications() {
        String perm = "android.permission.POST_NOTIFICATIONS";
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{perm}, 1);
        }
    }

    private void saveSettingsIfAllowed() {
        long now = System.currentTimeMillis();
        LockState lock = prefs.lock();
        if (lock.isProtectionOn(now)) return;
        prefs.setKeywordsText(keywords.getText().toString());
        prefs.setPausePhrase(pausePhrase.getText().toString());
        lock.setUnlockWindowMs(now, chosen(unlockGroup, UNLOCK_CHOICES_H));
        lock.setCooldownMs(now, chosen(cooldownGroup, COOLDOWN_CHOICES_H));
    }

    // ---- permission checks ---------------------------------------------------

    private boolean isAccessibilityOn() {
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return containsComponent(enabled, new ComponentName(this, GuardService.class));
    }

    private boolean isNotificationAccessOn() {
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return containsComponent(enabled, new ComponentName(this, MessageListener.class));
    }

    private static boolean containsComponent(String list, ComponentName cn) {
        if (list == null) return false;
        for (String s : list.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s);
            if (cn.equals(c)) return true;
        }
        return false;
    }

    // ---- UI building ---------------------------------------------------------

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);
        applyInsets(scroll);

        TextView title = text(getString(R.string.app_name), 28, true);
        col.addView(title);
        col.addView(text("Keeps you out of their chat, profile and search on WhatsApp and Instagram "
                + "until they text you first. Nothing is blocked on their side, and nothing leaves your phone.", 15, false));

        status = text("", 20, true);
        statusDetail = text("", 15, false);
        col.addView(space(16));
        col.addView(status);
        col.addView(statusDetail);

        col.addView(heading("1. Permissions"));
        col.addView(text("Accessibility lets it see when their chat or profile is on screen. "
                + "Notification access lets it notice when they text you. If Accessibility is greyed out "
                + "(\"Restricted setting\"), tap the third button, then the three dots at the top right "
                + "and \"Allow restricted settings\", and try again.", 14, false));
        a11yState = text("", 14, true);
        notifState = text("", 14, true);
        col.addView(row("Accessibility", a11yState, "Open", v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        col.addView(row("Notification access", notifState, "Open", v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        col.addView(button("App info (for restricted settings)", v ->
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))));

        col.addView(heading("2. Who"));
        col.addView(text("One per line. Add every way they show up: their name as WhatsApp shows it, "
                + "their WhatsApp number (with country code), their Instagram username, and their Instagram "
                + "display name.", 14, false));
        keywords = new EditText(this);
        keywords.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keywords.setMinLines(4);
        keywords.setGravity(Gravity.TOP | Gravity.START);
        keywords.setHint("Their name\n+91 98xxx xxxxx\ntheir.username");
        col.addView(keywords);

        col.addView(heading("3. Rules"));
        col.addView(text("After they text you, unlock for:", 14, false));
        unlockGroup = choices(UNLOCK_CHOICES_H);
        col.addView(unlockGroup);
        col.addView(text("Switching protection off takes:", 14, false));
        cooldownGroup = choices(COOLDOWN_CHOICES_H);
        col.addView(cooldownGroup);
        col.addView(text("To pause for a payment, type:", 14, false));
        pausePhrase = new EditText(this);
        pausePhrase.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        col.addView(pausePhrase);

        col.addView(space(16));
        mainButton = button("", v -> onMainButton());
        col.addView(mainButton);
        lockNowButton = button("Lock now (done replying)", v -> onLockNow());
        col.addView(lockNowButton);
        pauseButton = button("Pause to pay (Paytm and other UPI apps)", v -> onPauseToPay());
        col.addView(pauseButton);
        manualButton = button("They texted me, but it's still locked", v -> onManualUnlock());
        col.addView(manualButton);
        manualNote = text("", 14, false);
        col.addView(manualNote);

        draftsTitle = heading("");
        col.addView(draftsTitle);
        draftsBody = text("", 14, false);
        draftsBody.setTextIsSelectable(true);
        col.addView(draftsBody);
        clearDrafts = button("Clear these", v -> new AlertDialog.Builder(this)
                .setMessage("Delete everything you wrote here?")
                .setPositiveButton("Delete", (d, w) -> {
                    prefs.clearDrafts();
                    render();
                })
                .setNegativeButton("Keep", null)
                .show());
        col.addView(clearDrafts);
        return scroll;
    }

    private RadioGroup choices(long[] hoursList) {
        RadioGroup g = new RadioGroup(this);
        g.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < hoursList.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setId(View.generateViewId());
            b.setText(hoursList[i] + "h");
            b.setTag(hoursList[i]);
            b.setPadding(0, 0, dp(16), 0);
            g.addView(b);
        }
        return g;
    }

    private static void selectChoice(RadioGroup g, long[] hoursList, long ms) {
        long h = ms / LockState.HOUR;
        int best = 0;
        for (int i = 0; i < hoursList.length; i++) {
            if (hoursList[i] == h) best = i;
        }
        ((RadioButton) g.getChildAt(best)).setChecked(true);
    }

    private static long chosen(RadioGroup g, long[] hoursList) {
        int id = g.getCheckedRadioButtonId();
        View v = id == View.NO_ID ? null : g.findViewById(id);
        long h = v == null ? hoursList[1] : (Long) v.getTag();
        return h * LockState.HOUR;
    }

    private static void setGroupEnabled(RadioGroup g, boolean enabled) {
        for (int i = 0; i < g.getChildCount(); i++) g.getChildAt(i).setEnabled(enabled);
    }

    private LinearLayout row(String label, TextView state, String action, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(label, 15, false);
        r.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        state.setPadding(dp(8), 0, dp(8), 0);
        r.addView(state);
        r.addView(button(action, l));
        return r;
    }

    private TextView heading(String s) {
        TextView t = text(s, 18, true);
        t.setPadding(0, dp(24), 0, dp(4));
        return t;
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(2), 0, dp(2));
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        return b;
    }

    private View space(int dpHeight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(dpHeight)));
        return v;
    }

    /** Android 15+ draws apps edge to edge, so keep content clear of the status and nav bars. */
    private void applyInsets(View v) {
        v.setOnApplyWindowInsetsListener((view, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
                top = i.top; bottom = i.bottom; left = i.left; right = i.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            view.setPadding(left, top, right, bottom);
            return insets;
        });
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private String time(long ms) {
        return DateFormat.getTimeFormat(this).format(new Date(ms));
    }

    private static String hours(long ms) {
        long h = ms / LockState.HOUR;
        return h == 1 ? "1 hour" : h + " hours";
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
