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
    public static final String ACTION_TEST_ALERT="com.tailorstore.smartbatteryalert.TEST_ALERT";
    public static final String ACTION_RESET_ALERTS="com.tailorstore.smartbatteryalert.RESET_ALERTS";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private WindowManager window;
    private View overlayView;
    private ToneGenerator alarmTone;
    private boolean alarmRunning=false;
    private int activeAlertId=0;
    private boolean wasCharging=false;
    private long bootWarmupUntil;

    private final Runnable alarmLoop=new Runnable(){
        @Override public void run(){
            if(!alarmRunning || alarmTone==null)return;
            try { alarmTone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1300); }
            catch(Exception ignored){}
            handler.postDelayed(this,1700);
        }
    };

    private final Runnable poll=new Runnable(){
        public void run(){
            boolean batteryReady=checkBattery();
            long delay;
            if(!batteryReady)delay=3_000;
            else if(SystemClock.elapsedRealtime()<bootWarmupUntil)delay=5_000;
            else delay=60_000;
            handler.postDelayed(this,delay);
        }
    };

    @Override public void onCreate(){
        super.onCreate();
        createChannel();
        startForeground(NOTIFY_ID,notification("Battery monitoring is active"));
        window=(WindowManager)getSystemService(WINDOW_SERVICE);
        Intent sticky=registerReceiver(batteryEvents,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        wasCharging=isCharging(sticky);
        bootWarmupUntil=SystemClock.elapsedRealtime()+120_000;
        checkBattery();
        handler.postDelayed(poll,3_000);
    }

    private final BroadcastReceiver batteryEvents=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){checkBattery();}
    };

    private boolean isCharging(Intent i){
        if(i==null)return false;
        int status=i.getIntExtra("status",-1);
        return status==2||status==5;
    }

    private void createChannel(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel ch=new NotificationChannel(CHANNEL,"Battery alerts",NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Low, critical and full battery warnings");
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
    }

    private Notification.Builder notificationBuilder(String text){
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Smart Battery Alert").setContentText(text);
    }

    private Notification notification(String text){
        return notificationBuilder(text).setOngoing(true).build();
    }

    private void notifyAlert(String title,String msg,int id){
        activeAlertId=id;
        startAlarm();
        showOverlay(title,msg);

        Intent dismiss=new Intent(this,AlarmControlReceiver.class);
        dismiss.setAction(AlarmControlReceiver.ACTION_DISMISS_ALARM);
        PendingIntent dismissPending=PendingIntent.getBroadcast(this, id, dismiss,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));

        Notification n=notificationBuilder(title+" — "+msg)
            .setStyle(new Notification.BigTextStyle().bigText(msg))
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,"Dismiss alarm",dismissPending)
            .build();
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(id,n);
    }

    private void startAlarm(){
        if(alarmRunning)return;
        int volume=getSharedPreferences("settings",0).getInt("volume",80);
        if(!getSharedPreferences("settings",0).getBoolean("sound",true)||volume<=0)return;
        try{
            alarmTone=new ToneGenerator(AudioManager.STREAM_ALARM,volume);
            alarmRunning=true;
            alarmLoop.run();
        }catch(Exception e){stopAlarm();}
    }

    private void stopAlarm(){
        alarmRunning=false;
        handler.removeCallbacks(alarmLoop);
        if(alarmTone!=null){
            try{alarmTone.stopTone();alarmTone.release();}catch(Exception ignored){}
            alarmTone=null;
        }
    }

    private void showOverlay(String title,String msg){
        if(!getSharedPreferences("settings",0).getBoolean("overlay",false) ||
            (Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)) || window==null)return;
        try{
            dismissOverlay();
            FrameLayout backdrop=new FrameLayout(this);
            backdrop.setBackgroundColor(0xdd000000);

            LinearLayout panel=new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setGravity(Gravity.CENTER_HORIZONTAL);
            int density=(int)getResources().getDisplayMetrics().density;
            panel.setPadding(20*density,20*density,20*density,20*density);
            panel.setBackgroundColor(0xff183b2b);

            TextView heading=new TextView(this);
            heading.setText(title);
            heading.setTextColor(0xffffffff);
            heading.setTextSize(27);
            heading.setGravity(Gravity.CENTER);
            panel.addView(heading,new LinearLayout.LayoutParams(-1,-2));

            TextView message=new TextView(this);
            message.setText(msg);
            message.setTextColor(0xffffffff);
            message.setTextSize(21);
            message.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams messageParams=new LinearLayout.LayoutParams(-1,0,1);
            messageParams.topMargin=24;
            messageParams.bottomMargin=24;
            panel.addView(message,messageParams);

            TextView ringing=new TextView(this);
            ringing.setText("ALARM RINGING — DISMISS TO STOP");
            ringing.setTextColor(0xffffe082);
            ringing.setTextSize(15);
            ringing.setGravity(Gravity.CENTER);
            panel.addView(ringing,new LinearLayout.LayoutParams(-1,-2));

            Button close=new Button(this);
            close.setText("DISMISS ALARM");
            close.setTextSize(19);
            LinearLayout.LayoutParams buttonParams=new LinearLayout.LayoutParams(-1,64*density);
            buttonParams.topMargin=12*density;
            close.setMinHeight(56*density);
            close.setAllCaps(true);
            panel.addView(close,buttonParams);
            close.setOnClickListener(v->dismissCurrentAlert());

            FrameLayout.LayoutParams panelParams=new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                (int)(getResources().getDisplayMetrics().heightPixels*0.82f),
                Gravity.CENTER);
            int margin=12*density;
            // Reserve space for Android's bottom navigation area.
            panelParams.setMargins(margin,margin,margin,margin+48*density);
            backdrop.addView(panel,panelParams);

            int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
            int flags=WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED;
            WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-1,-1,type,flags,PixelFormat.TRANSLUCENT);
            lp.gravity=Gravity.CENTER;
            overlayView=backdrop;
            window.addView(backdrop,lp);
        }catch(Exception ignored){}
    }

    private void dismissOverlay(){
        if(overlayView!=null&&window!=null){
            try{window.removeView(overlayView);}catch(Exception ignored){}
            overlayView=null;
        }
    }

    private void dismissCurrentAlert(){
        stopAlarm();
        dismissOverlay();
        if(activeAlertId!=0){
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(activeAlertId);
            activeAlertId=0;
        }
    }

    private boolean checkBattery(){
        Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(i==null)return false;
        int raw=i.getIntExtra("level",-1),scale=i.getIntExtra("scale",100);
        int level=scale>0?raw*100/scale:raw;
        boolean charging=isCharging(i);
        android.content.SharedPreferences p=getSharedPreferences("settings",0);
        int low=p.getInt("low",20),critical=p.getInt("critical",10),full=p.getInt("full",100);

        // Re-arm low/critical alerts whenever the charger is connected.
        if(charging&&!wasCharging){
            p.edit().putBoolean("low_sent",false).putBoolean("critical_sent",false).putBoolean("full_sent",false).apply();
        }
        // On unplug, evaluate the current level as a fresh on-battery condition.
        // This guarantees an immediate low alert when unplugged at/below the low threshold.
        if(!charging&&wasCharging){
            p.edit().putBoolean("low_sent",false).putBoolean("critical_sent",false).apply();
        }

        if(p.getBoolean("alerts",true)&&level>=0){
            if(!charging&&level<=critical&&!p.getBoolean("critical_sent",false)){
                notifyAlert("Critical battery ("+level+"%)","Critical battery level. Please connect the charger.",703);
                p.edit().putBoolean("critical_sent",true).putBoolean("low_sent",true).apply();
            }else if(!charging&&level<=low&&!p.getBoolean("low_sent",false)){
                notifyAlert("Low battery ("+level+"%)","Battery is low. Please connect the charger.",702);
                p.edit().putBoolean("low_sent",true).apply();
            }
            if(charging&&level>=full&&!p.getBoolean("full_sent",false)){
                notifyAlert("Battery Fully Charged!","Battery Fully Charged! Please Disconnect Charger.",704);
                p.edit().putBoolean("full_sent",true).apply();
            }
        }
        wasCharging=charging;
        startForeground(NOTIFY_ID,notification("Battery "+level+"% · "+(charging?"Charging":"On battery")));
        return true;
    }

    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i!=null){
            if(AlarmControlReceiver.ACTION_DISMISS_ALARM.equals(i.getAction())) dismissCurrentAlert();
            else if(ACTION_TEST_ALERT.equals(i.getAction())) notifyAlert("Test Alert","Smart Battery Alert test notification. Press Dismiss alarm to stop.",705);
            else if(ACTION_RESET_ALERTS.equals(i.getAction())){
                getSharedPreferences("settings",0).edit()
                    .putBoolean("low_sent",false).putBoolean("critical_sent",false).putBoolean("full_sent",false).apply();
                checkBattery();
            }
        }
        return START_STICKY;
    }

    @Override public void onDestroy(){
        handler.removeCallbacks(poll);
        stopAlarm();
        try{unregisterReceiver(batteryEvents);}catch(Exception ignored){}
        dismissOverlay();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i){return null;}
}