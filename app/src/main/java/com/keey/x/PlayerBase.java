package com.keey.x;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Nilai ASLI pemain untuk Match Online ("_kx_base": ovr, ca, h).
 *
 * Dicap sekali (saat karier baru dibuat, atau saat save belum pernah diedit pemainnya) lalu tidak pernah
 * diubah editor. Laga online selalu memakai nilai ini, jadi hasil Editor pemain tidak berpengaruh.
 * Tanda cek h mencegah nilai asli diubah manual di file save (bukan enkripsi, cukup untuk mendeteksi ubahan).
 */
public final class PlayerBase {
    public static final String KEY = "_kx_base";
    private static final String SALT = "com.keey.x/kx-base/v1";

    private PlayerBase() { }

    /** Cap nilai asli bila belum ada. true bila pemain baru saja dicap. */
    public static boolean stamp(JSONObject p, String card, int ovr, int ca) throws JSONException {
        if (p.has(KEY)) return false;
        p.put(KEY, new JSONObject().put("ovr", ovr).put("ca", ca).put("h", sign(card, ovr, ca)));
        return true;
    }

    /** true bila nilai asli ada dan tanda ceknya cocok. */
    public static boolean valid(JSONObject p, String card) {
        JSONObject b = p == null ? null : p.optJSONObject(KEY);
        if (b == null) return false;
        return sign(card, b.optInt("ovr", -1), b.optInt("ca", -1)).equals(b.optString("h", ""));
    }

    public static boolean has(JSONObject p) { return p != null && p.has(KEY); }

    /** CA asli; -1 bila tidak ada atau tidak sah. */
    public static int ca(JSONObject p, String card) {
        return valid(p, card) ? p.optJSONObject(KEY).optInt("ca", -1) : -1;
    }

    public static int ovr(JSONObject p, String card) {
        return valid(p, card) ? p.optJSONObject(KEY).optInt("ovr", -1) : -1;
    }

    static String sign(String card, int ovr, int ca) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest((SALT + "|" + card + "|" + ovr + "|" + ca).getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 12; i++) b.append(String.format("%02x", d[i] & 0xFF));
            return b.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
