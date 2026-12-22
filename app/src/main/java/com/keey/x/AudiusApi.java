package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Klien Audius (API publik https://api.audius.co/v1). URL dan parser murni Java agar bisa dites. */
public final class AudiusApi {
    public static final String BASE = "https://api.audius.co/v1";
    public static final String APP_NAME = "KeeyX";
    public static final int LIMIT = 20;

    public static final class Track {
        public final String id, title, artist, art;
        public final int seconds;
        public Track(String id, String title, String artist, int seconds) { this(id, title, artist, seconds, ""); }
        public Track(String id, String title, String artist, int seconds, String art) {
            this.id = id; this.title = title; this.artist = artist; this.seconds = seconds; this.art = art == null ? "" : art;
        }
        public String label() { return artist.length() == 0 ? title : artist + " – " + title; }
    }

    private AudiusApi() { }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (java.io.UnsupportedEncodingException e) { return s; }
    }

    public static String trendingUrl() { return BASE + "/tracks/trending?limit=" + LIMIT + "&app_name=" + APP_NAME; }

    public static String searchUrl(String query) {
        return BASE + "/tracks/search?query=" + enc(query == null ? "" : query.trim()) + "&limit=" + LIMIT + "&app_name=" + APP_NAME;
    }

    /** URI antrean pemutar: alamat stream + judul di fragment (fragment tidak dikirim ke server). */
    public static String queueUri(Track t) {
        return BASE + "/tracks/" + enc(t.id) + "/stream?app_name=" + APP_NAME + "#" + enc(t.title) + "~" + enc(t.artist) + "~" + enc(t.art);
    }

    private static String dec(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    /** {judul, artis, urlSampul} dari fragment URI antrean (kosong bila tak ada). */
    public static String[] fragmentParts(String fragment) {
        String[] out = {"", "", ""};
        if (fragment == null) return out;
        String[] p = fragment.split("~", -1);
        for (int i = 0; i < 3 && i < p.length; i++) out[i] = dec(p[i]);
        return out;
    }

    /** Judul dari fragment URI antrean, atau null. */
    public static String titleFromFragment(String fragment) {
        if (fragment == null || fragment.length() == 0) return null;
        String[] p = fragmentParts(fragment);
        if (p[0].length() == 0) return null;
        return p[1].length() == 0 ? p[0] : p[1] + " – " + p[0];
    }

    /** Hanya host audius.co (https) yang boleh masuk antrean. */
    public static boolean isAllowedHost(String scheme, String host) {
        if (!"https".equalsIgnoreCase(scheme) || host == null) return false;
        String h = host.toLowerCase(java.util.Locale.ROOT);
        return h.equals("audius.co") || h.endsWith(".audius.co");
    }

    /** Artwork antrean hanya boleh berasal dari HTTPS domain Audius. */
    public static boolean isAllowedArtworkUrl(String value) {
        if (value == null || value.length() == 0) return false;
        try {
            java.net.URI uri = new java.net.URI(value);
            return isAllowedHost(uri.getScheme(), uri.getHost())
                    && uri.getUserInfo() == null;
        } catch (java.net.URISyntaxException ignored) {
            return false;
        }
    }

    /** Parse {"data":[...]}; lewati lagu yang tak bisa di-stream (digembok/privat). */
    public static List<Track> parse(String json) {
        List<Track> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONObject(json).optJSONArray("data");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "");
                if (id.length() == 0) continue;
                if (o.has("is_streamable") && !o.optBoolean("is_streamable", true)) continue;
                JSONObject access = o.optJSONObject("access");
                if (access != null && access.has("stream") && !access.optBoolean("stream", true)) continue;
                JSONObject user = o.optJSONObject("user");
                JSONObject aw = o.optJSONObject("artwork");
                String art = aw == null ? "" : aw.optString("480x480", aw.optString("150x150", aw.optString("1000x1000", "")));
                out.add(new Track(id, o.optString("title", "Tanpa judul"), user == null ? "" : user.optString("name", ""), o.optInt("duration", 0), art));
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** Ambil daftar lagu. Panggil di thread latar. */
    public static List<Track> fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(10000);
        c.setRequestProperty("Accept", "application/json");
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream();
                 BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
                StringBuilder sb = new StringBuilder();
                char[] buf = new char[4096];
                int n;
                while ((n = r.read(buf)) > 0 && sb.length() < 2_000_000) sb.append(buf, 0, n);
                return parse(sb.toString());
            }
        } finally {
            c.disconnect();
        }
    }
}
