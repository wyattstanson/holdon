package com.holdon.app.core;

/**
 * The rules, in one place:
 *  - Protection on + they haven't messaged recently  = locked.
 *  - A message from them unlocks for {@code unlockWindowMs}; every new message extends it.
 *  - "They texted but it didn't unlock" starts a 15 minute wait, then unlocks for 2 hours.
 *  - Turning protection off takes {@code cooldownMs}, so a 3am urge can't just switch it off.
 *  - "Lock now" ends an unlock straight away. Only a message sent after that reopens it.
 *  - Settings can only change while protection is off.
 */
public final class LockState {

    public interface Store {
        long getLong(String key, long def);
        void putLong(String key, long value);
        boolean getBoolean(String key, boolean def);
        void putBoolean(String key, boolean value);
    }

    public static final long MINUTE = 60_000L;
    public static final long HOUR = 60 * MINUTE;
    public static final long MANUAL_WAIT_MS = 15 * MINUTE;
    public static final long MANUAL_WINDOW_MS = 2 * HOUR;
    public static final long DEFAULT_UNLOCK_WINDOW_MS = 12 * HOUR;
    public static final long DEFAULT_COOLDOWN_MS = 6 * HOUR;

    static final String K_ON = "protection_on";
    static final String K_UNLOCKED_UNTIL = "unlocked_until";
    static final String K_DISABLE_AT = "disable_at";
    static final String K_MANUAL_AT = "manual_unlock_at";
    static final String K_WINDOW = "unlock_window_ms";
    static final String K_COOLDOWN = "cooldown_ms";
    static final String K_RELOCKED_AT = "relocked_at";

    private final Store store;

    public LockState(Store store) {
        this.store = store;
    }

    /** Applies any timer that has run out. Safe to call as often as you like. */
    public synchronized void refresh(long now) {
        long disableAt = store.getLong(K_DISABLE_AT, 0);
        if (disableAt > 0 && now >= disableAt) {
            store.putBoolean(K_ON, false);
            store.putLong(K_DISABLE_AT, 0);
            store.putLong(K_MANUAL_AT, 0);
        }
        long manualAt = store.getLong(K_MANUAL_AT, 0);
        if (manualAt > 0 && now >= manualAt) {
            long until = Math.max(store.getLong(K_UNLOCKED_UNTIL, 0), manualAt + MANUAL_WINDOW_MS);
            store.putLong(K_UNLOCKED_UNTIL, until);
            store.putLong(K_MANUAL_AT, 0);
        }
    }

    public synchronized boolean isProtectionOn(long now) {
        refresh(now);
        return store.getBoolean(K_ON, false);
    }

    public synchronized boolean isLocked(long now) {
        refresh(now);
        return store.getBoolean(K_ON, false) && now >= store.getLong(K_UNLOCKED_UNTIL, 0);
    }

    public synchronized void turnOn(long now) {
        refresh(now);
        store.putBoolean(K_ON, true);
        store.putLong(K_DISABLE_AT, 0);
    }

    /** Starts the cooldown. Calling again while it's running does not restart it. */
    public synchronized void requestTurnOff(long now) {
        refresh(now);
        if (!store.getBoolean(K_ON, false)) return;
        if (store.getLong(K_DISABLE_AT, 0) == 0) {
            store.putLong(K_DISABLE_AT, now + getCooldownMs());
        }
    }

    public synchronized void cancelTurnOff() {
        store.putLong(K_DISABLE_AT, 0);
    }

    public synchronized void onMessageFromThem(long now) {
        onMessageFromThem(now, 0);
    }

    /**
     * @param sentAt when the message was sent, or 0 if unknown. Messaging apps re-post old
     *               notifications; one sent before the last "Lock now" doesn't reopen anything.
     * @return true if this unlocked or extended the window
     */
    public synchronized boolean onMessageFromThem(long now, long sentAt) {
        refresh(now);
        if (sentAt > 0 && sentAt <= store.getLong(K_RELOCKED_AT, 0)) return false;
        long until = Math.max(store.getLong(K_UNLOCKED_UNTIL, 0), now + getUnlockWindowMs());
        store.putLong(K_UNLOCKED_UNTIL, until);
        store.putLong(K_MANUAL_AT, 0);
        return true;
    }

    /**
     * Ends the unlock now, after you've replied, and drops any pending manual unlock.
     * Making it stricter is always allowed, so this needs no cooldown.
     *
     * @return false if protection is off, since there's nothing to lock
     */
    public synchronized boolean relockNow(long now) {
        refresh(now);
        if (!store.getBoolean(K_ON, false)) return false;
        store.putLong(K_UNLOCKED_UNTIL, 0);
        store.putLong(K_MANUAL_AT, 0);
        store.putLong(K_RELOCKED_AT, now);
        return true;
    }

    public synchronized void requestManualUnlock(long now) {
        refresh(now);
        if (!isLocked(now)) return;
        if (store.getLong(K_MANUAL_AT, 0) == 0) {
            store.putLong(K_MANUAL_AT, now + MANUAL_WAIT_MS);
        }
    }

    /** Settings are frozen while protection is on. Returns false if the change was refused. */
    public synchronized boolean setUnlockWindowMs(long now, long ms) {
        if (isProtectionOn(now) || ms <= 0) return false;
        store.putLong(K_WINDOW, ms);
        return true;
    }

    public synchronized boolean setCooldownMs(long now, long ms) {
        if (isProtectionOn(now) || ms <= 0) return false;
        store.putLong(K_COOLDOWN, ms);
        return true;
    }

    public synchronized long getUnlockWindowMs() {
        return store.getLong(K_WINDOW, DEFAULT_UNLOCK_WINDOW_MS);
    }

    public synchronized long getCooldownMs() {
        return store.getLong(K_COOLDOWN, DEFAULT_COOLDOWN_MS);
    }

    public synchronized long getUnlockedUntil() {
        return store.getLong(K_UNLOCKED_UNTIL, 0);
    }

    public synchronized long getDisableAt() {
        return store.getLong(K_DISABLE_AT, 0);
    }

    public synchronized long getManualUnlockAt() {
        return store.getLong(K_MANUAL_AT, 0);
    }
}
