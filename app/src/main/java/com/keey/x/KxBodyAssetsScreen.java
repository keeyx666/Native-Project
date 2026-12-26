package com.keey.x;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/** Theme-aware native UI for downloading and verifying the Body Global Model v11 source pack. */
public final class KxBodyAssetsScreen {
    private KxBodyAssetsScreen() { }

    public static View build(Activity activity, KxUi ui) {
        final int pad = dp(activity, 16);
        final boolean sourceAvailable = KxBodyV11AssetDownloader.isAvailable();
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(ui.BG);
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(pad, pad, pad, pad);
        scroll.addView(page);

        TextView eyebrow = text(activity, "KEEYX ASSET LIBRARY", 11, ui.ACCENT, true);
        page.addView(eyebrow);
        TextView heading = text(activity, "Paket aset pemain", 23, ui.TEXT, true);
        LinearLayout.LayoutParams headingLp = margins(pad / 3, 0, 0, pad / 3);
        page.addView(heading, headingLp);
        TextView intro = text(activity,
                "Unduh paket Body Global Model v11. File disimpan di ruang privat KeeyX dan diperiksa sebelum dinyatakan valid.",
                13, ui.MUTED, false);
        page.addView(intro, margins(0, 0, 0, pad));

        LinearLayout previewCard = new LinearLayout(activity);
        previewCard.setOrientation(LinearLayout.VERTICAL);
        previewCard.setPadding(pad, pad, pad, pad);
        previewCard.setBackground(panel(ui));
        page.addView(previewCard, margins(0, 0, 0, pad));

        previewCard.addView(text(activity, "PES 2018 • PLAYER 100117 • UNIFORM STACK + FACE/HAIR PREVIEW", 13, ui.TEXT, true));
        previewCard.addView(text(activity,
                "Rakitan diagnostik dari shirt_in DT32, pants_014 DT35 sebagai celana dasar, pants_in_sub, socks_long, mesh lengan asli, serta FACE/HAIR Player Appearance 100117. Celana dasar sudah cocok bind-pose dengan celana sub. Warna kit masih placeholder tanpa atlas klub; lengan berhenti di pergelangan dan boots belum ada. Unduh GLB lalu pilih dari perangkat untuk membukanya di renderer 3D.",
                12, ui.MUTED, false), margins(0, dp(activity, 7), 0, dp(activity, 5)));
        previewCard.addView(text(activity, KxPes18Player100117Preview.statusDescription(),
                11, ui.MUTED, false), margins(0, 0, 0, pad / 2));

        Button preview = new Button(activity);
        preview.setAllCaps(false);
        preview.setTextSize(14);
        preview.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        preview.setTextColor(ui.TEXT);
        preview.setBackground(buttonBg(ui));
        preview.setPadding(pad, dp(activity, 11), pad, dp(activity, 11));
        preview.setText(Lang.t("Pilih GLB skinned • Buka preview 3D"));
        preview.setOnClickListener(v -> {
            try {
                KxPes18Player100117Preview.pickAndPreview(activity);
            } catch (RuntimeException error) {
                KxToast.make(activity, "Pemilih GLB tidak tersedia: " + error.getMessage(), android.widget.Toast.LENGTH_LONG).show();
            }
        });
        previewCard.addView(preview, margins(0, 0, 0, 0));

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(panel(ui));
        page.addView(card);

        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(activity, "BODY GLOBAL MODEL", 13, ui.TEXT, true);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView version = text(activity, "V11", 12, ui.ACCENT, true);
        version.setPadding(dp(activity, 10), dp(activity, 6), dp(activity, 10), dp(activity, 6));
        version.setBackground(chip(ui));
        top.addView(version);
        card.addView(top);

        TextView filename = text(activity, KxBodyV11AssetDownloader.FILE_NAME, 12, ui.MUTED, false);
        card.addView(filename, margins(0, pad / 2, 0, 0));
        TextView size = text(activity, sourceAvailable ? "Ukuran paket: 59,6 MB" : "Arsip sumber tidak tercantum pada Release aktif.", 12, ui.MUTED, false);
        card.addView(size, margins(0, dp(activity, 5), 0, pad));

        ProgressBar progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
            progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(ui.LINE));
        }
        card.addView(progress, new LinearLayout.LayoutParams(-1, dp(activity, 7)));

        TextView status = text(activity, "Memeriksa status paket…", 12, ui.MUTED, false);
        card.addView(status, margins(0, dp(activity, 10), 0, 0));

        Button action = new Button(activity);
        action.setAllCaps(false);
        action.setTextSize(14);
        action.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        action.setTextColor(ui.TEXT);
        action.setBackground(buttonBg(ui));
        action.setPadding(pad, dp(activity, 11), pad, dp(activity, 11));
        card.addView(action, margins(0, pad, 0, 0));

        TextView integrity = text(activity,
                "Keamanan: ukuran dan SHA-256 wajib cocok. Arsip yang tidak cocok akan ditolak.",
                11, ui.MUTED, false);
        page.addView(integrity, margins(dp(activity, 2), pad, dp(activity, 2), 0));
        TextView note = text(activity,
                sourceAvailable
                        ? "Catatan: status Terverifikasi berarti arsip sumber sudah utuh. Belum berarti model sudah dirakit, dipasang ke game, atau lulus uji deformasi pemain."
                        : "Arsip sumber New.Body.Global.Model.v11.zip saat ini tidak ada di Release. Jangan mengunduh file dengan tautan lama; file CPK aktif tersedia melalui Pengaturan > Aset Release v11.",
                11, ui.MUTED, false);
        note.setPadding(pad, pad, pad, pad);
        note.setBackground(panel(ui));
        page.addView(note, margins(0, pad, 0, 0));

        Runnable showCachedState = () -> {
            boolean verified = KxBodyV11AssetDownloader.isVerified(activity);
            if (verified) {
                File f = KxBodyV11AssetDownloader.getArchive(activity);
                progress.setProgress(1000);
                status.setText(Lang.t("Terverifikasi • ") + readable(f.length()));
                action.setText(Lang.t("Paket sudah tersedia"));
                action.setEnabled(false);
                action.setAlpha(0.65f);
            } else if (!sourceAvailable) {
                progress.setProgress(0);
                status.setText(Lang.t("Arsip sumber tidak tersedia pada Release aktif."));
                action.setText(Lang.t("Belum tersedia"));
                action.setEnabled(false);
                action.setAlpha(0.55f);
            } else {
                progress.setProgress(0);
                status.setText(Lang.t("Belum diunduh atau belum terverifikasi."));
                action.setText(Lang.t("Unduh Body v11"));
                action.setEnabled(true);
                action.setAlpha(1f);
            }
        };
        action.setOnClickListener(v -> {
            action.setEnabled(false);
            action.setText(Lang.t("Mengunduh…"));
            status.setText(Lang.t("Menghubungkan ke GitHub Release…"));
            progress.setProgress(0);
            KxBodyV11AssetDownloader.download(activity, new KxBodyV11AssetDownloader.Listener() {
                @Override public void onProgress(long done, long total) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    int pct = (int) Math.min(1000, done * 1000L / Math.max(1L, total));
                    progress.setProgress(pct);
                    status.setText(String.format(Locale.ROOT, Lang.t("Mengunduh • %s / %s"), readable(done), readable(total)));
                }
                @Override public void onComplete(File archive) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    progress.setProgress(1000);
                    status.setText(Lang.t("Terverifikasi • ") + readable(archive.length()));
                    action.setText(Lang.t("Paket sudah tersedia"));
                    action.setEnabled(false);
                    action.setAlpha(0.65f);
                }
                @Override public void onError(String message) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    status.setText(Lang.t("Unduhan gagal: ") + message);
                    action.setText(Lang.t("Coba lagi"));
                    action.setEnabled(true);
                    action.setAlpha(1f);
                }
            });
        });
        showCachedState.run();
        return scroll;
    }

    private static TextView text(Activity a, String value, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(Lang.t(value)); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private static GradientDrawable panel(KxUi ui) {
        GradientDrawable d = new GradientDrawable(); d.setColor(ui.PANEL);
        d.setCornerRadius( dpFloat(ui, 15) ); d.setStroke(1, ui.LINE); return d;
    }
    private static GradientDrawable chip(KxUi ui) {
        GradientDrawable d = new GradientDrawable(); d.setColor(KxUi.alpha(ui.ACCENT, 0.14f));
        d.setCornerRadius(dpFloat(ui, 18)); d.setStroke(1, KxUi.alpha(ui.ACCENT, 0.45f)); return d;
    }
    private static GradientDrawable buttonBg(KxUi ui) {
        GradientDrawable d = new GradientDrawable(); d.setColor(ui.ACCENT);
        d.setCornerRadius(dpFloat(ui, 12)); return d;
    }
    private static float dpFloat(KxUi ui, int value) { return value * ui.density; }
    private static int dp(Activity a, int value) { return Math.round(value * a.getResources().getDisplayMetrics().density); }
    private static LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.leftMargin=l; p.topMargin=t; p.rightMargin=r; p.bottomMargin=b; return p;
    }
    private static String readable(long bytes) { return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0); }
}
