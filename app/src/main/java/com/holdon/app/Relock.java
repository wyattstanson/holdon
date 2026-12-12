package com.holdon.app;

import android.content.Context;

/** "Lock now": the same steps whether it comes from the app's button or the notification. */
final class Relock {

    private Relock() {}

    /** @return false if protection is off, so there was nothing to lock */
    static boolean now(Context c) {
        boolean locked = new Prefs(c).lock().relockNow(System.currentTimeMillis());
        UnlockNotice.clear(c);
        if (!locked) return false;
        MessageListener.clearTheirNotifications();
        GuardService.rescan();
        return true;
    }
}
