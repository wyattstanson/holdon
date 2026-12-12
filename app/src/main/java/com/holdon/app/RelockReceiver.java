package com.holdon.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The notification's "Lock now" button. Not exported: only Steady's own notification can send it. */
public class RelockReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Relock.now(context);
    }
}
