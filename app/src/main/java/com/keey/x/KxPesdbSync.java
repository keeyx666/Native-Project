package com.keey.x;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sinkron skuad karier dengan pemain asli dari pesdb.net. Pengguna membuka pesdb, memfilter Club, lalu menempel
 * link daftarnya; setiap pemain di daftar dibaca dengan PesdbParser (sama seperti editor pemain) dan dipasang ke
 * skuad sesuai posisi. Data tidak dibundel di aplikasi: diunduh oleh pengguna sendiri. Java murni (bisa dites).
 */
public final class KxPesdbSync {
    private KxPesdbSync() { }

    public interface Fetch { String get(String url) throws Exception; }
    public interface Progress { void at(int done, int total, String name); }

    /** Satu pemain hasil baca pesdb. */
    public static final class Pick {
        public final String url;
        public final PesdbPlan plan;
        Pick(String url, PesdbPlan plan) { this.url = url; this.plan = plan; }
        int ovr() { return plan.r.ovr == null ? 0 : plan.r.ovr; }
        int group() { return KxPesdbSync.group(plan.r.pos == null ? -1 : plan.r.pos); }
    }

    private static final Pattern LINK = Pattern.compile(
            "(?:https?://(?:www\\.)?pesdb\\.net)?(/[a-z0-9_-]+/players/([a-z0-9%._-]+?)-(\\d{6,18}))(?=[/\"'?#\\s<])",
            Pattern.CASE_INSENSITIVE);

    /** Link halaman pemain dari daftar PESDB, satu per ID kartu provider. */
    public static List<String> playerLinks(String html) {
        Map<String, String> byCardId = new LinkedHashMap<>();
        if (html == null) return new ArrayList<>();
        Matcher m = LINK.matcher(html);
        while (m.find()) {
            String cardId = m.group(3);
            if (!byCardId.containsKey(cardId)) byCardId.put(cardId, "https://pesdb.net" + m.group(1));
        }
        return new ArrayList<>(byCardId.values());
    }

    /** URL halaman ke-n dari daftar (menambah / mengganti parameter page). */
    public static String pageUrl(String url, int page) {
        String u = url.replaceAll("([?&])page=\\d+&?", "$1").replaceAll("[?&]$", "");
        return u + (u.contains("?") ? "&" : "?") + "page=" + page;
    }

    /** 0 = GK, 1 = bek, 2 = gelandang, 3 = penyerang (urutan PesdbTables.POS / GameData.POS). */
    static int group(int pos) {
        if (pos < 0) return -1;
        if (pos == 0) return 0;
        if (pos <= 3) return 1;
        if (pos <= 8) return 2;
        return 3;
    }

    /** Unduh daftar (maks 3 halaman) lalu baca tiap pemain. Lewati pemain yang gagal dibaca. */
    public static List<Pick> collect(String listUrl, int want, Fetch f, Progress pr,
                                     Set<String> skills, Set<Integer> ps1, Set<Integer> ps2, Set<Integer> nations) throws Exception {
        List<String> links = new ArrayList<>();
        for (int page = 1; page <= 3 && links.size() < want + 5; page++) {
            String html = f.get(page == 1 ? listUrl : pageUrl(listUrl, page));
            int before = links.size();
            for (String l : playerLinks(html)) if (!links.contains(l)) links.add(l);
            if (links.size() == before) break;
        }
        if (links.isEmpty()) throw new IllegalStateException("Tidak ada pemain di link itu. Pastikan itu link DAFTAR pemain pesdb yang sudah difilter Club.");
        List<Pick> out = new ArrayList<>();
        Set<String> pesdbCardIds = new java.util.HashSet<>();
        int total = Math.min(links.size(), want + 5);
        for (int i = 0; i < total && out.size() < want; i++) {
            String url = links.get(i);
            try {
                PesdbPlan pl = PesdbPlan.build(PesdbParser.parse(f.get(url)), skills, ps1, ps2, nations);
                String nm = pl.r.name == null ? "" : pl.r.name.trim();
                String pesdbId = pl.r.card == null ? "" : pl.r.card.trim();
                if (pl.hasData() && !nm.isEmpty() && pesdbId.matches("\\d{4,18}") && pesdbCardIds.add(pesdbId)) {
                    out.add(new Pick(url, pl));
                    if (pr != null) pr.at(out.size(), Math.min(want, total), nm);
                }
            } catch (Exception ignored) {
                // satu halaman gagal: lanjut ke pemain berikutnya
            }
        }
        return out;
    }

    /**
     * Cocokkan update hanya dengan ID kartu PESDB yang sudah tertaut.
     * Hasil: indeks pemain internal -> indeks Pick, -1 bila tidak ada update.
     * Duplikat ID pada save maupun sumber ditolak agar tidak menimpa record yang salah.
     */
    public static int[] matchExistingIds(List<String> existingIds, List<String> incomingIds) {
        if (existingIds == null || incomingIds == null) throw new IllegalArgumentException("Daftar ID kosong");
        Map<String, Integer> incoming = new LinkedHashMap<>();
        for (int i = 0; i < incomingIds.size(); i++) {
            String id = incomingIds.get(i) == null ? "" : incomingIds.get(i).trim();
            if (!id.matches("\\d{4,18}")) continue;
            if (incoming.put(id, i) != null) throw new IllegalArgumentException("ID PESDB sumber duplikat: " + id);
        }
        Set<String> seen = new java.util.HashSet<>();
        int[] result = new int[existingIds.size()];
        java.util.Arrays.fill(result, -1);
        for (int i = 0; i < existingIds.size(); i++) {
            String id = existingIds.get(i) == null ? "" : existingIds.get(i).trim();
            if (!id.matches("\\d{4,18}")) continue;
            if (!seen.add(id)) throw new IllegalArgumentException("ID PESDB pada save terduplikat: " + id);
            Integer pick = incoming.get(id);
            if (pick != null) result[i] = pick;
        }
        return result;
    }

