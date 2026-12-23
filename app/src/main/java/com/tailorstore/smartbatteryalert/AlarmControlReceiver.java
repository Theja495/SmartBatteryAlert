package com.tailorstore.smartbatteryalert;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class AlarmControlReceiver extends BroadcastReceiver {
    public static final String ACTION_DISMISS_ALARM = "com.tailorstore.smartbatteryalert.DISMISS_ALARM";

    @Override public void onReceive(Context context, Intent intent) {
        Intent service = new Intent(context, BatteryMonitorService.class);
        service.setAction(ACTION_DISMISS_ALARM);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service);
        else context.startService(service);
    }
}