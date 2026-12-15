package com.keey.x;

import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pembaca data pemain dari halaman/teks pesdb.net. Port dari parsePesdb() di index.html asli.
 * Hanya membaca DATA teks (ID kartu, nama, negara, ukuran, posisi, skill, gaya bermain, atribut).
 * Foto TIDAK diambil dari pesdb; sumber foto diurus terpisah.
 * Java murni (tanpa android.*) supaya bisa diuji di JVM.
 */
public final class PesdbParser {
    private PesdbParser() { }

    public static final class Result {
        public String name = "";
        public String card = "";
        public Integer nat;
        public String country = "";
        public int ps1, ps2;
        public final List<String> skills = new ArrayList<>();
        public String height = "", weight = "";
        public Integer foot;              // 0 = kanan, 1 = kiri
        public Integer pos;               // indeks ke PesdbTables.POS
        public final Map<Integer, Integer> attrs = new LinkedHashMap<>();
        public String type = "";
        public Integer ovr;
        public List<String> secondary;    // posisi tambahan
        public Map<String, Integer> posLv; // hanya bila ada yang "sebagian" (1); 2 = penuh

        public String mainPos() { return pos == null ? null : PesdbTables.POS[pos]; }
    }

    private static final int CI = Pattern.CASE_INSENSITIVE;
    private static final String POSRE = "GK|CB|LB|RB|DMF|CMF|LMF|RMF|AMF|LWF|RWF|SS|CF";

    private static final Pattern P_URL = Pattern.compile("players/([a-z0-9%-]*?)-?(\\d{4,16})(?!\\d)", CI);
    private static final Pattern P_QID = Pattern.compile("[?&]id=(\\d{4,16})", CI);
    private static final Pattern P_PID = Pattern.compile("(?:Player\\s*ID|ID)\\D{0,4}(\\d{9,16})", CI);
    private static final Pattern P_NATID = Pattern.compile("nationality_id=(\\d+)", CI);
    private static final Pattern P_SKCUT = Pattern.compile(
            "Additional\\s*Skills|AI\\s*Play|Playing\\s*Styles?|Boosters?|Comments?|Training|Level\\s*Cap", CI);
    private static final Pattern P_H1 = Pattern.compile("Height\\D{0,12}(\\d{3})(?!\\d)", CI);
    private static final Pattern P_H2 = Pattern.compile("(\\d{3})\\s*cm", CI);
    private static final Pattern P_W1 = Pattern.compile("Weight\\D{0,12}(\\d{2,3})(?!\\d)", CI);
    private static final Pattern P_W2 = Pattern.compile("(\\d{2,3})\\s*kg", CI);
    private static final Pattern P_F1 = Pattern.compile("(?<!Weak\\s)Foot\\W{0,12}(Right|Left|R|L)\\b", CI);
    private static final Pattern P_F2 = Pattern.compile("\\b(Right|Left)[\\s-]*Foot(?:ed)?\\b", CI);
    private static final Pattern P_POS1 = Pattern.compile("Primary\\s*Position\\W+(" + POSRE + ")\\b", CI);
    private static final Pattern P_POS2 = Pattern.compile("Position\\W+(" + POSRE + ")\\b");
    private static final Pattern P_TYPE = Pattern.compile("Card\\s*Type\\s*[:：]?[ \\t]*([^\\n]{2,60})", CI);
    private static final Pattern P_TYPECUT = Pattern.compile(
            "\\s+(?=Overall|Rating|Position|Player|Nationality|Team|League|Height|Weight|Age|Foot|Playing|Form|Condition)", CI);
    private static final Pattern P_OVR = Pattern.compile("Overall\\s*(?:Rating)?\\s*[:：]?\\s*(\\d{2,3})(?!\\d)", CI);
    private static final Pattern P_CUT = Pattern.compile(
            "Player\\s*Details|Player\\s*Name|Height|Weight|Age\\b|Foot|Playing\\s*Style|Skills|Team\\s*Name|League|Nationality|Region|Rating", CI);
    private static final Pattern P_PRE = Pattern.compile(
            "\\b(CF|SS|LWF|RWF|AMF|DMF|CMF|LMF|RMF|CB|LB|RB|GK)\\b(?:\\s*[(\\[]?\\s*([AB])\\b\\s*[)\\]]?)?");
    private static final Pattern P_SEC = Pattern.compile(
            "(?:Secondary|Playable|Other|Sub|Alternative)\\s*Positions?\\W+([\\s\\S]{0,200})", CI);
    private static final Pattern P_SEC2 = Pattern.compile(
            "(?:Secondary|Playable|Other|Sub|Alternative)\\s*Positions?\\s*:?\\s*((?:\\s*[,/|]?\\s*(?:LWF|RWF|DMF|CMF|LMF|RMF|AMF|CB|LB|RB|GK|SS|CF))+)", CI);
    private static final Pattern P_CODE = Pattern.compile("(LWF|RWF|DMF|CMF|LMF|RMF|AMF|CB|LB|RB|GK|SS|CF)");

