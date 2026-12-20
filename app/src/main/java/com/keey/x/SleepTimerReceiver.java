package com.keey.x;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Backup sleep-timer trigger if Android kills the playback service process. */
public final class SleepTimerReceiver extends BroadcastReceiver {
    private static final String ACTION = "com.keey.x.music.SLEEP_ALARM";
    private static final int REQUEST_CODE = 7319;

    private static PendingIntent pendingIntent(Context context) {
        Intent intent = new Intent(context, SleepTimerReceiver.class).setAction(ACTION);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent, flags);
    }

    public static void schedule(Context context, long endAt) {
        if (context == null || endAt <= 0L) return;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        try {
            PendingIntent operation = pendingIntent(context);
            if (Build.VERSION.SDK_INT >= 23) alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, operation);
            else alarms.set(AlarmManager.RTC_WAKEUP, endAt, operation);
        } catch (RuntimeException ignored) { }
    }

    public static void cancel(Context context) {
        if (context == null) return;
        try {
            AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            PendingIntent operation = pendingIntent(context);
            if (alarms != null) alarms.cancel(operation);
            operation.cancel();
        } catch (RuntimeException ignored) { }
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        long endAt = context.getSharedPreferences("keeyx_native_music", Context.MODE_PRIVATE)
                .getLong("sleep_at", 0L);
        if (endAt > System.currentTimeMillis()) {
            schedule(context, endAt);
            return;
        }
        try {
            Intent service = new Intent(context, MusicPlaybackService.class)
                    .setAction(MusicPlaybackService.ACTION_SLEEP_EXPIRED);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service);
            else context.startService(service);
        } catch (RuntimeException ignored) {
            // The expired deadline remains persisted; service recreation applies it immediately.
        }
    }
}
