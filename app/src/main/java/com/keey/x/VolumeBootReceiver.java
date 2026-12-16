package com.keey.x;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;

/** Restores the user's explicitly enabled floating volume controls after device boot/app update. */
public final class VolumeBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        final String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;

        // Never enable the overlay on its own: restore it only when the user had enabled it before reboot.
        if (!context.getSharedPreferences(VolumeService.PREFS, Context.MODE_PRIVATE)
                .getBoolean("enabled", false)) return;
        if (!Settings.canDrawOverlays(context) || !VipStatus.active(context)) return;

        try {
            Intent service = new Intent(context, VolumeService.class);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(service);
            } else {
                context.startService(service);
            }
        } catch (RuntimeException ignored) {
            // Android/device policy may defer background service starts; VolumeService.start()
            // will also restore it the next time the app is opened.
        }
    }
}