    /** Huruf kecil, hanya a-z0-9 (sama dengan nz() di JS). */
    static String nz(String t) {
        return t == null ? "" : t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String[] lines(String t) {
        List<String> out = new ArrayList<>();
        for (String x : t.split("\\r?\\n")) {
            x = x.trim();
            if (!x.isEmpty()) out.add(x);
        }
        return out.toArray(new String[0]);
    }

    /** Parse dari teks halaman, link, atau HTML mentah (HTML diubah dulu jadi teks). */
    public static Result parse(String input) {
        String t = input == null ? "" : input;
        if (t.indexOf('<') >= 0 && t.matches("(?is).*<(html|body|table|div|td)\\b.*")) t = htmlToText(t);
        Result r = new Result();
        String[] ln = lines(t);

        // ID/nama dicari juga di HTML asli: URL kartu biasanya ada di atribut href/canonical yang hilang saat tag dibuang
        String src = (input == null ? "" : input) + "\n" + t;
        Matcher m = P_URL.matcher(src);
        if (m.find()) {
            r.card = m.group(2);
            if (m.group(1) != null && !m.group(1).isEmpty()) r.name = slugName(m.group(1));
        } else {
            m = P_QID.matcher(src);
            if (m.find()) r.card = m.group(1);
        }
        if (r.card.isEmpty()) {
            m = P_PID.matcher(src);
            if (m.find()) r.card = m.group(1);
        }
        if (r.name.isEmpty()) {
            String l = ln.length > 0 ? ln[0] : "";
            l = l.replaceAll("\\s+-\\s+.*$", "").replaceAll("^https?:.*$", "");
            r.name = l.length() > 60 ? l.substring(0, 60) : l;
        }

        m = P_NATID.matcher(t);
        if (m.find()) r.nat = Integer.parseInt(m.group(1));
        if (r.nat == null) {
            Object[] hit = null;
            for (int i = 0; i < ln.length && hit == null; i++) {
                if (Pattern.compile("nationality|country|negara", CI).matcher(ln[i]).find()) {
                    hit = findCountry(ln[i] + " " + (i + 1 < ln.length ? ln[i + 1] : ""));
                }
            }
            if (hit == null) {
                for (String line : ln) {
                    Object[] h = findCountry(line);
                    if (h != null && line.length() < 48) { hit = h; break; }
                }
            }
            if (hit != null) {
                r.nat = (Integer) hit[0];
                String n = PesdbTables.NAT.get(r.nat);
                r.country = n != null ? n : (String) hit[1];
            }
        }
        if (r.nat != null && r.country.isEmpty()) {
            String n = PesdbTables.NAT.get(r.nat);
            r.country = n == null ? "" : n;
        }

        String nt = nz(t);
        r.ps1 = pick(PesdbTables.PS1, nt);
        r.ps2 = pick(PesdbTables.PS2, nt);

        int si = indexOf(t, "Player\\s*Skills");
        if (si < 0) si = indexOf(t, "Skills");
        String seg = si >= 0 ? t.substring(si) : t;
        if (si >= 0 && seg.length() > 12) {
            Matcher c = P_SKCUT.matcher(seg.substring(12));
            if (c.find()) seg = seg.substring(0, c.start() + 12);
        }
        String sk = nz(seg);
        for (String k : PesdbTables.SKN.keySet()) {
            String g = PesdbTables.GAME_NAMES.get(k), idn = PesdbTables.IDN.get(k);
            if (sk.contains(nz(PesdbTables.SKN.get(k)))
                    || (g != null && sk.contains(nz(g)))
                    || (idn != null && sk.contains(nz(idn)))) r.skills.add(k);
        }

        m = P_H1.matcher(t);
        if (m.find()) r.height = m.group(1); else { m = P_H2.matcher(t); if (m.find()) r.height = m.group(1); }
        m = P_W1.matcher(t);
        if (m.find()) r.weight = m.group(1); else { m = P_W2.matcher(t); if (m.find()) r.weight = m.group(1); }
        m = P_F1.matcher(t);
        boolean footOk = m.find();
        if (!footOk) { m = P_F2.matcher(t); footOk = m.find(); }
        if (footOk) r.foot = m.group(1).toLowerCase(Locale.ROOT).startsWith("l") ? 1 : 0;

        m = P_POS1.matcher(t);
        if (!m.find()) { m = P_POS2.matcher(t); if (!m.find()) m = null; }
        if (m != null) {
            String code = m.group(1).toUpperCase(Locale.ROOT);
            for (int i = 0; i < PesdbTables.POS.length; i++) if (PesdbTables.POS[i].equals(code)) r.pos = i;
        }

        for (Map.Entry<Integer, String[]> e : PesdbTables.ATTRS.entrySet()) {
            Integer val = null;
            for (String label : e.getValue()) {
                Matcher mm = Pattern.compile("(?:^|\\b)" + Pattern.quote(label) + "\\s*[:：]?\\s*(?:\\n|\\s){0,12}(\\d{1,3})(?!\\d)", CI).matcher(t);
                if (mm.find()) {
                    int n = Integer.parseInt(mm.group(1));
                    if (n >= 0 && n <= 120) val = n;
                }
                if (val == null) {
                    for (int j = 0; j < ln.length; j++) {
                        if (nz(ln[j]).equals(nz(label)) && j + 1 < ln.length && ln[j + 1].matches("^\\d{1,3}$")) {
                            val = Integer.parseInt(ln[j + 1]);
                            break;
                        }
                    }
                }
                if (val != null) break;
            }
            if (val != null) r.attrs.put(e.getKey(), val);
        }

        String T = t.replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1").replace('|', ' ').replaceAll("[●•·▪◦]", " ");
        m = P_TYPE.matcher(T);
        if (m.find()) {
            String v = P_TYPECUT.split(m.group(1), 2)[0].trim();
            v = v.replaceAll("https?:\\S+", "").replaceAll("[()\\[\\]]", "").replaceAll("\\s+", " ").trim();
            if (!v.isEmpty()) r.type = v;
        }
        m = P_OVR.matcher(T);
        if (m.find()) {
            int o = Integer.parseInt(m.group(1));
            if (o >= 40 && o <= 130) r.ovr = o;
        }

        Map<String, Integer> lv = new LinkedHashMap<>();
        Matcher s = P_SEC.matcher(T);
        while (s.find()) take(P_CUT.split(s.group(1), 2)[0], lv);
        if (lv.isEmpty()) {
            Matcher y = P_SEC2.matcher(T);
            while (y.find()) {
                Matcher z = P_CODE.matcher(y.group(1));
                while (z.find()) lv.put(z.group(1), 2);
            }
        }
        if (r.pos != null) lv.remove(PesdbTables.POS[r.pos]);
        if (!lv.isEmpty()) {
            r.secondary = new ArrayList<>(lv.keySet());
            if (lv.containsValue(1)) r.posLv = lv;
        }
        return r;
    }

    private static void take(String seg, Map<String, Integer> lv) {
        Matcher x = P_PRE.matcher(seg);
        while (x.find()) {
            String k = x.group(1), g = x.group(2) == null ? "" : x.group(2).toUpperCase(Locale.ROOT);
            int v = g.equals("B") ? 1 : 2;
            Integer old = lv.get(k);
            if (old == null || v > old) lv.put(k, v);
        }
    }

    private static int indexOf(String t, String re) {
        Matcher m = Pattern.compile(re, CI).matcher(t);
        return m.find() ? m.start() : -1;
    }

    private static int pick(Map<Integer, String> map, String txt) {
        int best = 0, bi = Integer.MAX_VALUE;
        for (Map.Entry<Integer, String> e : map.entrySet()) {
            if (e.getKey() == 0) continue;
            int i = txt.indexOf(nz(e.getValue()));
            if (i >= 0 && i < bi) { bi = i; best = e.getKey(); }
        }
        return best;
    }

    private static Object[] findCountry(String raw) {
        String z = nz(raw);
        Object[] best = null;
        int bestAt = Integer.MAX_VALUE;
        for (Map.Entry<String, Integer> e : PesdbTables.NATEN.entrySet()) {
            int at = z.indexOf(e.getKey());
            if (at >= 0 && at < bestAt) { bestAt = at; best = new Object[] {e.getValue(), e.getKey()}; }
        }
        return best;
    }

    private static String slugName(String slug) {
        String d;
        try { d = URLDecoder.decode(slug, "UTF-8"); } catch (Exception e) { d = slug; }
        StringBuilder sb = new StringBuilder();
        for (String w : d.split("-")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /** HTML -> teks. Sel tabel disambung spasi (label dan nilai satu baris), baris/blok jadi baris baru. */
    static String htmlToText(String html) {
        String s = html.replaceAll("(?is)<(script|style|noscript)\\b.*?</\\1>", " ");
        s = s.replaceAll("(?is)<!--.*?-->", " ");
        s = s.replaceAll("(?i)</?(tr|div|p|li|ul|ol|br|h[1-6]|table|section|article|header|footer)\\b[^>]*>", "\n");
        s = s.replaceAll("(?i)</?(td|th)\\b[^>]*>", " ");
        s = s.replaceAll("(?s)<[^>]*>", " ");
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'");
        Matcher m = Pattern.compile("&#(\\d{1,5});").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) Integer.parseInt(m.group(1)))));
        m.appendTail(sb);
        return sb.toString().replaceAll("[ \\t\\u00a0]+", " ").replaceAll(" ?\\n ?", "\n").replaceAll("\\n{2,}", "\n").trim();
    }
}
