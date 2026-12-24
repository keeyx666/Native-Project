package com.keey.x;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Panel melayang persis index.html:
 *  - ⚙ #setPanel : PENGATURAN — Pemutar musik, Piringan musik, Tombol musik (ukuran, bagian terlihat), lalu
 *                   pintasan Bahasa, Tombol volume dan "Pengaturan lainnya" (halaman lengkap: Save, VIP, Tema…).
 *  - 💧 #glPanel  : Mode tampilan — Biasa / Transparan (pil), Transparansi 0–85 %, Gelap 0–90 %.
 * Ketuk di luar panel atau tombol kembali untuk menutup.
 */
public final class KxPanels {
    public interface Nav {
        void openPage(String section, String tab);
        void languagePicker();
        void refreshBackground();
    }

    private static FrameLayout shown;

    private KxPanels() { }

    public static boolean close() {
        if (shown == null) return false;
        try { ((ViewGroup) shown.getParent()).removeView(shown); } catch (RuntimeException ignored) { }
        shown = null;
        return true;
    }

    private static int dp(Activity a, float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    /** Lapisan layar penuh + kartu panel ringkas di kanan atas (di bawah header), lebar maks 264 dp seperti index. */
    private static LinearLayout frame(Activity a, KxUi ui, View anchor) {
        close();
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        FrameLayout scrim = new FrameLayout(a);
        scrim.setClickable(true);
        scrim.setOnClickListener(v -> close());
        scrim.setBackgroundColor(0x33000000);
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        int p = dp(a, 9);
        card.setPadding(p, p, p, dp(a, 9));
        // index: gradasi aksen samar di pojok kanan atas di atas warna kartu, garis putih 16 %, sudut 14
        GradientDrawable base = new GradientDrawable();
        boolean glass = KxUi.glass(a);
        int glassT = Math.max(0, Math.min(85, a.getSharedPreferences("keeyx_prefs", 0).getInt("glass_t", 45)));
        float surfaceAlpha = glass ? 1f - glassT / 100f : 1f;
        base.setColor(KxUi.alpha(ui.PANEL, surfaceAlpha));
        base.setCornerRadius(dp(a, 14));
        base.setStroke(Math.max(1, dp(a, 1)), 0x29FFFFFF);
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientRadius(dp(a, 260));
        glow.setGradientCenter(0.9f, 0f);
        glow.setColors(new int[]{KxUi.alpha(ui.ACCENT2, 0.35f), 0x00000000});
        glow.setCornerRadius(dp(a, 14));
        card.setBackground(new LayerDrawable(new android.graphics.drawable.Drawable[]{base, glow}));
        addClubWatermark(a, card, ui, base, glow);
        card.setElevation(dp(a, 16));
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(card);
        // Size against the Activity's actual window, not the full display: split-screen and
        // freeform windows can be substantially narrower/shorter than display metrics.
        int sw = decor.getWidth(), sh = decor.getHeight();
        android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
        if (sw <= 0) sw = dm.widthPixels;
        if (sh <= 0) sh = dm.heightPixels;
        int edge = dp(a, 12);
        int panelWidth = OverlayLayoutBoundsPolicy.fitDimensionPx(sw, edge * 2, dp(a, 264), 1);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(panelWidth, -2, Gravity.TOP | Gravity.END);
        int[] loc = new int[2];
        int t0 = dp(a, 80);
        if (anchor != null) { anchor.getLocationInWindow(loc); t0 = loc[1] + anchor.getHeight() + dp(a, 8); }
        int minTop = Math.min(dp(a, 12), Math.max(0, sh - 1));
        int maxTop = Math.max(minTop, sh - dp(a, 120));
        final int top = Math.max(minTop, Math.min(t0, maxTop));
        int bottomMargin = Math.min(edge, Math.max(0, sh - top - 1));
        lp.topMargin = top;
        lp.rightMargin = edge;
        lp.bottomMargin = bottomMargin;
        scrim.addView(sv, lp);
        decor.addView(scrim, new FrameLayout.LayoutParams(-1, -1));
        // batasi tinggi agar tidak keluar layar
        final int windowHeight = sh;
        sv.post(() -> {
            int max = OverlayLayoutBoundsPolicy.fitDimensionPx(windowHeight,
                    top + bottomMargin, windowHeight, dp(a, 96));
            if (sv.getHeight() > max) {
                ViewGroup.LayoutParams l = sv.getLayoutParams();
                l.height = max;
                sv.setLayoutParams(l);
            }
        });
        // muncul: skala 0.6 → 1 dari kanan atas, seperti index
        sv.setPivotX(lp.width);
        sv.setPivotY(0);
        sv.setScaleX(0.6f); sv.setScaleY(0.6f); sv.setAlpha(0f);
        sv.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(KxPerf.lite(a) ? 0 : 180).start();
        shown = scrim;
        return card;
    }

    /** Logo klub aktif samar di pojok kanan atas seluruh panel mengambang. */
    private static void addClubWatermark(Activity a, LinearLayout card, KxUi ui,
                                         GradientDrawable base, GradientDrawable glow) {
        final long clubId = ClubCrests.activeClub;
        if (clubId <= 0 || !VipStatus.active(a)) return; // logo watermark khusus VIP
        final String clubName = ClubCrests.activeName == null ? "" : ClubCrests.activeName;
        android.graphics.Bitmap cached = ClubCrests.get(a).peek(clubId);
        if (cached != null) {
            card.setBackground(panelWatermark(a, base, glow, cached));
            return;
        }
        ClubCrests.get(a).fetch(clubId, clubName, bitmap -> {
            if (bitmap != null && card.getParent() != null) {
                card.setBackground(panelWatermark(a, base, glow, bitmap));
            }
        });
    }

    private static LayerDrawable panelWatermark(Activity a, GradientDrawable base,
                                                 GradientDrawable glow, android.graphics.Bitmap bitmap) {
        // index: logo lebar 58%, geser 9% kanan / 12% atas, opasitas .26, memudar ke kiri, dipotong sudut kartu
        LayerDrawable layers = new LayerDrawable(new android.graphics.drawable.Drawable[]{base, glow,
                new KxCornerLogo(bitmap, 0.58f, 0.09f, 0.12f, 0.26f, dp(a, 14))});
        return layers;
    }

    private static TextView title(Activity a, KxUi ui, LinearLayout card, String t) {
        TextView h = ui.text(Lang.t(t).toUpperCase(java.util.Locale.ROOT), 12.5f, ui.MUTED, true);
        h.setLetterSpacing(0.02f);
        card.addView(h, ui.margins(0, 0, 0, 1));
        return h;
    }

    /** .setr: kotak bg2 bergaris, judul tebal 13.5 + keterangan 11.5, tombol 80 dp di kanan. */
    private static TextView row(Activity a, KxUi ui, LinearLayout card, String name, String state, View right) {
        // Settings popover owns one surface; its options are flat rows, not cards inside that card.
        LinearLayout r = ui.hbox();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(dp(a, 42));
        r.setPadding(dp(a, 3), dp(a, 6), dp(a, 3), dp(a, 6));
        r.setBackgroundColor(0x00000000);
        LinearLayout tx = ui.vbox();
        tx.addView(ui.text(Lang.t(name), 12.2f, ui.TEXT, true));
        TextView st = ui.text(Lang.t(state), 10.2f, ui.MUTED, false);
        tx.addView(st, ui.margins(0, 1, 0, 0));
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) {
            LinearLayout.LayoutParams rl = right instanceof KxSwitch
                    ? new LinearLayout.LayoutParams(dp(a, 44), dp(a, 26))
                    : new LinearLayout.LayoutParams(dp(a, 68), dp(a, 31));
            rl.leftMargin = dp(a, 8);
            r.addView(right, rl);
        }
        if (card.getChildCount() > 1) {
            View divider = new View(a);
            divider.setBackgroundColor(KxUi.alpha(ui.LINE, 0.85f));
            card.addView(divider, new LinearLayout.LayoutParams(-1, Math.max(1, dp(a, 1))));
        }
        card.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return st;
    }

