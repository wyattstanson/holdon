package com.holdon.app;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import com.holdon.app.core.Matcher;

/**
 * Unlocks when a WhatsApp or Instagram notification comes from the person.
 * Only looks at notifications from those apps; reads them in memory and stores nothing
 * except the unlock time.
 */
public class MessageListener extends NotificationListenerService {

    /** The connected listener, so "Lock now" can clear their notifications. Null when off. */
    private static volatile MessageListener connected;

    @Override
    public void onListenerConnected() {
        connected = this;
    }

    @Override
    public void onListenerDisconnected() {
        if (connected == this) connected = null;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        Prefs prefs = new Prefs(this);
        Matcher m = new Matcher(prefs.getKeywords());
        if (m.isEmpty() || !isFromThem(sbn, m)) return;
        long now = System.currentTimeMillis();
        // A re-post of a message sent before the last "Lock now" doesn't reopen anything.
        if (!prefs.lock().onMessageFromThem(now, sbn.getNotification().when)) return;
        prefs.setLastUnlockSource(Apps.isInstagram(sbn.getPackageName()) ? "Instagram" : "WhatsApp");
        UnlockNotice.show(this, prefs.lock().getUnlockedUntil());
    }

    /** Removes their message notifications, so nothing of theirs is left in the shade. */
    static void clearTheirNotifications() {
        MessageListener l = connected;
        if (l == null) return;
        Matcher m = new Matcher(new Prefs(l).getKeywords());
        if (m.isEmpty()) return;
        StatusBarNotification[] active;
        try {
            active = l.getActiveNotifications();
        } catch (RuntimeException e) {
            return;
        }
        if (active == null) return;
        for (StatusBarNotification sbn : active) {
            if (isFromThem(sbn, m)) l.cancelNotification(sbn.getKey());
        }
    }

    private static boolean isFromThem(StatusBarNotification sbn, Matcher m) {
        if (sbn == null) return false;
        String pkg = sbn.getPackageName();
        if (!Apps.MESSAGING.contains(pkg)) return false;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return false;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return false;
        Bundle x = n.extras;
        return m.matchesNotification(
                str(x.getCharSequence(Notification.EXTRA_TITLE)),
                str(x.getCharSequence(Notification.EXTRA_TEXT)),
                str(x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)),
                x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false),
                Apps.isInstagram(pkg));
    }

    private static String str(CharSequence cs) {
        return cs == null ? null : cs.toString();
    }
}