    /**
     * Pasangkan pemain pesdb ke slot skuad. slots = posisi (indeks POS) tiap pemain skuad, sudah urut dari yang
     * terkuat. Hasil: indeks slot → indeks pick (atau -1). Yang terkuat dulu, posisi sekelompok diutamakan.
     */
    public static int[] match(int[] slots, List<Pick> picks) {
        int[] res = new int[slots.length];
        java.util.Arrays.fill(res, -1);
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < picks.size(); i++) order.add(i);
        order.sort((x, y) -> picks.get(y).ovr() - picks.get(x).ovr());
        boolean[] used = new boolean[picks.size()];
        for (int pass = 0; pass < 2; pass++) {
            for (int s = 0; s < slots.length; s++) {
                if (res[s] >= 0) continue;
                int g = group(slots[s]);
                for (int k : order) {
                    if (used[k]) continue;
                    if (pass == 0 && picks.get(k).group() != g) continue;
                    if (pass == 1 && g == 0 && picks.get(k).group() != 0) continue; // bukan kiper tidak dipaksa jadi kiper
                    res[s] = k;
                    used[k] = true;
                    break;
                }
            }
        }
        return res;
    }

    /** Terapkan data PESDB. ID internal gameplayer tetap; ID kartu PESDB disimpan terpisah sebagai identitas provider. */
    public static void apply(JSONObject p, String card, Pick pk) throws JSONException {
        apply(p, card, pk, false);
    }

    /** Apply PESDB fields while optionally preserving the existing career contract verbatim. */
    public static void apply(JSONObject p, String card, Pick pk, boolean preserveContract) throws JSONException {
        PesdbPlan pl = pk.plan;
        PesdbParser.Result r = pl.r;
        if (r.card == null || !r.card.trim().matches("\\d{4,18}"))
            throw new JSONException("ID kartu PESDB tidak valid; pemain tidak diterapkan");
        p.put("name", r.name.trim());
        p.put("_pesdb_provider", "pesdb.net");
        p.put("_pesdb_card_id", r.card.trim());
        p.put("_pesdb_name", r.name.trim());
        if (r.pos != null) NativeCareerRepository.applyMainPosition(p, r.pos);
        if (pl.fits != null) {
            for (Map.Entry<String, Integer> e : pl.fits.entrySet()) {
                try { NativeCareerRepository.applyPositionFit(p, e.getKey(), e.getValue()); } catch (Exception ignored) { }
            }
        }
        if (pl.natId != null) p.put("_nation_id", pl.natId);
        if (pl.height != null && pl.height >= 100 && pl.height <= 230) NativeCareerRepository.setParam(p, 47, pl.height);
        if (pl.weight != null && pl.weight >= 40 && pl.weight <= 150) NativeCareerRepository.setParam(p, 48, pl.weight);
        if (r.foot != null) NativeCareerRepository.setParam(p, 43, r.foot == 1 ? 1 : 0);
        for (Map.Entry<Integer, Integer> e : r.attrs.entrySet()) {
            int v = Math.max(NativeCareerRepository.ATTR_MIN, Math.min(NativeCareerRepository.ATTR_MAX, e.getValue()));
            try { NativeCareerRepository.applyAttribute(p, e.getKey(), v); } catch (Exception ignored) { }
        }
        if (pl.attackStyle != null || pl.defenceStyle != null) {
            org.json.JSONArray ps = p.optJSONArray("play_style");
            int a0 = pl.attackStyle != null ? pl.attackStyle : ps == null ? 0 : ps.optInt(0, 0);
            int d0 = pl.defenceStyle != null ? pl.defenceStyle : ps == null ? 0 : ps.optInt(1, 0);
            NativeCareerRepository.applyPlayStyles(p, a0, d0);
        }
        if (!pl.skills.isEmpty()) NativeCareerRepository.applySkills(p, pl.skills);
        int ovr = r.ovr != null ? Math.max(40, Math.min(110, r.ovr)) : p.optInt("_overall", 70);
        p.put("_overall", ovr);
        int ca = Math.min(200, ovr * 2);
        JSONObject cp = p.optJSONObject("_iml_ca");
        int pa = Math.max(ca, cp == null ? ca : cp.optInt("pa", ca));
        NativeCareerRepository.applyCaPa(p, ca, Math.min(200, pa));
        if (!preserveContract) {
            JSONObject ct = p.optJSONObject("_iml_contract");
            int until = ct == null ? 2028 : ct.optInt("until", 2028);
            if (ct == null) ct = new JSONObject();
            ct.put("wage", NewCareer.weeklyWageK(ovr)).put("until", until); // satuan sama dengan NewCareer (ribu €/minggu)
            p.put("_iml_contract", ct);
        }
        // nilai asli = data pesdb (dipakai Match Online): cap ulang
        p.remove(PlayerBase.KEY);
        PlayerBase.stamp(p, card, ovr, ca);
    }

    /** Ringkas: nama yang akan dipasang, urut slot. */
    public static String preview(Collection<String> lines) {
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (String s : lines) { if (n++ >= 12) { sb.append("…"); break; } sb.append(s).append('\n'); }
        return sb.toString().trim();
    }
}
