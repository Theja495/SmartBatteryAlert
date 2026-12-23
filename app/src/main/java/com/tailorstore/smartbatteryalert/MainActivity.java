package com.tailorstore.smartbatteryalert;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity {
    private TextView level, state, temp, health, source;
    private EditText low, critical, full;
    private CheckBox overlay;
    private final BroadcastReceiver updates = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        buildUi();
        startService(new Intent(this, BatteryMonitorService.class));
        registerReceiver(updates, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        refresh();
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setPadding(24,24,24,24);
        scroll.addView(root);
        TextView title = new TextView(this); title.setText("Smart Battery Alert"); title.setTextSize(26); root.addView(title);
        level = addText(root, "Battery: --%", 32);
        state = addText(root, "Status: --", 18);
        temp = addText(root, "Temperature: --", 16);
        health = addText(root, "Health: --", 16);
        source = addText(root, "Power source: --", 16);
        addText(root, "Alert thresholds (%)", 20);
        low = addEdit(root, "Low battery", "20");
        critical = addEdit(root, "Critical battery", "10");
        full = addEdit(root, "Full battery", "100");
        overlay = new CheckBox(this); overlay.setText("Show popup over other apps"); root.addView(overlay);
        Button save = new Button(this); save.setText("Save settings"); root.addView(save);
        save.setOnClickListener(v -> {
            getSharedPreferences("settings",0).edit()
                .putInt("low", number(low,20)).putInt("critical",number(critical,10))
                .putInt("full",number(full,100)).putBoolean("overlay",overlay.isChecked()).apply();
            Toast.makeText(this,"Settings saved",Toast.LENGTH_SHORT).show();
            if (overlay.isChecked() && !Settings.canDrawOverlays(this)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:"+getPackageName())));
            }
        });
        android.content.SharedPreferences p=getSharedPreferences("settings",0);
        low.setText(String.valueOf(p.getInt("low",20)));
        critical.setText(String.valueOf(p.getInt("critical",10)));
        full.setText(String.valueOf(p.getInt("full",100)));
        overlay.setChecked(p.getBoolean("overlay",false));
        setContentView(scroll);
    }

    private TextView addText(LinearLayout p,String s,int size) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setPadding(0,12,0,12); p.addView(t); return t;
    }
    private EditText addEdit(LinearLayout p,String hint,String value) {
        EditText e=new EditText(this); e.setSingleLine(true); e.setHint(hint); e.setInputType(2); e.setText(value); p.addView(e); return e;
    }
    private int number(EditText e,int fallback) { try { int n=Integer.parseInt(e.getText().toString()); return Math.max(1,Math.min(100,n)); } catch(Exception ex){ return fallback; } }

    private void refresh() {
        Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(i==null)return;
        int raw=i.getIntExtra("level",-1), scale=i.getIntExtra("scale",100);
        int pct=scale>0?raw*100/scale:raw;
        level.setText("Battery: "+pct+"%");
        int status=i.getIntExtra("status",-1);
        state.setText("Status: "+(status==2||status==5?"Charging":status==3?"Discharging":status==4?"Not charging":"Unknown"));
        temp.setText("Temperature: "+(i.getIntExtra("temperature",-1)/10.0f)+" °C");
        int h=i.getIntExtra("health",-1);
        health.setText("Health: "+(h==2?"Good":h==3?"Overheat":h==4?"Dead":h==5?"Over voltage":"Unknown"));
        int plug=i.getIntExtra("plugged",0);
        source.setText("Power source: "+(plug==1?"AC":plug==2?"USB":plug==4?"Wireless":"Battery"));
    }
    @Override protected void onDestroy(){ try{unregisterReceiver(updates);}catch(Exception ignored){} super.onDestroy(); }
}
