package com.keey.x;

import android.content.Context;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mencari foto pemain di dalam folder Data Pack (folder privat aplikasi) berdasarkan ID kartu.
 * Susunan folder pack tidak diasumsikan: semua gambar (png/jpg/jpeg/webp) di bawah folder pack didaftar,
 * dan tiap deret angka (minimal 4 digit) pada nama file dianggap kandidat ID kartu.
 * Java murni di luar {@link #find}, jadi {@link #buildIndex} bisa diuji dengan JVM biasa.
 */
final class PackPhotoIndex {
    private PackPhotoIndex() { }

    static final int MAX_DEPTH = 8, MAX_FILES = 200_000;
    private static final Pattern DIGITS = Pattern.compile("\\d{4,20}");
    private static final long REBUILD_AFTER_MS = 60_000L;

    private static Map<String, File> index;
    private static long builtAt;

    /** ID kartu -> file gambar. Bila beberapa file cocok, yang pertama ditemukan dipakai. */
    static Map<String, File> buildIndex(File root) {
        Map<String, File> m = new HashMap<>();
        scan(root, m, 0, new int[1]);
        return m;
    }

    private static void scan(File dir, Map<String, File> m, int depth, int[] count) {
        if (dir == null || depth > MAX_DEPTH) return;
        File[] list = dir.listFiles();
        if (list == null) return;
        java.util.Arrays.sort(list, (a, b) -> a.getAbsolutePath().compareToIgnoreCase(b.getAbsolutePath()));
        for (File f : list) {
            if (count[0] >= MAX_FILES) return;
            if (f.isDirectory()) { scan(f, m, depth + 1, count); continue; }
            String n = f.getName().toLowerCase(Locale.ROOT);
            int dot = n.lastIndexOf('.');
            if (dot <= 0) continue;
            String ext = n.substring(dot + 1);
            if (!(ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg") || ext.equals("webp"))) continue;
            count[0]++;
            Matcher mt = DIGITS.matcher(n.substring(0, dot));
            while (mt.find()) {
                String id = mt.group();
                // buang nol di depan agar "00123456" juga cocok dengan "123456"
                String trimmed = id.replaceFirst("^0+(?=\\d)", "");
                File prior = m.get(trimmed);
                String base = n.substring(0, dot);
                boolean exact = base.equals(trimmed) || base.equals(id);
                boolean priorExact = false;
                if (prior != null) {
                    String priorName = prior.getName();
                    int priorDot = priorName.lastIndexOf('.');
                    String priorBase = priorDot > 0 ? priorName.substring(0, priorDot) : priorName;
                    priorExact = priorBase.matches("0*" + Pattern.quote(trimmed));
                }
                if (prior == null || (exact && !priorExact)) m.put(trimmed, f);
            }
        }
    }

    static synchronized File find(Context c, String cardId) {
        if (cardId == null) return null;
        long now = System.currentTimeMillis();
        boolean stale = index != null && index.isEmpty() && now - builtAt > REBUILD_AFTER_MS;
        if (index == null || stale) rebuild(c, now);
        String key = cardId.replaceFirst("^0+(?=\\d)", "");
        File f = index.get(key);
        if (f == null && now - builtAt > REBUILD_AFTER_MS) {
            rebuild(c, now);
            f = index.get(key);
        }
        return f;
    }

    private static void rebuild(Context c, long now) {
        Map<String, File> combined = buildIndex(DataPackManager.dataFolder(c));
        Map<String, File> pesdb = buildIndex(DataPackManager.pesdbFolder(c));
        for (Map.Entry<String, File> e : pesdb.entrySet()) combined.putIfAbsent(e.getKey(), e.getValue());
        index = combined;
        builtAt = now;
    }

    static synchronized void invalidate() {
        index = null;
        builtAt = 0;
    }
}
