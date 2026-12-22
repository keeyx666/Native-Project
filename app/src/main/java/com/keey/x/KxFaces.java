package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Wajah asli pemain otomatis: ID kartu di save KeeyX = ID kartu pesdb, jadi gambar kartu bisa diambil langsung
 * dari https://pesdb.net/assets/img/card/f{ID}.png (sekali saja, lalu disimpan di files/photos/{ID}.png).
 * Tidak ada gambar yang ikut di dalam APK.
 */
public final class KxFaces {
    private KxFaces() { }

    public static final String PREF = "kx_faces_auto";
    private static final long MISS_RETRY_MS = 15L * 60L * 1000L;
    private static final ExecutorService NET = Executors.newFixedThreadPool(2);
    private static final Set<String> BUSY = Collections.synchronizedSet(new HashSet<String>());
    // Kegagalan jaringan bersifat sementara; jangan mengunci ID pemain selamanya.
    private static final ConcurrentHashMap<String, Long> MISS_AT = new ConcurrentHashMap<>();

    public interface Done { void done(boolean ok); }

    public static boolean auto(Context c) {
        return c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE).getBoolean(PREF, true);
    }

    public static void setAuto(Context c, boolean on) {
        SharedPreferences p = c.getSharedPreferences(GameShell.PREFS, Context.MODE_PRIVATE);
        p.edit().putBoolean(PREF, on).apply();
    }

    static boolean validCard(String card) {
        return card != null && card.matches("\\d{4,20}");
    }

    public static File file(Context c, String card) {
        return new File(new File(c.getApplicationContext().getFilesDir(), "photos"), card + ".png");
    }

    public static boolean has(Context c, String card) {
        return validCard(card) && file(c, card).isFile();
    }

    /** Unduh wajah bila belum ada. Callback dipanggil dari thread latar (null = tidak perlu callback). */
    public static void ensure(Context c, final String card, final Done cb) {
        if (!validCard(card)) { if (cb != null) cb.done(false); return; }
        final Context app = c.getApplicationContext();
        if (has(app, card)) { MISS_AT.remove(card); if (cb != null) cb.done(true); return; }

        Long failedAt = MISS_AT.get(card);
        long now = System.currentTimeMillis();
        if (failedAt != null) {
            if (now - failedAt < MISS_RETRY_MS) {
                if (cb != null) cb.done(false);
                return;
            }
            MISS_AT.remove(card, failedAt);
        }
        if (!BUSY.add(card)) { if (cb != null) cb.done(false); return; }

        try {
            NET.execute(() -> {
                boolean ok = false;
                try {
                    File dir = new File(app.getFilesDir(), "photos");
                    ok = PlayerPhotoFetcher.fetchTo(dir, card, null, card, null);
                } catch (Throwable ignored) {
                    // Retry is allowed after a short cooldown.
                } finally {
                    if (ok) MISS_AT.remove(card);
                    else MISS_AT.put(card, System.currentTimeMillis());
                    BUSY.remove(card);
                }
                if (cb != null) cb.done(ok);
            });
        } catch (RuntimeException rejected) {
            BUSY.remove(card);
            MISS_AT.put(card, System.currentTimeMillis());
            if (cb != null) cb.done(false);
        }
    }
}
