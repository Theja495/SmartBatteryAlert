package com.tailorstore.smartbatteryalert;

import android.content.*;
import android.os.Build;

public class BatteryEventsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Intent service=new Intent(context,BatteryMonitorService.class);
        if(Build.VERSION.SDK_INT>=26) context.startForegroundService(service); else context.startService(service);
    }
}
