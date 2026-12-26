package com.keey.x;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.content.res.Configuration;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;

/**
 * Halaman penuh "KeeyX Musik" yang memakai KxMusicOverlay yang sama dengan panel di dalam aplikasi.
 * Permukaan tetap solid; layout merespons portrait/landscape tanpa menumpuk panel.
 */
public final class KxMusicPanelActivity extends Activity {
    private static final int REQUEST_SONGS = 41;
    /** Dipakai piringan luar untuk tahu apakah Android mengizinkan jendela ini muncul. */
    static volatile boolean shown;

    private KxMusicOverlay overlay;
    private KxUi ui; // ditahan: KxUi.current() hanya referensi lemah
    private boolean songPickerOpen;
    private final Handler vipGuard = new Handler(Looper.getMainLooper());
    private final Runnable vipGuardCheck = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            if (!VipStatus.active(KxMusicPanelActivity.this)) {
                KxMusicBubble.setPanelVisible(KxMusicPanelActivity.this, false);
                finish();
                return;
            }
            vipGuard.postDelayed(this, 1500L);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        applySystemBars();
        if (!VipStatus.active(this)) { finish(); return; }
        shown = true;
        KxMusicBubble.setPanelVisible(this, true);
        ui = KxUi.current();
        if (ui == null) ui = new KxUi(this, KxUi.lastColors(this));
        overlay = new KxMusicOverlay(this, () -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("audio/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*"});
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            try { songPickerOpen = true; startActivityForResult(i, REQUEST_SONGS); }
            catch (RuntimeException e) {
                songPickerOpen = false;
                KxMusicBubble.setPanelVisible(this, true);
                KxToast.make(this, Lang.t("Pemilih file tidak tersedia di HP ini."), Toast.LENGTH_SHORT).show();
            }
        });
        overlay.openStandalone(this::finish);
    }

    @Override protected void onResume() {
        super.onResume();
        applySystemBars();
        getWindow().getDecorView().post(this::applySystemBars);
        if (!VipStatus.active(this)) { finish(); return; }
        KxMusicBubble.setPanelVisible(this, true); // piringan luar disembunyikan selama panel terbuka
        if (overlay != null) overlay.setActive(true);
        vipGuard.removeCallbacks(vipGuardCheck);
        vipGuard.post(vipGuardCheck);
    }

    /**
     * Portrait keeps familiar Android status/navigation bars. Landscape hides both system bars
     * so the dedicated player can use the complete viewport, matching GameShell's immersive mode.
     */
    private void applySystemBars() {
        Window window = getWindow();
        if (window == null) return;
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        window.setStatusBarColor(0xFF050914);
        window.setNavigationBarColor(0xFF050914);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                WindowManager.LayoutParams attrs = window.getAttributes();
                int cutoutMode = landscape
                        ? (android.os.Build.VERSION.SDK_INT >= 30
                            ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                            : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES)
                        : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
                if (attrs.layoutInDisplayCutoutMode != cutoutMode) {
                    attrs.layoutInDisplayCutoutMode = cutoutMode;
                    window.setAttributes(attrs);
                }
            } catch (RuntimeException ignored) { }
        }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            // Window.getInsetsController() can dereference a null DecorView during onCreate
            // on Android 12 devices. Create the decor now and apply insets only after attach.
            final View decor = window.getDecorView();
            Runnable applyInsets = () -> {
                if (isFinishing() || isDestroyed()) return;
                WindowInsetsController controller = decor.getWindowInsetsController();
                if (controller == null) return; // onResume / window-focus callback retries
                if (landscape) {
                    controller.hide(WindowInsets.Type.systemBars());
                    controller.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                } else {
                    controller.show(WindowInsets.Type.systemBars());
                }
            };
            if (decor.isAttachedToWindow()) applyInsets.run();
            else decor.post(applyInsets);
        } else {
            int flags = landscape
                    ? (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
                    : 0;
            window.getDecorView().setSystemUiVisibility(flags);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        Window window = getWindow();
        if (hasFocus && window != null) window.getDecorView().post(this::applySystemBars);
    }

    @Override protected void onPause() {
        vipGuard.removeCallbacks(vipGuardCheck);
        // Hentikan polling UI saat panel tidak terlihat; service musik tetap berjalan.
        if (overlay != null) overlay.setActive(false);
        super.onPause();
    }

    @Override protected void onStop() {
        if (!songPickerOpen) KxMusicBubble.setPanelVisible(this, false);
        super.onStop();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        songPickerOpen = false;
        if (!VipStatus.active(this)) { finish(); return; }
        if (request == REQUEST_SONGS && result == RESULT_OK && data != null) importMusic(this, data);
    }

    @Override public void onBackPressed() {
        if (overlay == null || !overlay.handleBack()) finish();
    }

    @Override protected void onDestroy() {
        vipGuard.removeCallbacksAndMessages(null);
        KxMusicBubble.setPanelVisible(this, false);
        if (overlay != null) overlay.dispose();
        shown = false;
        super.onDestroy();
    }

    static void importMusic(android.content.Context c, Intent data) {
        java.util.ArrayList<String> uris = new java.util.ArrayList<>();
        int rejected = 0;
        final int grantFlags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            java.util.ArrayList<Uri> selected = new java.util.ArrayList<>();
            if (data.getClipData() != null) {
                ClipData clip = data.getClipData();
                for (int i = 0; i < clip.getItemCount(); i++) selected.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) selected.add(data.getData());
            for (Uri u : selected) {
                try {
                    String mime = c.getContentResolver().getType(u);
                    if (mime != null && !mime.toLowerCase(java.util.Locale.ROOT).startsWith("audio/"))
                        throw new IOException("File bukan audio");
                    if ((data.getFlags() & Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) != 0) {
                        c.getContentResolver().takePersistableUriPermission(u, grantFlags & Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    }
                    try (InputStream probe = c.getContentResolver().openInputStream(u)) {
                        if (probe == null) throw new IOException("Input stream tidak tersedia");
                    }
                    uris.add(u.toString());
                } catch (Exception inaccessible) { rejected++; }
            }
            if (uris.isEmpty()) {
                KxToast.make(c, Lang.t("Tidak ada file audio yang dapat diakses. Pilih ulang file yang izinnya tersedia."), Toast.LENGTH_LONG).show();
                return;
            }
            // Seperti index.html "Tambah lagu dari HP": lagu baru ditambahkan ke playlist (bukan mengganti),
            // lalu lagu baru pertama langsung diputar.
            java.util.ArrayList<String> merged = new java.util.ArrayList<>();
            try {
                // Impor selalu menggabungkan dengan playlist lokal tersimpan, bukan antrean aktif.
                // Antrean aktif bisa sedang berisi Audius; kedua sumber harus tetap terpisah.
                org.json.JSONArray old = new org.json.JSONArray(c.getSharedPreferences("keeyx_native_music", android.content.Context.MODE_PRIVATE).getString("local_queue_json", "[]"));
                for (int k = 0; k < old.length(); k++) { String u = old.optString(k, ""); if (!u.isEmpty() && !merged.contains(u)) merged.add(u); }
            } catch (Exception ignored) { }
            int firstNew = merged.size();
            for (String u : uris) if (!merged.contains(u)) merged.add(u);
            if (firstNew >= merged.size()) firstNew = Math.max(0, merged.indexOf(uris.get(0)));
            boolean playlistSaved = c.getSharedPreferences("keeyx_native_music", android.content.Context.MODE_PRIVATE)
                    .edit().putString("local_queue_json", new org.json.JSONArray(merged).toString()).commit();
            if (!playlistSaved) throw new IOException("Playlist tidak dapat disimpan. Periksa ruang penyimpanan perangkat.");
            Intent service = new Intent(c, MusicPlaybackService.class).setAction(MusicPlaybackService.ACTION_QUEUE)
                    .putExtra(MusicPlaybackService.EXTRA_INDEX, firstNew);
            MusicPlaybackService.startQueue(c, service);
            String message = uris.size() + " lagu ditambahkan ke playlist.";
            if (rejected > 0) message += " " + rejected + " file dilewati karena izin tidak tersedia.";
            KxToast.make(c, Lang.t(message), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            KxToast.make(c, Lang.t("Gagal memuat audio: ") + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
