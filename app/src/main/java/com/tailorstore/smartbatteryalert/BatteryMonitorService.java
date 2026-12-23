package com.tailorstore.smartbatteryalert;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class BatteryMonitorService extends Service {
    private static final String CHANNEL="battery_alerts";
    private static final int NOTIFY_ID=701;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WindowManager window;
    private View overlayView;
    private boolean wasCharging=false;
    // Re-check frequently during the first two minutes after boot/service restart.
    private long bootWarmupUntil;

    private final Runnable poll=new Runnable(){
        public void run(){
            boolean batteryReady = checkBattery();
            long delay;
            if (!batteryReady) delay = 3_000;
            else if (SystemClock.elapsedRealtime() < bootWarmupUntil) delay = 5_000;
            else delay = 60_000;
            handler.postDelayed(this, delay);
        }
    };

    @Override public void onCreate(){
        super.onCreate();
        createChannel();
        startForeground(NOTIFY_ID, notification("Battery monitoring is active"));
        window=(WindowManager)getSystemService(WINDOW_SERVICE);
        Intent sticky = registerReceiver(batteryEvents,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        wasCharging = isCharging(sticky);
        bootWarmupUntil = SystemClock.elapsedRealtime() + 120_000;
        checkBattery();
        handler.postDelayed(poll,3_000);
    }

    private final BroadcastReceiver batteryEvents=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){ checkBattery(); }
    };

    private boolean isCharging(Intent i) {
        if (i == null) return false;
        int status=i.getIntExtra("status",-1);
        return status==2 || status==5;
    }
    private void createChannel(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel ch=new NotificationChannel(CHANNEL,"Battery alerts",NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Low, critical and full battery warnings");
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }
    private Notification notification(String text){
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_lock_idle_charging).setContentTitle("Smart Battery Alert").setContentText(text).setOngoing(true).build();
    }
    private void notifyAlert(String title,String msg,int id,int tone){
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_lock_idle_charging).setContentTitle(title).setContentText(msg)
            .setStyle(new Notification.BigTextStyle().bigText(msg)).setAutoCancel(true);
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(id,b.build());
        playTone(tone);
        showOverlay(title,msg);
    }
    private void playTone(int tone) {
        android.content.SharedPreferences p=getSharedPreferences("settings",0);
        if(!p.getBoolean("sound",true)) return;
        int volume=p.getInt("volume",80);
        if(volume<=0)return;
        try {
            ToneGenerator generator=new ToneGenerator(AudioManager.STREAM_NOTIFICATION,volume);
            generator.startTone(tone,650);
            handler.postDelayed(generator::release,900);
        } catch(Exception ignored) {}
    }

    private void showOverlay(String title,String msg){
        if(!getSharedPreferences("settings",0).getBoolean("overlay",false) ||
            (Build.VERSION.SDK_INT>=23 && !Settings.canDrawOverlays(this)) || window==null)return;
        try {
            dismissOverlay();
            LinearLayout box=new LinearLayout(this); box.setOrientation(1); box.setPadding(28,24,28,24);
            box.setBackgroundColor(0xff263238);
            TextView t=new TextView(this);t.setText(title);t.setTextColor(0xffffffff);t.setTextSize(20);box.addView(t);
            TextView m=new TextView(this);m.setText(msg);m.setTextColor(0xffffffff);m.setTextSize(16);box.addView(m);
            Button close=new Button(this);close.setText("Dismiss");box.addView(close);
            close.setOnClickListener(v->dismissOverlay());
            int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
            WindowManager.LayoutParams lp=new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.TOP;
            overlayView=box;window.addView(box,lp);
            handler.postDelayed(()->dismissOverlay(),15_000);
        } catch(Exception ignored){}
    }
    private void dismissOverlay(){
        if(overlayView!=null && window!=null){try{window.removeView(overlayView);}catch(Exception ignored){} overlayView=null;}
    }

    private boolean checkBattery(){
        Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(i==null)return false;
        int raw=i.getIntExtra("level",-1),scale=i.getIntExtra("scale",100);
        int level=scale>0?raw*100/scale:raw;
        boolean charging=isCharging(i);
        android.content.SharedPreferences p=getSharedPreferences("settings",0);
        int low=p.getInt("low",20), critical=p.getInt("critical",10), full=p.getInt("full",100);

        // A newly connected charger begins a fresh alert cycle.
        if(charging && !wasCharging){
            p.edit().putBoolean("low_sent",false).putBoolean("critical_sent",false).putBoolean("full_sent",false).apply();
        }

        if(p.getBoolean("alerts",true) && level>=0){
            if(!charging && level<=critical && !p.getBoolean("critical_sent",false)){
                notifyAlert("Critical battery ("+level+"%)","Critical battery level. Please connect the charger.",
                    703,ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD);
                p.edit().putBoolean("critical_sent",true).putBoolean("low_sent",true).apply();
            } else if(!charging && level<=low && !p.getBoolean("low_sent",false)){
                notifyAlert("Low battery ("+level+"%)","Battery is low. Please connect the charger.",
                    702,ToneGenerator.TONE_PROP_BEEP);
                p.edit().putBoolean("low_sent",true).apply();
            }
            if(charging && level>=full && !p.getBoolean("full_sent",false)){
                notifyAlert("Battery Fully Charged!","Battery Fully Charged! Please Disconnect Charger.",
                    704,ToneGenerator.TONE_PROP_ACK);
                p.edit().putBoolean("full_sent",true).apply();
            }
        }
        wasCharging=charging;
        startForeground(NOTIFY_ID,notification("Battery "+level+"% · "+(charging?"Charging":"On battery")));
        return true;
    }

    @Override public int onStartCommand(Intent i,int flags,int startId){ return START_STICKY; }
    @Override public void onDestroy(){handler.removeCallbacks(poll);try{unregisterReceiver(batteryEvents);}catch(Exception ignored){} dismissOverlay();super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
