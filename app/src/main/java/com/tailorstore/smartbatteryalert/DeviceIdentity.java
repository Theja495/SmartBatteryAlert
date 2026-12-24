package com.tailorstore.smartbatteryalert;

import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;
import java.util.UUID;

/** Stable local identity and capability information for this managed tablet. */
public final class DeviceIdentity {
    private static final String PREFS = "device_identity";
    private static final String KEY_ID = "device_id";

    private DeviceIdentity() {}

    public static String getId(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String id = prefs.getString(KEY_ID, null);
        if (id == null || id.trim().isEmpty()) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString(KEY_ID, id).apply();
        }
        return id;
    }

    public static String getModel() {
        String manufacturer = Build.MANUFACTURER == null ? "Unknown" : Build.MANUFACTURER;
        String model = Build.MODEL == null ? "Unknown" : Build.MODEL;
        return manufacturer + " " + model;
    }

    public static String getEnrollmentMode(Context context) {
        DevicePolicyManager dpm = (DevicePolicyManager)
            context.getSystemService(Context.DEVICE_POLICY_SERVICE);
        if (dpm != null && dpm.isDeviceOwnerApp(context.getPackageName())) {
            return "Fully managed (Device Owner)";
        }
        return "Standard app (limited controls)";
    }

    public static String getAndroidVersion() {
        return "Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
    }
}
