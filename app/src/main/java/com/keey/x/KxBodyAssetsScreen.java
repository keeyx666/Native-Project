package com.keey.x;

import android.app.Activity;
import android.content.res.ColorStateList;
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
        final KxDesignSystem design = ui.design();
        final int pad = ui.dp(KxDesignSystem.PAGE_GUTTER);
        LinearLayout page = design.page(true);
        ScrollView scroll = design.scroll(page, true);
        scroll.setBackground(ui.pageBackground());

        TextView eyebrow = design.eyebrow("KEEYX ASSET LIBRARY");
        page.addView(eyebrow);
        TextView heading = design.title("Paket aset pemain");
        LinearLayout.LayoutParams headingLp = margins(pad / 3, 0, 0, pad / 3);
        page.addView(heading, headingLp);
        TextView intro = design.text(
                "Unduh paket Body Global Model v11. File disimpan di ruang privat KeeyX dan diperiksa sebelum dinyatakan valid.",
                13, ui.MUTED, false);
        page.addView(intro, margins(0, 0, 0, pad));

        LinearLayout card = design.card();
        page.addView(card);

        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = design.text("BODY GLOBAL MODEL", 13, ui.TEXT, true);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView version = design.chip("V11", ui.ACCENT, KxUi.alpha(ui.ACCENT, 0.14f));
        top.addView(version);
        card.addView(top);

        TextView filename = design.text(KxBodyV11AssetDownloader.FILE_NAME, 12, ui.MUTED, false);
        card.addView(filename, margins(0, pad / 2, 0, 0));
        TextView size = design.text("Ukuran paket: 59,6 MB", 12, ui.MUTED, false);
        card.addView(size, margins(0, ui.dp(5), 0, pad));

        ProgressBar progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            progress.setProgressTintList(ColorStateList.valueOf(ui.ACCENT));
            progress.setProgressBackgroundTintList(ColorStateList.valueOf(ui.LINE));
        }
        card.addView(progress, new LinearLayout.LayoutParams(-1, ui.dp(7)));

        TextView status = design.text("Memeriksa status paket…", 12, ui.MUTED, false);
        card.addView(status, margins(0, ui.dp(10), 0, 0));

        Button action = design.button("Unduh Body v11", true);
        card.addView(action, margins(0, pad, 0, 0));

        TextView integrity = design.text(
                "Keamanan: ukuran dan SHA-256 wajib cocok. Arsip yang tidak cocok akan ditolak.",
                11, ui.MUTED, false);
        page.addView(integrity, margins(ui.dp(2), pad, ui.dp(2), 0));
        TextView note = design.text(
                "Catatan: status Terverifikasi berarti arsip sumber sudah utuh. Belum berarti model sudah dirakit, dipasang ke game, atau lulus uji deformasi pemain.",
                11, ui.MUTED, false);
        note.setPadding(0, ui.dp(8), 0, 0);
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
                    status.setText(String.format(Locale.ROOT, Lang.t("Mengunduh • %s / %s"),
                            readable(done), readable(total)));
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

    private static LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.leftMargin = l;
        p.topMargin = t;
        p.rightMargin = r;
        p.bottomMargin = b;
        return p;
    }

    private static String readable(long bytes) {
        return String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0);
    }
}
