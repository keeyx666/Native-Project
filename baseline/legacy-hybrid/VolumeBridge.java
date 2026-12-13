package com.x.keeyx;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

/** Jembatan JS (window.AndroidVolume) untuk mengatur tombol volume melayang dari halaman editor. */
public class VolumeBridge {
    private final Activity act;
    private final SharedPreferences prefs;

    VolumeBridge(Activity a) {
        act = a;
        prefs = a.getSharedPreferences(VolumeService.PREFS, Context.MODE_PRIVATE);
    }

    /** Tombol dinyalakan dan diizinkan? Sekalian menghidupkan lagi bila layanannya sempat mati. */
    @JavascriptInterface
    public boolean on() {
        try {
            if (!VolumeService.wanted(act)) return false;
            VolumeService.start(act);
            return true;
        } catch (Throwable t) {}
        return false;
    }

    /** Nyalakan tombol; bila izin belum ada, buka layar "Tampilkan di atas aplikasi lain". */
    @JavascriptInterface
    public void ask() {
        if (!ProBridge.isPro(act)) return; // fitur Pro
        prefs.edit().putBoolean("enabled", true).apply();
        act.runOnUiThread(new Runnable() {
            public void run() {
                try {
                    if (Settings.canDrawOverlays(act)) VolumeService.start(act);
                    else act.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + act.getPackageName())));
                } catch (Throwable t) {}
            }
        });
    }

    /** Matikan tombol dari dalam aplikasi. */
    @JavascriptInterface
    public void off() {
        prefs.edit().putBoolean("enabled", false).apply();
        try { act.stopService(new Intent(act, VolumeService.class)); } catch (Throwable t) {}
    }

    /** Warna tema aplikasi saat ini (ARGB): c1 = --ac (terang), c2 = --ac2 (gelap). */
    @JavascriptInterface
    public void appColor(int c1, int c2) {
        int a = c1 | 0xFF000000, b = c2 | 0xFF000000;
        if (prefs.getInt("c1", 0) == a && prefs.getInt("c2", 0) == b) return;
        prefs.edit().putInt("c1", a).putInt("c2", b).apply();
    }

    /** Semua pengaturan sebagai JSON. */
    @JavascriptInterface
    public String get() {
        try {
            org.json.JSONObject o = new org.json.JSONObject();
            o.put("cmode", prefs.getString("cmode", "app"));
            o.put("color", prefs.getInt("color", VolumeService.DEF_CUSTOM) & 0xFFFFFF);
            o.put("size", prefs.getInt("size", 48));
            o.put("transp", prefs.getInt("transp", 0));
            o.put("show", prefs.getInt("show", 50));
            o.put("gap", prefs.getInt("gap", 12));
            o.put("bubble", prefs.getBoolean("bubble", false));
            o.put("model", prefs.getInt("model", 0));
            o.put("logo", prefs.getBoolean("logo", true));
            return o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    /** Simpan satu pengaturan. Hanya kunci yang dikenal; nilai dibatasi rentangnya. */
    @JavascriptInterface
    public void set(String key, String val) {
        try {
            SharedPreferences.Editor e = prefs.edit();
            switch (key) {
                case "cmode": e.putString("cmode", "custom".equals(val) ? "custom" : "app"); break;
                case "color": e.putInt("color", 0xFF000000 | (Integer.parseInt(val) & 0xFFFFFF)); break;
                case "size": e.putInt("size", clamp(val, 32, 96)); break;
                case "transp": e.putInt("transp", clamp(val, 0, 80)); break;
                case "show": e.putInt("show", clamp(val, 30, 100)); break;
                case "model": e.putInt("model", clamp(val, 0, 29)); break;
                case "gap": e.putInt("gap", clamp(val, 0, 100)); break;
                case "bubble": e.putBoolean("bubble", "1".equals(val) || "true".equals(val)); break;
                case "logo": e.putBoolean("logo", "1".equals(val) || "true".equals(val)); break;
                default: return;
            }
            e.apply();
        } catch (Throwable t) {}
    }

    /** Logo klub (data URL gambar kecil) untuk bulatan & tombol. Kosong = hapus. */
    @JavascriptInterface
    public void setLogo(String dataUrl) {
        try {
            if (!ProBridge.isPro(act)) return;
            java.io.File f = new java.io.File(act.getFilesDir(), "vol_logo.webp");
            if (dataUrl == null || dataUrl.length() < 32) {
                if (f.exists()) f.delete();
            } else {
                int k = dataUrl.indexOf(',');
                byte[] b = android.util.Base64.decode(k >= 0 ? dataUrl.substring(k + 1) : dataUrl, android.util.Base64.DEFAULT);
                if (b.length == 0 || b.length > 400000) return;
                if (f.exists() && f.length() == b.length) {
                    byte[] old = new byte[b.length];
                    java.io.FileInputStream in = new java.io.FileInputStream(f);
                    int n = 0, r;
                    while (n < old.length && (r = in.read(old, n, old.length - n)) > 0) n += r;
                    in.close();
                    if (java.util.Arrays.equals(old, b)) return; // sama: tidak perlu menyegarkan
                }
                java.io.FileOutputStream out = new java.io.FileOutputStream(f);
                out.write(b);
                out.close();
            }
            prefs.edit().putLong("logo_ts", System.currentTimeMillis()).apply();
        } catch (Throwable t) {}
    }

    private static int clamp(String v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, Integer.parseInt(v)));
    }
}
