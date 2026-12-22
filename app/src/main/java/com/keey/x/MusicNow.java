package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;

/**
 * Lagu yang sedang diputar: judul, artis, sampul album dan lirik. Satu sumber untuk kartu musik,
 * kaset, lirik dan popup overlay. Berlaku untuk lagu offline (SAF/file) maupun Online (Audius).
 * Pemanggil cukup memanggil {@link #poll} secara berkala di thread UI.
 */
public final class MusicNow {
    private static final String PREF = "keeyx_native_music";

    public static final class Snap {
        public volatile String uri = "", title = "", artist = "";
        public volatile Bitmap art;
        public volatile Lrc lrc;
        public volatile boolean lyricsLoading;
    }

    private static final Snap S = new Snap();
    private static String loadedUri = null;
    private static String metadataReadyUri = null;
    private static String lyricsUri = null;
    private static int gen;
    private static int lyricsGen;
    private static int loadedDurationSec;

    private MusicNow() { }

    /** Dipanggil di thread UI setelah judul/sampul selesai dimuat (dipakai notifikasi). */
    static volatile Runnable listener;

    public static boolean lyricsOn(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREF, 0).getBoolean("lyrics_on", true);
    }

    public static synchronized void setLyricsOn(Context c, boolean on) {
        c.getApplicationContext().getSharedPreferences(PREF, 0).edit().putBoolean("lyrics_on", on).apply();
        lyricsGen++;
        S.lrc = null;
        S.lyricsLoading = false;
        // Metadata dan sampul tidak perlu dimuat ulang hanya karena pengaturan lirik berubah.
        lyricsUri = on ? null : loadedUri;
    }

    public static synchronized Snap poll(Context ctx) {
        return poll(ctx, false);
    }

    /**
     * Muat metadata/sampul hanya ketika musik berjalan atau panel musik terlihat.
     * Lirik adalah permintaan terpisah: jaringan hanya diakses ketika panel terbuka.
     */
    public static synchronized Snap poll(Context ctx, boolean panelVisible) {
        Context c = ctx.getApplicationContext();
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        String uri = currentUri(p);
        boolean needsMetadata = panelVisible || MusicPlaybackService.isPlaying();

        if (!uri.equals(S.uri)) {
            gen++;
            lyricsGen++;
            S.uri = uri;
            S.art = null;
            S.lrc = null;
            S.artist = "";
            S.title = cleanName(p.getString("ui_title", ""));
            S.lyricsLoading = false;
            loadedUri = null;
            metadataReadyUri = null;
            lyricsUri = null;
            loadedDurationSec = 0;
        } else if (S.title.length() == 0) {
            S.title = cleanName(p.getString("ui_title", ""));
        }

        if (uri.length() > 0 && needsMetadata && !uri.equals(loadedUri)) {
            loadedUri = uri;
            final int g = gen;
            final String fallback = S.title;
            new Thread(() -> resolveMetadata(c, uri, fallback, g), "KeeyX-NowPlaying").start();
        }

        if (!lyricsOn(c)) {
            if (S.lrc != null || S.lyricsLoading) {
                lyricsGen++;
                S.lrc = null;
                S.lyricsLoading = false;
            }
            lyricsUri = uri;
        } else if (panelVisible && uri.length() > 0
                && uri.equals(metadataReadyUri) && !uri.equals(lyricsUri)) {
            lyricsUri = uri;
            final int g = gen;
            final int lg = ++lyricsGen;
            final String title = S.title;
            final String artist = S.artist;
            final int duration = loadedDurationSec;
            S.lyricsLoading = true;
            new Thread(() -> resolveLyrics(c, uri, title, artist, duration, g, lg),
                    "KeeyX-Lyrics").start();
        }

        return S;
    }

    private static String lastRaw = null, lastCur = "";
    private static int lastIdx = -1;

    private static String currentUri(SharedPreferences p) {
        String raw = p.getString("queue_json", "[]");
        int idx = p.getInt("queue_index", 0);
        // Playlist besar: jangan urai JSON tiap 350 ms bila antrean dan indeks tidak berubah.
        if (raw != null && raw.equals(lastRaw) && idx == lastIdx) return lastCur;
        String cur = "";
        try {
            JSONArray q = new JSONArray(raw);
            if (q.length() > 0) cur = q.optString(Math.max(0, Math.min(idx, q.length() - 1)), "");
        } catch (org.json.JSONException e) {
            cur = "";
        }
        lastRaw = raw; lastIdx = idx; lastCur = cur;
        return cur;
    }

    static String cleanName(String n) {
        if (n == null) return "";
        n = n.trim();
        int dot = n.lastIndexOf('.');
        if (dot > 0 && n.length() - dot <= 5) n = n.substring(0, dot);
        return n.replace('_', ' ').trim();
    }

    private static boolean current(int g) { synchronized (MusicNow.class) { return g == gen; } }

    private static void resolveMetadata(Context c, String uriText, String fallbackTitle, int g) {
        String title = fallbackTitle, artist = "";
        Bitmap art = null;
        int durationSec = 0;
        try {
            Uri uri = Uri.parse(uriText);
            if ("https".equalsIgnoreCase(uri.getScheme())) {
                String[] parts = AudiusApi.fragmentParts(uri.getFragment());
                if (parts[0].length() > 0) title = parts[0];
                artist = parts[1];
                art = readCachedArtwork(c, uriText);
                if (art == null && AudiusApi.isAllowedArtworkUrl(parts[2])) {
                    art = downloadImage(parts[2]);
                }
            } else {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try {
                    r.setDataSource(c, uri);
                    String t = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
                    String a = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
                    String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                    if (t != null && t.trim().length() > 0) title = t.trim();
                    if (a != null) artist = a.trim();
                    if (d != null) { try { durationSec = (int) (Long.parseLong(d) / 1000); } catch (NumberFormatException ignored) { } }
                    byte[] b = r.getEmbeddedPicture();
                    if (b != null && b.length > 0) art = decode(b);
                } finally {
                    try { r.release(); } catch (Exception ignored) { }
                }
            }
        } catch (Exception ignored) { }
        // Prefer cached cover when the local file has no embedded artwork.
        if (art == null) art = readCachedArtwork(c, uriText);
        // Some local audio files have no embedded cover. Try a strict title/artist match
        // against the public iTunes catalog before falling back to the KeeyX placeholder.
        if (art == null && title != null && !title.trim().isEmpty()) {
            try { art = lookupCatalogArtwork(title, artist); } catch (Exception ignored) { }
        }
        if (art != null) writeCachedArtwork(c, uriText, art);
        synchronized (MusicNow.class) {
            if (g != gen) return;
            S.title = title;
            S.artist = artist;
            S.art = art;
            metadataReadyUri = uriText;
            loadedDurationSec = durationSec;
        }
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            Runnable r = listener;
            if (r != null && current(g)) r.run();
        });
    }

    private static void resolveLyrics(Context c, String uri, String title, String artist,
                                      int durationSec, int g, int lyricRequest) {
        Lrc lrc = null;
        try { if (lyricsOn(c)) lrc = fetchLyrics(title, artist, durationSec); }
        catch (Exception ignored) { }
        synchronized (MusicNow.class) {
            if (g != gen || lyricRequest != lyricsGen || !uri.equals(S.uri)) return;
            S.lrc = lrc;
            S.lyricsLoading = false;
        }
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            Runnable r = listener;
            if (r != null && current(g)) r.run();
        });
    }

    private static Bitmap decode(byte[] bytes) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        o.inSampleSize = 1;
        while (o.outWidth / o.inSampleSize > 640 || o.outHeight / o.inSampleSize > 640) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
    }

    private static Bitmap lookupCatalogArtwork(String title, String artist) {
        HttpURLConnection h = null;
        try {
            String term = title + (artist == null || artist.trim().isEmpty() ? "" : " " + artist);
            String endpoint = "https://itunes.apple.com/search?entity=song&limit=5&term="
                    + URLEncoder.encode(term, "UTF-8");
            h = (HttpURLConnection) new URL(endpoint).openConnection();
            h.setConnectTimeout(6000);
            h.setReadTimeout(7000);
            h.setRequestProperty("Accept", "application/json");
            if (h.getResponseCode() != 200) return null;
            String body;
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > 512_000) return null;
                    out.write(buf, 0, n);
                }
                body = out.toString("UTF-8");
            }
            JSONArray results = new JSONObject(body).optJSONArray("results");
            if (results == null) return null;
            for (int i = 0; i < results.length(); i++) {
                JSONObject item = results.optJSONObject(i);
                if (item == null) continue;
                String track = item.optString("trackName", "");
                String by = item.optString("artistName", "");
                if (!track.trim().equalsIgnoreCase(title.trim())) continue;
                if (artist != null && !artist.trim().isEmpty()
                        && !by.trim().equalsIgnoreCase(artist.trim())) continue;
                String image = item.optString("artworkUrl100", "");
                if (image.startsWith("https://")) {
                    image = image.replace("100x100bb", "600x600bb");
                    return downloadImage(image);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (h != null) h.disconnect();
        }
        return null;
    }


    private static final long ART_CACHE_LIMIT = 32L * 1024L * 1024L;
    private static final long ART_FILE_LIMIT = 4L * 1024L * 1024L;

    /** Cache sampul di cache privat aplikasi; key berbasis URI lagu, bukan nama file. */
    private static File artworkCacheFile(Context context, String uri) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(uri.getBytes("UTF-8"));
            StringBuilder key = new StringBuilder();
            for (byte b : digest) key.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            File dir = new File(context.getCacheDir(), "music-artwork");
            if (!dir.exists() && !dir.mkdirs()) return null;
            return new File(dir, key.toString() + ".jpg");
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Bitmap readCachedArtwork(Context context, String uri) {
        File file = artworkCacheFile(context, uri);
        if (file == null || !file.isFile()) return null;
        if (file.length() <= 0 || file.length() > ART_FILE_LIMIT) {
            try { file.delete(); } catch (Exception ignored) { }
            return null;
        }
        try {
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bitmap == null) file.delete();
            else file.setLastModified(System.currentTimeMillis());
            return bitmap;
        } catch (Exception ignored) {
            try { file.delete(); } catch (Exception ignoredDelete) { }
            return null;
        }
    }

    private static void writeCachedArtwork(Context context, String uri, Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return;
        File target = artworkCacheFile(context, uri);
        if (target == null) return;
        File temp = new File(target.getParentFile(), target.getName() + ".tmp");
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)) return;
                out.flush();
                out.getFD().sync();
            }
            if (temp.length() <= 0 || temp.length() > ART_FILE_LIMIT) {
                temp.delete();
                return;
            }
            if (target.exists()) target.delete();
            if (!temp.renameTo(target)) {
                temp.delete();
                return;
            }
            pruneArtworkCache(target.getParentFile(), target);
        } catch (Exception ignored) {
            try { temp.delete(); } catch (Exception ignoredDelete) { }
        }
    }

    /** Batasi cache ke 32 MB; hapus file terlama lebih dulu. */
    private static void pruneArtworkCache(File dir, File keep) {
        File[] files = dir.listFiles((d, name) -> name.endsWith(".jpg"));
        if (files == null) return;
        long total = 0;
        for (File file : files) total += file.length();
        if (total <= ART_CACHE_LIMIT) return;
        java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File file : files) {
            if (total <= ART_CACHE_LIMIT) break;
            if (file.equals(keep)) continue;
            long size = file.length();
            if (file.delete()) total -= size;
        }
    }

    private static Bitmap downloadImage(String url) {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(10000);
            if (h.getResponseCode() != 200) return null;
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) { total += n; if (total > 4_000_000) return null; out.write(buf, 0, n); }
                return decode(out.toByteArray());
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (h != null) h.disconnect();
        }
    }

    // ---- Lirik dari LRCLIB (https://lrclib.net) ----
    private static String http(String url) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(8000); h.setReadTimeout(10000);
            h.setRequestProperty("User-Agent", "KeeyX/" + BuildConfig.VERSION_NAME);
            if (h.getResponseCode() != 200) return null;
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) { total += n; if (total > 1_000_000) return null; out.write(buf, 0, n); }
                return out.toString("UTF-8");
            }
        } finally {
            h.disconnect();
        }
    }

    private static Lrc fetchLyrics(String title, String artist, int durationSec) throws Exception {
        if (title == null || title.trim().length() == 0) return null;
        String t = URLEncoder.encode(title, "UTF-8"), a = URLEncoder.encode(artist == null ? "" : artist, "UTF-8");
        String body = null;
        if (artist != null && artist.length() > 0) {
            body = http("https://lrclib.net/api/get?track_name=" + t + "&artist_name=" + a + (durationSec > 0 ? "&duration=" + durationSec : ""));
            if (body != null) {
                JSONObject o = new JSONObject(body);
                Lrc l = Lrc.parse(o.optString("syncedLyrics", ""), o.optString("plainLyrics", ""));
                if (l != null) return l;
            }
        }
        body = http("https://lrclib.net/api/search?q=" + URLEncoder.encode((artist == null || artist.length() == 0 ? "" : artist + " ") + title, "UTF-8"));
        if (body == null) return null;
        JSONArray arr = new JSONArray(body);
        Lrc plain = null;
        for (int i = 0; i < arr.length() && i < 8; i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            Lrc l = Lrc.parse(o.optString("syncedLyrics", ""), o.optString("plainLyrics", ""));
            if (l == null) continue;
            if (l.synced) return l;
            if (plain == null) plain = l;
        }
        return plain;
    }
}
