package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Observes external media-session playback after the user explicitly enables Notification Access. */
public final class ExternalMediaSessionListener extends NotificationListenerService {
    private MediaSessionManager sessionManager;
    private ComponentName listenerComponent;
    private static final long EXTERNAL_IDLE_DEBOUNCE_MS = 2200L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static volatile boolean reportedExternalActive;
    private final Map<MediaController, MediaController.Callback> callbacks = new HashMap<>();
    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = this::replaceControllers;
    private final Runnable confirmExternalIdle = () -> {
        if (hasActiveExternalPlayback()) reportExternalPlayback(true);
        else reportExternalPlayback(false);
    };

    public static boolean isAccessEnabled(Context context) {
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                "enabled_notification_listeners");
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName expected = new ComponentName(context, ExternalMediaSessionListener.class);
        for (String item : enabled.split(":")) {
            if (expected.equals(ComponentName.unflattenFromString(item))) return true;
        }
        return false;
    }

    /** One-time explanation and hand-off to Android's permission screen. */
    public static void promptIfNeeded(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()
                || isAccessEnabled(activity)) return;
        android.content.SharedPreferences prefs =
                activity.getSharedPreferences("keeyx_external_media", Context.MODE_PRIVATE);
        if (prefs.getBoolean("permission_prompted", false)) return;
        prefs.edit().putBoolean("permission_prompted", true).apply();
        new AlertDialog.Builder(activity)
                .setTitle("Sinkronisasi audio eksternal")
                .setMessage("Agar kaset KeeyX otomatis melambat dan berhenti saat aplikasi lain memutar audio, lalu berputar kembali setelah audio itu berhenti, Android memerlukan izin Notification Access. Izin ini dapat memberi akses luas ke notifikasi; KeeyX hanya memeriksa status sesi media dan tidak membaca isi notifikasi.")
                .setPositiveButton("Buka Pengaturan", (dialog, which) -> {
                    try { activity.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
                    catch (RuntimeException ignored) { }
                })
                .setNegativeButton("Nanti", null)
                .show();
    }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        listenerComponent = new ComponentName(this, ExternalMediaSessionListener.class);
        sessionManager = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        if (sessionManager == null) return;
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsChanged, listenerComponent);
            replaceControllers(sessionManager.getActiveSessions(listenerComponent));
        } catch (SecurityException denied) {
            KxMusicAnimationClock.setExternalAudioActive(false);
        }
    }

    private void replaceControllers(List<MediaController> active) {
        for (Map.Entry<MediaController, MediaController.Callback> entry : callbacks.entrySet()) {
            try { entry.getKey().unregisterCallback(entry.getValue()); } catch (RuntimeException ignored) { }
        }
        callbacks.clear();
        if (active != null) {
            for (MediaController controller : active) {
                if (controller == null || getPackageName().equals(controller.getPackageName())) continue;
                MediaController.Callback callback = new MediaController.Callback() {
                    @Override public void onPlaybackStateChanged(PlaybackState state) { refreshExternalPlayback(); }
                    @Override public void onSessionDestroyed() { refreshExternalPlayback(); }
                };
                try {
                    controller.registerCallback(callback);
                    callbacks.put(controller, callback);
                } catch (RuntimeException ignored) { }
            }
        }
        refreshExternalPlayback();
    }

    private boolean hasActiveExternalPlayback() {
        for (MediaController controller : new ArrayList<>(callbacks.keySet())) {
            try {
                PlaybackState state = controller.getPlaybackState();
                if (state == null) continue;
                int code = state.getState();
                if (code == PlaybackState.STATE_PLAYING || code == PlaybackState.STATE_BUFFERING
                        || code == PlaybackState.STATE_FAST_FORWARDING || code == PlaybackState.STATE_REWINDING) {
                    return true;
                }
            } catch (RuntimeException ignored) { }
        }
        return false;
    }

    private void refreshExternalPlayback() {
        handler.removeCallbacks(confirmExternalIdle);
        if (hasActiveExternalPlayback()) {
            // Stop music as soon as another app starts; only the idle transition is debounced.
            reportExternalPlayback(true);
        } else {
            // Players briefly publish STATE_NONE/BUFFERING while switching decoders or tracks.
            // Do not let that gap make KeeyX steal focus from a video still in progress.
            handler.postDelayed(confirmExternalIdle, EXTERNAL_IDLE_DEBOUNCE_MS);
        }
    }

    private void reportExternalPlayback(boolean active) {
        if (reportedExternalActive == active) return;
        reportedExternalActive = active;
        KxMusicAnimationClock.setExternalAudioActive(active);
        MusicPlaybackService.onExternalMediaPlaybackChanged(active);
    }

    @Override public void onListenerDisconnected() {
        handler.removeCallbacks(confirmExternalIdle);
        clearControllers();
        // Fail closed: losing Notification Access must never be interpreted as video completion.
        super.onListenerDisconnected();
        if (Build.VERSION.SDK_INT >= 24) {
            try { requestRebind(new ComponentName(this, ExternalMediaSessionListener.class)); }
            catch (RuntimeException ignored) { }
        }
    }

    private void clearControllers() {
        if (sessionManager != null) {
            try { sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged); }
            catch (RuntimeException ignored) { }
        }
        for (Map.Entry<MediaController, MediaController.Callback> entry : callbacks.entrySet()) {
            try { entry.getKey().unregisterCallback(entry.getValue()); } catch (RuntimeException ignored) { }
        }
        callbacks.clear();
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(confirmExternalIdle);
        clearControllers();
        // Do not resume music merely because Android destroyed the observer service.
        super.onDestroy();
    }
}
