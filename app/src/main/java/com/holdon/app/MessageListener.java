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

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        if (!Apps.MESSAGING.contains(pkg)) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        Bundle x = n.extras;
        String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(x.getCharSequence(Notification.EXTRA_TEXT));
        String conversation = str(x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        boolean group = x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false);

        Prefs prefs = new Prefs(this);
        Matcher m = new Matcher(prefs.getKeywords());
        if (m.isEmpty()) return;
        if (m.matchesNotification(title, text, conversation, group, Apps.isInstagram(pkg))) {
            prefs.lock().onMessageFromThem(System.currentTimeMillis());
            prefs.setLastUnlockSource(Apps.isInstagram(pkg) ? "Instagram" : "WhatsApp");
        }
    }

    private static String str(CharSequence cs) {
        return cs == null ? null : cs.toString();
    }
}
