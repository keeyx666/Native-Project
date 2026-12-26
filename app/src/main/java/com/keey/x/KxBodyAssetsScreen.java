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
        TextView size = text(activity, "Ukuran paket: 59,6 MB", 12, ui.MUTED, false);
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
                "Catatan: status Terverifikasi berarti arsip sumber sudah utuh. Belum berarti model sudah dirakit, dipasang ke game, atau lulus uji deformasi pemain.",
                11, ui.MUTED, false);
        note.setPadding(pad, pad, pad, pad);
        note.setBackground(panel(ui));
        page.addView(note, margins(0, pad, 0, 0));
        page.addView(buildFaceAnimationSourceCard(activity, ui), margins(0, pad, 0, 0));

        Runnable showCachedState = () -> {
            boolean verified = KxBodyV11AssetDownloader.isVerified(activity);
            if (verified) {
                File f = KxBodyV11AssetDownloader.getArchive(activity);
                progress.setProgress(1000);
                status.setText("Terverifikasi • " + readable(f.length()));
                action.setText("Paket sudah tersedia");
                action.setEnabled(false);
                action.setAlpha(0.65f);
            } else {
                progress.setProgress(0);
                status.setText("Belum diunduh atau belum terverifikasi.");
                action.setText("Unduh Body v11");
                action.setEnabled(true);
                action.setAlpha(1f);
            }
        };
        action.setOnClickListener(v -> {
            action.setEnabled(false);
            action.setText("Mengunduh…");
            status.setText("Menghubungkan ke GitHub Release…");
            progress.setProgress(0);
            KxBodyV11AssetDownloader.download(activity, new KxBodyV11AssetDownloader.Listener() {
                @Override public void onProgress(long done, long total) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    int pct = (int) Math.min(1000, done * 1000L / Math.max(1L, total));
                    progress.setProgress(pct);
                    status.setText(String.format(Locale.ROOT, "Mengunduh • %s / %s", readable(done), readable(total)));
                }
                @Override public void onComplete(File archive) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    progress.setProgress(1000);
                    status.setText("Terverifikasi • " + readable(archive.length()));
                    action.setText("Paket sudah tersedia");
                    action.setEnabled(false);
                    action.setAlpha(0.65f);
                }
                @Override public void onError(String message) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    status.setText("Unduhan gagal: " + message);
                    action.setText("Coba lagi");
                    action.setEnabled(true);
                    action.setAlpha(1f);
                }
            });
        });
        showCachedState.run();
        return scroll;
    }


    private static View buildFaceAnimationSourceCard(Activity activity, KxUi ui) {
        final int pad = dp(activity, 16);
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(panel(ui));
        card.addView(text(activity, "PES2018 X360 FACE ANIMATION", 13, ui.TEXT, true));
        card.addView(text(activity,
                "181 klip wajah • 166 Base + 15 Add • 31 tulang • FRIG 32 unit / 59 channel",
                12, ui.MUTED, false), margins(0, dp(activity, 7), 0, 0));
        card.addView(text(activity, "dt13_x36.cpk • 24,2 MiB", 12, ui.MUTED, false),
                margins(0, dp(activity, 5), 0, pad));

        ProgressBar progress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
            progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(ui.LINE));
        }
        card.addView(progress, new LinearLayout.LayoutParams(-1, dp(activity, 7)));
        TextView status = text(activity, "Memeriksa source DT13…", 12, ui.MUTED, false);
        card.addView(status, margins(0, dp(activity, 10), 0, 0));
        Button action = new Button(activity);
        action.setAllCaps(false);
        action.setTextSize(14);
        action.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        action.setTextColor(ui.TEXT);
        action.setBackground(buttonBg(ui));
        action.setPadding(pad, dp(activity, 11), pad, dp(activity, 11));
        card.addView(action, margins(0, pad, 0, 0));
        card.addView(text(activity,
                "Paket sumber ringkas berisi 181 klip GANI, kedua ASK, dan FRIG. Playback pertandingan tetap terkunci sampai skin tulang wajah dan transform mesh dipasang serta tervalidasi.",
                11, ui.MUTED, false), margins(0, dp(activity, 9), 0, 0));

        Runnable refresh = () -> {
            if (KxPes18X360FaceAnimationSource.isSourceVerified(activity)) {
                File file = KxPes18X360FaceAnimationSource.sourceArchive(activity);
                progress.setProgress(1000);
                status.setText("Source terverifikasi • " + readable(file.length()));
                action.setText("Source sudah tersedia");
                action.setEnabled(false);
                action.setAlpha(0.65f);
            } else {
                progress.setProgress(0);
                status.setText("Belum diunduh atau SHA-256 belum terverifikasi.");
                action.setText("Unduh source DT13");
                action.setEnabled(true);
                action.setAlpha(1f);
            }
        };
        action.setOnClickListener(v -> {
            action.setEnabled(false);
            action.setText("Mengunduh…");
            status.setText("Menghubungkan ke GitHub Release…");
            progress.setProgress(0);
            KxPes18X360FaceAnimationSource.download(activity, new ReleaseAssetManager.Listener() {
                @Override public void onProgress(ReleaseAssetManager.Asset asset, long done, long total) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    int pct = (int) Math.min(1000, done * 1000L / Math.max(1L, total));
                    progress.setProgress(pct);
                    status.setText(String.format(Locale.ROOT, "Mengunduh • %s / %s",
                            readable(done), readable(total)));
                }
                @Override public void onComplete(ReleaseAssetManager.Asset asset, File file) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    progress.setProgress(1000);
                    status.setText("Source terverifikasi • " + readable(file.length()));
                    action.setText("Source sudah tersedia");
                    action.setEnabled(false);
                    action.setAlpha(0.65f);
                }
                @Override public void onError(ReleaseAssetManager.Asset asset, String message) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    status.setText("Unduhan gagal: " + message);
                    action.setText("Coba lagi");
                    action.setEnabled(true);
                    action.setAlpha(1f);
                }
            });
        });
        refresh.run();

        card.addView(text(activity, "PAKET KLIP GANI • 1,9 MiB", 12, ui.TEXT, true),
                margins(0, dp(activity, 18), 0, 0));
        ProgressBar packProgress = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        packProgress.setMax(1000);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            packProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.ACCENT));
            packProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(ui.LINE));
        }
        card.addView(packProgress, margins(0, dp(activity, 8), 0, 0));
        TextView packStatus = text(activity, "Memeriksa paket 181 klip…", 12, ui.MUTED, false);
        card.addView(packStatus, margins(0, dp(activity, 8), 0, 0));
        Button packAction = new Button(activity);
        packAction.setAllCaps(false);
        packAction.setTextSize(14);
        packAction.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        packAction.setTextColor(ui.TEXT);
        packAction.setBackground(buttonBg(ui));
        packAction.setPadding(pad, dp(activity, 11), pad, dp(activity, 11));
        card.addView(packAction, margins(0, dp(activity, 8), 0, 0));
        Runnable refreshPack = () -> {
            if (KxPes18X360FaceAnimationSource.isRuntimePackVerified(activity)) {
                File file = KxPes18X360FaceAnimationSource.runtimePackArchive(activity);
                packProgress.setProgress(1000);
                packStatus.setText("Paket klip terverifikasi • " + readable(file.length()));
                packAction.setText("Paket klip sudah tersedia");
                packAction.setEnabled(false);
                packAction.setAlpha(0.65f);
            } else {
                packProgress.setProgress(0);
                packStatus.setText("Belum diunduh atau SHA-256 belum terverifikasi.");
                packAction.setText("Unduh 181 klip GANI + rig");
                packAction.setEnabled(true);
                packAction.setAlpha(1f);
            }
        };
        packAction.setOnClickListener(v -> {
            packAction.setEnabled(false);
            packAction.setText("Mengunduh…");
            packStatus.setText("Menghubungkan ke GitHub Release…");
            packProgress.setProgress(0);
            KxPes18X360FaceAnimationSource.downloadRuntimePack(activity, new ReleaseAssetManager.Listener() {
                @Override public void onProgress(ReleaseAssetManager.Asset asset, long done, long total) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    packProgress.setProgress((int) Math.min(1000, done * 1000L / Math.max(1L, total)));
                    packStatus.setText(String.format(Locale.ROOT, "Mengunduh • %s / %s", readable(done), readable(total)));
                }
                @Override public void onComplete(ReleaseAssetManager.Asset asset, File file) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    packProgress.setProgress(1000);
                    packStatus.setText("Paket klip terverifikasi • " + readable(file.length()));
                    packAction.setText("Paket klip sudah tersedia");
                    packAction.setEnabled(false);
                    packAction.setAlpha(0.65f);
                }
                @Override public void onError(ReleaseAssetManager.Asset asset, String message) {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    packStatus.setText("Unduhan gagal: " + message);
                    packAction.setText("Coba lagi");
                    packAction.setEnabled(true);
                    packAction.setAlpha(1f);
                }
            });
        });
        refreshPack.run();
        return card;
    }

    private static TextView text(Activity a, String value, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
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
