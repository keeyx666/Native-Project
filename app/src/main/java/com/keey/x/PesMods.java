package com.keey.x;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Mengenali isi zip mod PES 2018 (port Android) dari daftar nama file saja.
 *
 *  - Folder yang berisi DpFileList.bin  → PATCH LENGKAP: semua file game di folder itu dipasang.
 *  - Folder lain yang berisi CPK         → PILIHAN: satu zip = satu kelompok, pemain memilih 1
 *                                           (mis. 1 manajer ONFIRE19.cpk, 1 ruang pers ROOM.cpk, 1 scoreboard).
 * File game = *.cpk, DpFileList.bin, atau file tanpa ekstensi (paket Xbox 360 "CON").
 * Port membaca tiap subfolder di files/patch/ sebagai satu patch dan menyusun DpFileList sendiri.
 */
public final class PesMods {
    private PesMods() { }

    public static final class Option {
        public final String label, dir;
        public final List<String> files = new ArrayList<>();
        public long bytes;

        Option(String label, String dir) {
            this.label = label;
            this.dir = dir;
        }
    }

    public static final class Plan {
        public final String title, folder;
        public final boolean complete; // true = patch lengkap (pasang semua), false = pilih 1
        public final List<Option> options = new ArrayList<>();

        Plan(String title, String folder, boolean complete) {
            this.title = title;
            this.folder = folder;
            this.complete = complete;
        }
    }

    static boolean junk(String path) {
        String p = path.replace('\\', '/');
        if (p.startsWith("__MACOSX/") || p.contains("/__MACOSX/")) return true;
        String base = base(p);
        return base.isEmpty() || base.startsWith(".") || base.equalsIgnoreCase("Thumbs.db") || base.equalsIgnoreCase("desktop.ini");
    }

    static String base(String p) {
        int i = p.lastIndexOf('/');
        return i < 0 ? p : p.substring(i + 1);
    }

    static String parent(String p) {
        int i = p.lastIndexOf('/');
        return i < 0 ? "" : p.substring(0, i);
    }

    static boolean isDpFileList(String p) { return base(p).equalsIgnoreCase("DpFileList.bin"); }

    static boolean isGameFile(String p) {
        if (junk(p) || p.endsWith("/")) return false;
        String b = base(p).toLowerCase(Locale.ROOT);
        return b.endsWith(".cpk") || b.equals("dpfilelist.bin") || !b.contains(".");
    }

    /** Nama mod tanpa merek lama → merek KeeyX. */
    public static String cleanTitle(String raw) {
        String t = raw == null ? "" : raw.trim();
        t = t.replaceAll("(?i)\\.(zip|7z|rar)$", "");
        t = t.replaceAll("(?i)\\s*(modified|modded|mod|edited)?\\s*by\\s+neir\\s*gaming\\s*", " ");
        t = t.replaceAll("(?i)neir\\s*gaming", "");
        t = t.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) t = "Mod";
        // Huruf besar semua → Judul Biasa (kata berangka & "PES" tetap besar)
        if (t.equals(t.toUpperCase(Locale.ROOT))) {
            StringBuilder b = new StringBuilder();
            for (String w : t.toLowerCase(Locale.ROOT).split(" ")) {
                if (w.isEmpty()) continue;
                if (b.length() > 0) b.append(' ');
                String[] parts = w.split("-", -1);
                for (int i = 0; i < parts.length; i++) {
                    String x = parts[i];
                    if (i > 0) b.append('-');
                    if (x.isEmpty()) continue;
                    if (x.equals("masterleague")) b.append("Master League");
                    else if (x.matches(".*\\d.*") || x.equals("pes") || x.equals("tv") || x.equals("ml")) b.append(x.toUpperCase(Locale.ROOT));
                    else b.append(Character.toUpperCase(x.charAt(0))).append(x.substring(1));
                }
            }
            t = b.toString();
        }
        return t + " · KeeyX";
    }

    /** Nama subfolder aman untuk files/patch/. */
    static String slug(String s) {
        String t = s.replace(" · KeeyX", "").replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (t.length() > 40) t = t.substring(0, 40);
        return t.isEmpty() ? "Mod" : t;
    }

    /**
     * @param zipName nama file zip (untuk judul)
     * @param names   semua entri zip (folder diakhiri "/")
     * @param sizes   ukuran tiap file (boleh null)
     */
    public static List<Plan> scan(String zipName, List<String> names, Map<String, Long> sizes) {
        Map<String, List<String>> byDir = new LinkedHashMap<>();
        java.util.Set<String> baseDirs = new java.util.LinkedHashSet<>();
        for (String raw : names) {
            String n = raw.replace('\\', '/');
            if (!isGameFile(n)) continue;
            String d = parent(n);
            List<String> l = byDir.get(d);
            if (l == null) { l = new ArrayList<>(); byDir.put(d, l); }
            l.add(n);
            if (isDpFileList(n)) baseDirs.add(d);
        }
        String title = cleanTitle(zipName);
        List<Plan> out = new ArrayList<>();
        for (String d : baseDirs) {
            String t = baseDirs.size() == 1 ? title : cleanTitle(d.isEmpty() ? zipName : base(d));
            Plan p = new Plan(t, "1_" + slug(t), true);
            Option o = new Option(t, d);
            for (String f : byDir.get(d)) { o.files.add(f); o.bytes += size(sizes, f); }
            p.options.add(o);
            out.add(p);
        }
        List<String> choiceDirs = new ArrayList<>();
        for (String d : byDir.keySet()) {
            if (baseDirs.contains(d)) continue;
            boolean insideBase = false;
            for (String b : baseDirs) if (!b.isEmpty() && d.startsWith(b + "/")) insideBase = true;
            boolean hasCpk = false;
            for (String f : byDir.get(d)) if (!isDpFileList(f)) hasCpk = true;
            if (!insideBase && hasCpk) choiceDirs.add(d);
        }
        if (!choiceDirs.isEmpty()) {
            String prefix = commonPrefix(choiceDirs);
            Plan p = new Plan(title, "5_" + slug(title), false);
            for (String d : choiceDirs) {
                String rel = d.length() > prefix.length() ? d.substring(prefix.length()) : base(d);
                if (rel.startsWith("/")) rel = rel.substring(1);
                if (rel.isEmpty()) rel = d.isEmpty() ? title : base(d);
                Option o = new Option(rel.replace("/", " › "), d);
                for (String f : byDir.get(d)) { o.files.add(f); o.bytes += size(sizes, f); }
                p.options.add(o);
            }
            java.util.Collections.sort(p.options, (a, b) -> a.label.compareToIgnoreCase(b.label));
            out.add(p);
        }
        return out;
    }

    private static long size(Map<String, Long> sizes, String f) {
        Long v = sizes == null ? null : sizes.get(f);
        return v == null ? 0 : v;
    }

    /** Awalan folder bersama (per segmen) dari semua folder pilihan. */
    static String commonPrefix(List<String> dirs) {
        if (dirs.size() == 1) return parent(dirs.get(0));
        String[] first = dirs.get(0).split("/");
        int n = first.length;
        for (String d : dirs) {
            String[] s = d.split("/");
            int k = 0;
            while (k < n && k < s.length && s[k].equals(first[k])) k++;
            n = k;
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) { if (i > 0) b.append('/'); b.append(first[i]); }
        return b.toString();
    }

    public static String human(long bytes) {
        if (bytes >= 1L << 30) return String.format(Locale.ROOT, "%.2f GB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return String.format(Locale.ROOT, "%.1f MB", bytes / (double) (1L << 20));
        return Math.max(1, bytes / 1024) + " KB";
    }
}
