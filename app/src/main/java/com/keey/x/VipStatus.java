package com.keey.x;

import android.app.Activity;
import android.content.Context;

/**
 * Satu pintu status VIP untuk seluruh aplikasi:
 * VIP aktif bila Kode VIP offline sah (NativeProCode) ATAU VIP akun dari server terverifikasi (bila backend dipasang).
 * Data di dalam save (.Xsave) tidak pernah dipakai sebagai bukti VIP.
 *
 * Pembagian fitur (bisa diubah di sini saja):
 * - VIP: aksi massal semua pemain (ADVANCED_PLAYER_EDITOR), ubah dana klub & saldo pelatih (ADVANCED_CLUB_EDITOR),
 *   ganti warna tema (THEME_CUSTOMIZATION),
 *   serta nanti Lewati laga, tanding lokal, dan main langsung.
 * - Gratis: lihat data, susun skuad/formasi, kelola kontrak dan trofi, impor/ekspor .Xsave,
 *   serta akses gameplay dan kompetisi inti. Editor pemain (termasuk edit satu per satu dan aksi massal),
 *   editor klub, kustomisasi tema, serta utilitas premium hanya untuk VIP.
 * - Musik: fitur premium sesuai gerbang musik VIP; soundtrack dasar tetap tersedia untuk Free.
 */
public final class VipStatus {
    private static volatile NativeAccountVipRuntime serverRuntime;
    private static volatile Runnable vipScreenOpener;

    private VipStatus() { }

    /** Dipasang MainActivity bila backend VIP akun sudah dikonfigurasi. */
    public static void setServerRuntime(NativeAccountVipRuntime runtime) { serverRuntime = runtime; }

    /** Dipasang MainActivity: membuka Pengaturan > VIP. */
    public static void setVipScreenOpener(Runnable opener) { vipScreenOpener = opener; }

    public static boolean active(Context c) {
        if (NativeProCode.isActive(c)) return true;
        NativeAccountVipRuntime r = serverRuntime;
        return r != null && r.hasActiveVip();
    }

    public static NativeVipAccessPolicy.EntitlementSource source(Context c) {
        final Context app = c.getApplicationContext();
        return () -> active(app);
    }

    public static NativeVipFeatureGate gate(Context c) {
        return new NativeVipFeatureGate(source(c));
    }

    /** true bila boleh lanjut; bila tidak, tampilkan penjelasan + tombol menuju halaman Kode VIP. */
    public static boolean require(final Activity a, NativeVipAccessPolicy.Feature feature) {
        return gate(a).enter(feature, f -> new KxDialog(a)
                .setTitle("Fitur VIP")
                .setMessage(describe(f) + " khusus VIP.\n\nMasukkan Kode VIP untuk ID perangkat ini di Pengaturan › VIP. "
                        + "Kode bisa dipakai tanpa internet.")
                .setNegativeButton("Tutup", null)
                .setPositiveButton("Masukkan kode", (d, w) -> {
                    Runnable r = vipScreenOpener;
                    if (r != null) r.run();
                })
                .show());
    }

    public static String describe(NativeVipAccessPolicy.Feature f) {
        switch (f) {
            case ADVANCED_PLAYER_EDITOR: return "Aksi massal untuk semua pemain";
            case ADVANCED_CLUB_EDITOR: return "Mengedit pelatih, dana klub, dan saldo pelatih";
            case MATCH_SIMULATION: return "Lewati laga (simulasi)";
            case LOCAL_MULTIPLAYER: return "Tanding lokal antarpemain";
            case LIVE_MATCH: return "Main langsung";
            case THEME_CUSTOMIZATION: return "Mengganti warna tema";
            default: return "Fitur ini";
        }
    }
}
