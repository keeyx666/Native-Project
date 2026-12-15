package com.keey.x;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Mengunduh halaman pemain dari pesdb.net. Hanya https ke pesdb.net; ukuran dibatasi.
 * Panggil dari thread latar. Java murni.
 */
public final class PesdbFetcher {
    private PesdbFetcher() { }

    static final int MAX_BYTES = 3 * 1024 * 1024;
    private static final String UA = "Mozilla/5.0 (Linux; Android 12) KeeyX/1.0";

    /** Teks yang ditempel pengguna adalah link pesdb (bukan isi halaman). */
    public static boolean looksLikeUrl(String s) {
        String t = s == null ? "" : s.trim();
        return t.matches("(?i)^(https?://)?(www\\.)?pesdb\\.net/\\S*$");
    }

    static boolean allowed(String url) {
        try {
            URL u = new URL(url);
            String h = u.getHost().toLowerCase(Locale.ROOT);
            return "https".equals(u.getProtocol()) && (h.equals("pesdb.net") || h.equals("www.pesdb.net"));
        } catch (Exception e) {
            return false;
        }
    }

    static String normalize(String s) {
        String t = s.trim();
        if (!t.toLowerCase(Locale.ROOT).startsWith("http")) t = "https://" + t;
        if (t.toLowerCase(Locale.ROOT).startsWith("http://")) t = "https://" + t.substring(7);
        return t;
    }

    /** Unduh HTML halaman. Lempar IOException dengan pesan ramah bila gagal. */
    public static String fetch(String link) throws IOException {
        String url = normalize(link);
        if (!allowed(url)) throw new IOException("Tautan bukan dari pesdb.net");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", UA);
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("pesdb membalas HTTP " + code);
            if (!allowed(c.getURL().toString())) throw new IOException("Dialihkan ke situs lain");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n, total = 0;
            try (InputStream in = c.getInputStream()) {
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) throw new IOException("Halaman terlalu besar");
                    out.write(buf, 0, n);
                }
            }
            // sertakan URL asli di awal supaya ID kartu terbaca walau HTML tidak memuatnya
            return url + "\n" + new String(out.toByteArray(), "UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
