package com.holdon.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.text.format.DateFormat;

import java.util.Date;

/**
 * While it's unlocked, a quiet notification with a "Lock now" button, so you can lock it
 * again straight from WhatsApp or Instagram. It removes itself when the window ends.
 */
final class UnlockNotice {

    private static final String CHANNEL = "unlocked";
    private static final int ID = 2;

    private UnlockNotice() {}

    static void show(Context c, long until) {
        long left = until - System.currentTimeMillis();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || left <= 0) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Unlocked",
                NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Shows a Lock now button while it's unlocked.");
        nm.createNotificationChannel(ch);

        PendingIntent lockNow = PendingIntent.getBroadcast(c, 0,
                new Intent(c, RelockReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent openApp = PendingIntent.getActivity(c, 1,
                new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String at = DateFormat.getTimeFormat(c).format(new Date(until));
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("Unlocked until " + at)
                .setContentText("Done talking? Lock now hides them again.")
                .setContentIntent(openApp)
                .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon) null, "Lock now", lockNow).build())
                .setTimeoutAfter(left)
                .setOnlyAlertOnce(true)
                .build();
        try {
            nm.notify(ID, n);
        } catch (SecurityException ignored) {
            // Notifications not allowed. The button in the app still works.
        }
    }

    static void clear(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID);
    }
}
