package com.holdon.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/** The "Steady is paused" notification that stays up until it's switched back on. */
final class PauseNotice {

    private static final String CHANNEL = "paused";
    private static final int ID = 1;

    private PauseNotice() {}

    static void show(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Paused for payment",
                NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("Reminds you to switch Steady back on after paying.");
        nm.createNotificationChannel(ch);

        Intent open = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
                .setContentTitle("Steady is paused")
                .setContentText("Paid? Tap here and switch Steady back on.")
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
        try {
            nm.notify(ID, n);
        } catch (SecurityException ignored) {
            // Notifications not allowed. The app's own screen still says it's paused.
        }
    }

    static void clear(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID);
    }
}