    private static TextView btn(Activity a, KxUi ui, String t, boolean danger, View.OnClickListener l) {
        TextView b = ui.single(Lang.t(t), 11.5f, danger ? 0xFFFFB3BB : ui.TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(danger ? ui.rect(KxUi.mix(0xFFB0293A, ui.BG2, 0.22f), 10, 0xFF7A3340) : ui.rect(ui.PANEL, 10, ui.LINE));
        b.setOnClickListener(l);
        return b;
    }

    /** Sakelar pil 50×30 seperti #setAuto / #setLg di index. */
    public static final class KxSwitch extends View {
        private boolean on;
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int accent, track;
        KxSwitch(Activity a, boolean on, int accent, int track) { super(a); this.on = on; this.accent = accent; this.track = track; }
        void set(boolean v) { on = v; invalidate(); }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float w = getWidth(), h = getHeight(), r = h / 2f;
            p.setColor(on ? accent : track);
            c.drawRoundRect(0, 0, w, h, r, r, p);
            p.setColor(0xFFFFFFFF);
            float k = h * 0.4f;
            c.drawCircle(on ? w - r : r, r, k, p);
        }
    }

    private static View slider(Activity a, KxUi ui, final SharedPreferences sp, final String key, String label,
                               final int min, final int max, int def, final String unit, final Runnable after) {
        LinearLayout c = ui.vbox();
        LinearLayout r = ui.hbox();
        r.addView(ui.text(Lang.t(label), 12.5f, ui.MUTED, false), new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView val = ui.text(sp.getInt(key, def) + unit, 12.5f, ui.ACCENT, true);
        r.addView(val);
        c.addView(r, ui.margins(0, 8, 0, 2));
        SeekBar sb = new SeekBar(a);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, Math.min(max - min, sp.getInt(key, def) - min)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                val.setText((v + min) + unit);
                sp.edit().putInt(key, v + min).apply();
                if (after != null) after.run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        c.addView(sb, new LinearLayout.LayoutParams(-1, dp(a, 27)));
        return c;
    }

    // ------------------------------------------------------------------ ⚙ PENGATURAN

    public static void showSettings(final Activity a, final KxUi ui, View anchor, final Nav nav) {
        final LinearLayout card = frame(a, ui, anchor);
        title(a, ui, card, "Pengaturan");
        boolean inst = KxMusicOverlay.installed(a);
        row(a, ui, card, "Pemutar musik", inst ? "Terpasang" : "Belum terpasang",
                btn(a, ui, inst ? "Copot" : "Pasang", inst, v -> {
                    KxMusicOverlay.setInstalled(a, !KxMusicOverlay.installed(a));
                    showSettings(a, ui, anchor, nav);
                }));
        if (inst) {
            boolean dv = KxMusicOverlay.discShown(a);
            row(a, ui, card, "Piringan musik", dv ? "Tampil · hilang saat tombol Stop ditekan" : "Disembunyikan · muncul lagi saat musik diputar",
                    btn(a, ui, dv ? "Sembunyikan" : "Tampilkan", false, v -> {
                        KxMusicOverlay.setDiscShown(a, !KxMusicOverlay.discShown(a));
                        showSettings(a, ui, anchor, nav);
                    }));
            // Index: pengaturan auto-play saat aplikasi dibuka khusus VIP.
            if (VipStatus.active(a)) {
                SharedPreferences musicPrefs = a.getSharedPreferences("keeyx_native_music", 0);
                boolean autoPlay = musicPrefs.getBoolean("auto_play_on_launch", true);
                row(a, ui, card, "Putar otomatis saat app dibuka",
                        autoPlay ? "Aktif · lanjutkan playlist lokal" : "Mati",
                        btn(a, ui, autoPlay ? "Matikan" : "Aktifkan", false, v -> {
                            boolean next = !musicPrefs.getBoolean("auto_play_on_launch", true);
                            musicPrefs.edit().putBoolean("auto_play_on_launch", next).apply();
                            showSettings(a, ui, anchor, nav);
                        }));
            }
            // .setmb "Tombol musik": ukuran & bagian terlihat
            LinearLayout mb = ui.vbox();
            mb.setPadding(dp(a, 9), dp(a, 7), dp(a, 9), dp(a, 8));
            mb.setBackground(ui.rect(ui.BG2, 10, ui.LINE));
            mb.addView(ui.text(Lang.t("Tombol musik"), 12, ui.TEXT, true));
            SharedPreferences mp = a.getSharedPreferences(KxMusicOverlay.POS, 0);
            mb.addView(slider(a, ui, mp, "size", "Ukuran tombol musik", 60, 160, 100, "%", null));
            mb.addView(slider(a, ui, mp, "show", "Bagian yang terlihat", 30, 100, 100, "%", null));
            card.addView(mb, ui.margins(0, 8, 0, 0));
            final KxSwitch out = new KxSwitch(a, KxMusicBubble.enabled(a) && KxMusicBubble.permitted(a), ui.ACCENT, KxUi.alpha(ui.TEXT, 0.22f));
            out.setOnClickListener(v -> {
                boolean now = !(KxMusicBubble.enabled(a) && KxMusicBubble.permitted(a));
                KxMusicBubble.setEnabled(a, now);
                if (now && !KxMusicBubble.permitted(a)) {
                    try {
                        a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + a.getPackageName())));
                    } catch (RuntimeException ignored) { }
                }
                out.set(now);
            });
            row(a, ui, card, "Musik di luar KeeyX", "Piringan melayang di atas aplikasi lain", out);
        }
        row(a, ui, card, "Bahasa", Lang.current().equals("id") ? "Indonesia" : KeeyXLocale.displayName(KeeyXLocale.getTag(a)),
                btn(a, ui, "Pilih", false, v -> { close(); nav.languagePicker(); }));
        // Index setNt: native Android notification permission/status, used by media controls.
        boolean notificationsOn = true;
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) a.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
            notificationsOn = nm != null && nm.areNotificationsEnabled();
        } catch (RuntimeException ignored) { }
        final boolean notifAllowed = notificationsOn;
        row(a, ui, card, "Notifikasi musik", notifAllowed ? "Diizinkan" : "Belum diizinkan · kontrol musik mungkin tidak tampil",
                btn(a, ui, notifAllowed ? "Pengaturan" : "Izinkan", !notifAllowed, v -> {
                    close();
                    if (android.os.Build.VERSION.SDK_INT >= 33
                            && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7314);
                    } else {
                        try {
                            android.content.Intent i = new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                            i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, a.getPackageName());
                            a.startActivity(i);
                        } catch (RuntimeException ignored) { }
                    }
                }));
        row(a, ui, card, "Tombol volume", VolumeService.wanted(a) ? "Aktif" : "Mati",
                btn(a, ui, "Atur", false, v -> { close(); nav.openPage("settings", "Tombol volume"); }));
        row(a, ui, card, "Pengaturan lainnya", "Save, VIP, akun, tema, musik",
                btn(a, ui, "Buka", false, v -> { close(); nav.openPage("settings", null); }));
    }

    // ------------------------------------------------------------------ 💧 MODE TAMPILAN

    public static void showGlass(final Activity a, final KxUi ui, final View anchor, final Nav nav) {
        final LinearLayout card = frame(a, ui, anchor);
        TextView h = ui.text(Lang.t("Mode tampilan"), 15, ui.TEXT, true);
        card.addView(h, ui.margins(0, 0, 0, 6));
        final SharedPreferences gp = a.getSharedPreferences(GameShell.PREFS, 0);
        final boolean on = gp.getBoolean("glass", false);
        // .glseg: pil berisi dua tombol, yang aktif bergradasi aksen
        LinearLayout seg = ui.hbox();
        seg.setPadding(dp(a, 4), dp(a, 4), dp(a, 4), dp(a, 4));
        seg.setBackground(ui.rect(0x14FFFFFF, 99, 0));
        String[] opts = {"Biasa", "Transparan"};
        for (int i = 0; i < 2; i++) {
            final boolean wantGlass = i == 1;
            boolean act = wantGlass == on;
            TextView b = ui.single(Lang.t(opts[i]), 13, act ? 0xFFFFFFFF : ui.MUTED, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(a, 8), 0, dp(a, 8));
            if (act) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{ui.ACCENT, ui.ACCENT2});
                g.setCornerRadius(dp(a, 99));
                b.setBackground(g);
            }
            b.setOnClickListener(v -> {
                if (wantGlass == gp.getBoolean("glass", false)) return;
                gp.edit().putBoolean("glass", wantGlass).apply();
                close();
                nav.openPage(null, null); // bangun ulang kerangka (wallpaper on/off)
                a.getWindow().getDecorView().post(() -> showGlass(a, ui, null, nav));
            });
            seg.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        card.addView(seg, ui.margins(0, 0, 0, 4));
        LinearLayout c = ui.vbox();
        c.addView(slider(a, ui, gp, "glass_t", "Transparansi", 0, 85, 45, "%", nav::refreshBackground));
        c.addView(slider(a, ui, gp, "glass_d", "Gelap", 0, 90, 0, "%", nav::refreshBackground));
        if (!on) { c.setAlpha(0.4f); setEnabledAll(c, false); }
        card.addView(c);
    }

    private static void setEnabledAll(View v, boolean e) {
        v.setEnabled(e);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) setEnabledAll(((ViewGroup) v).getChildAt(i), e);
    }
}
