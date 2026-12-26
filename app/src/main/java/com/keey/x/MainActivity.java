package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.animation.Animation;
import android.view.animation.LinearInterpolator;
import android.view.animation.RotateAnimation;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ArrayAdapter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.Editable;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.content.ClipData;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;
import org.json.JSONArray;


import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.GZIPOutputStream;

/** Native Android entry point. The native workflow supports .Xsave import/export. */
public final class MainActivity extends Activity {
    @Override protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(KeeyXLocale.wrap(newBase));
        CrashLog.install(newBase);
    }
    // Warna mengikuti tema klub (ThemeManager). Nilai awal = tampilan bawaan KeeyX native.
    private int BG = ThemeManager.defaultPalette().bg;
    private int PANEL = ThemeManager.defaultPalette().card;
    private int TEXT = ThemeManager.defaultPalette().tx;
    private int MUTED = ThemeManager.defaultPalette().mut;
    private int ACCENT = ThemeManager.defaultPalette().ac;
    private int ACCENT2 = ThemeManager.defaultPalette().ac2;
    private int LINE = ThemeManager.defaultPalette().line;
    private static final String PREFS = "keeyx_prefs";
    private static final String PREF_THEME_PICKS = "kx_thc";   // JSON {idKlub: "#rrggbb"}, sama dengan baseline
    private static final String PREF_LAST_TEAM = "kx_last_team"; // klub terakhir, sama fungsinya dengan kx_last
    private static final int REQUEST_OPEN_SAVE = 4101;
    private static final int REQUEST_EXPORT_SAVE = 4102;
    private static final int REQUEST_MUSIC_FILES = 4103;
    private static final int REQUEST_VOLUME_IMAGE = 4131;
    private static final int REQUEST_LEGACY_PLAYLIST = 4104;
    private static final int REQUEST_MOD_TREE = 4105;
    private static final int REQUEST_MOD_ZIP = 4106;
    private static final int REQUEST_PACK_DATA = 4107;
    private static final int REQUEST_PACK_KOMENTATOR = 4108;
    private static final int REQUEST_SAVE_FOLDER = 4109;
    private static final int REQUEST_PES_HYBRID_PREVIEW = 4110;
    private static final int REQUEST_PES_BOOTS_BODY_PREVIEW = 4111;

    private SaveFileCodec.SaveDocument activeSave;
    private volatile SaveFileCodec.SaveDocument pendingCloudRestoreDocument;
    private volatile String pendingCloudRestoreAccount;
    private volatile long pendingCloudRestoreRevision = -1L;
    // Floating in-app music control: deliberately stays inside the app window (no overlay permission).
    private View floatingMusicButton;
    private boolean pendingVolumeMusicPanel;
    private PopupWindow floatingMusicPopup;
    private TextView floatingMusicTitle, floatingMusicState, floatingMusicPlay, floatingMusicMode;
    private ImageView floatingMusicArtwork;
    private String floatingArtworkUri = "";
    private Object floatingArtShown;
    private TextView floatingMusicLyric;
    private int floatingArtworkRequest = 0;
    private SeekBar floatingMusicVolume;
    private Animation floatingDiscAnimation;
    private final Handler floatingMusicHandler = new Handler(Looper.getMainLooper());
    private boolean lastMusicVipState;
    private volatile boolean floatingMusicUiActive;
    private final Runnable floatingMusicPlaybackListener = () -> {
        if (!floatingMusicUiActive || isFinishing() || isDestroyed()) return;
        syncFloatingMusicUi();
    };
    private final Runnable floatingMusicSync = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            boolean vipNow = VipStatus.active(MainActivity.this);
            if (vipNow != lastMusicVipState) {
                lastMusicVipState = vipNow;
                // Entitlement berubah saat aplikasi terbuka: sinkronkan tema, ikon launcher, dan layar aktif.
                applyTheme();
                if (shell != null) shell.refresh();
                if (vipNow) {
                    // Hentikan hanya soundtrack latar lama; pemutar lokal dalam aplikasi tetap memakai engine yang sama.
                    KxBackgroundSoundtrack.stop(MainActivity.this);
                    installFloatingMusicControl();
                } else {
                    // Saat VIP berakhir, cabut overlay/kontrol luar aplikasi tetapi jangan mematikan pemutaran lokal Free.
                    installFloatingMusicControl();
                    KxMusicBubble.update(MainActivity.this);
                }
            }
            syncFloatingMusicUi();
            floatingMusicHandler.postDelayed(this, 1600);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Lang.refresh(this);
        pendingVolumeMusicPanel = getIntent() != null
                && getIntent().getBooleanExtra(VolumeService.EXTRA_OPEN_MUSIC_PANEL, false);
        PlayerNames.init(this);
        applyTheme();
        GameShell.applySavedOrientation(this);
        shell = new GameShell(new GameShell.Host() {
            @Override public Activity activity() { return MainActivity.this; }
            @Override public SaveFileCodec.SaveDocument save() { return activeSave; }
            @Override public int[] colors() { return new int[]{BG, PANEL, TEXT, MUTED, ACCENT, ACCENT2, LINE}; }
            @Override public void installRoot(View root) {
                installingRoot = true;
                try {
                    // Tidak memakai watermark global; watermark VIP hanya pada komponen yang sesuai.
                    setContentView(root);
                } finally { installingRoot = false; }
            }
            @Override public void openSave() { openSavePicker(); }
            @Override public void exportSave() { exportSavePicker(); }
            @Override public void languagePicker() { showLanguagePicker(); }
        });
        screens = new GameScreens(new GameScreens.Host() {
            @Override public Activity activity() { return MainActivity.this; }
            @Override public SaveFileCodec.SaveDocument save() { return activeSave; }
            @Override public boolean offlineCareerActive() { return isOfflineCareerContext(); }
            @Override public void legacy(String key) { openModuleByKey(key); }
            @Override public CareerScreens career() { return MainActivity.this.career(); }
            @Override public void openSave() { openSavePicker(); }
            @Override public void exportSave() { exportSavePicker(); }
            @Override public void pickSaveFolder() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(i, REQUEST_SAVE_FOLDER);
            }
            @Override public void openSaveUri(Uri uri) { importSave(uri); }
            @Override public void pickModTree() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, android.provider.DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents", PesModInstaller.patchDoc(MainActivity.this)));
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                startActivityForResult(i, REQUEST_MOD_TREE);
            }
            @Override public void transferBuy(String id, String name, boolean free) { showTransferCommitDialog(id, name, free); }
            @Override public void transferSell(String id, String name, long clubId, double fee) { showSellPlayerDialog(id, name, clubId, fee); }
            @Override public void languagePicker() { showLanguagePicker(); }
            @Override public void authNotConfigured() { showAuthNotConfigured(); }
            @Override public void vipPayments() { showVipPaymentScreen(); }
            @Override public View walletView() { return buildWalletView(true); }
            @Override public void pickMusicFiles() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*"});
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(i, REQUEST_MUSIC_FILES);
            }
            @Override public NativeCloudSaveApiClient cloudSaveApi() {
                NativeBackendConfig config = NativeBackendConfig.fromBuildConfig();
                if (!config.hasApiEndpoint()) return null;
                if (!KxAccount.hasLogin(MainActivity.this)) return null;
                return new NativeCloudSaveApiClient(config.apiBaseUrl,
                        () -> KxAccount.prepareCloudAccessToken(MainActivity.this));
            }
            @Override public String cloudAccountId() {
                return KxAccount.accountId(MainActivity.this);
            }
            @Override public String prepareCloudAccessToken() {
                return KxAccount.prepareCloudAccessToken(MainActivity.this);
            }
            @Override public NativeCloudSaveCoordinator.SessionSnapshot captureCloudSession() {
                return KxAccount.store(MainActivity.this).capture();
            }
            @Override public boolean isCloudSessionCurrent(NativeCloudSaveCoordinator.SessionSnapshot session) {
                return KxAccount.store(MainActivity.this).isCurrent(session);
            }
            @Override public NativeCloudSaveApiClient cloudSaveApi(String capturedAccessToken) {
                NativeBackendConfig config = NativeBackendConfig.fromBuildConfig();
                if (!config.hasApiEndpoint() || capturedAccessToken == null
                        || capturedAccessToken.trim().isEmpty()) return null;
                return new NativeCloudSaveApiClient(config.apiBaseUrl, () -> capturedAccessToken);
            }
            @Override public boolean isCurrentSave(SaveFileCodec.SaveDocument document, int changeCount) {
                if (Looper.myLooper() == Looper.getMainLooper())
                    return activeSave == document && (document == null || document.changeCount() == changeCount);
                java.util.concurrent.FutureTask<Boolean> check = new java.util.concurrent.FutureTask<>(
                        () -> activeSave == document
                                && (document == null || document.changeCount() == changeCount));
                runOnUiThread(check);
                try { return check.get(5, java.util.concurrent.TimeUnit.SECONDS); }
                catch (Exception unavailable) { return false; }
            }
            @Override public void loadDocument(SaveFileCodec.SaveDocument document) { loadSaveDocument(document); }
            @Override public boolean stageCloudRestore(SaveFileCodec.SaveDocument document, String accountId, long revision) throws Exception {
                if (document == null) return false;
                String snapshot = document.autosaveJsonSnapshot();
                CloudRestoreJournal.stage(getApplicationContext(), accountId, revision, snapshot);
                pendingCloudRestoreDocument = document;
                pendingCloudRestoreAccount = accountId;
                pendingCloudRestoreRevision = revision;
                return true;
            }
            @Override public void clearCloudRestoreStage() {
                if (CloudRestoreJournal.clear(getApplicationContext())) {
                    pendingCloudRestoreDocument = null;
                    pendingCloudRestoreAccount = null;
                    pendingCloudRestoreRevision = -1L;
                }
            }
            @Override public void pickVolumeImage() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("image/*");
                try { startActivityForResult(i, REQUEST_VOLUME_IMAGE); }
                catch (RuntimeException e) { KxToast.make(MainActivity.this, "Pemilih gambar tidak tersedia.", Toast.LENGTH_SHORT).show(); }
            }
            @Override public void pickPlaylistJson() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                startActivityForResult(i, REQUEST_LEGACY_PLAYLIST);
            }
            @Override public void pickDataPack(DataPackManager.Pack pack) { pickDataPackFile(pack); }
            @Override public String clubColor() { long t = currentTeamId(); return t < 0 ? "" : pickedColor(t); }
            @Override public void setClubColor(String hex) {
                long t = currentTeamId();
                if (t < 0) return;
                savePickedColor(t, hex == null ? "" : hex);
                applyTheme();
            }
            @Override public void reapplyTheme() { applyTheme(); }
            @Override public void pickModZip() {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
                startActivityForResult(i, REQUEST_MOD_ZIP);
            }
        }, shell);
        shell.setRenderer(screens);
        VipStatus.setVipScreenOpener(() -> shell.open("settings", "VIP"));
        KxAccount.init(this);
        installFloatingMusicControl();
        KxFps.apply(this);
        // Intro KeeyX.Corp hanya saat app baru dibuka; dialog (Data Pack, laporan crash) menunggu intro selesai.
        Runnable afterIntro = () -> {
            if (isFinishing()) return;
            // Render Beranda setelah intro selesai agar konstruksi layar utama tidak membebani frame splash.
            shell.open(GameShell.startupSection(this), null);
            // Gerbang login: wajib hanya bila server KeeyX sudah dikonfigurasi dan belum ada sesi akun.
            if (KxLoginGate.required(this)) {
                KxLoginGate.show(this, () -> {
                    // Floating controls stay hidden behind the mandatory login gate.
                    installFloatingMusicControl();
                    syncVolumeButton();
                    WhatsNew.showIfNew(this);
                    MusicPlaybackService.autoStartIfEnabled(this);
                    openPendingVolumeMusicPanel();
                });
                return;
            }
            WhatsNew.showIfNew(this);
            MusicPlaybackService.autoStartIfEnabled(this);
            openPendingVolumeMusicPanel();
            // Data Pack & Mod PES dihapus dari aplikasi (1.0.0): tidak ada lagi pop-up unduh komentator.
        };
        // Laporan crash sesi sebelumnya ditampilkan LEBIH DULU (sebelum intro), supaya tetap bisa dibaca
        // walau aplikasi tertutup lagi di akhir intro.
        CrashLog.showIfAny(this);
        if (state == null) KxSplash.show(this, afterIntro); else afterIntro.run();
    }

    private GameShell shell;
    private GameScreens screens;
    private boolean installingRoot;
    private CareerScreens career;

    /** Prevent Offline editors from being reached while an Online competition surface is active. */
    private boolean isOfflineCareerContext() {
        if (activeSave == null) return false;
        if (shell == null) return true;
        String section = shell.section();
        String tab = shell.tab();
        return !("league".equals(section) || "majesty".equals(section)
                || ("home".equals(section) && "Online".equals(tab)));
    }

    private CareerScreens career() {
        if (career == null) {
            career = new CareerScreens(new CareerScreens.Host() {
                @Override public Activity activity() { return MainActivity.this; }
                @Override public SaveFileCodec.SaveDocument save() { return activeSave; }
                @Override public boolean offlineCareerActive() { return isOfflineCareerContext(); }
                @Override public int[] colors() { return new int[]{BG, PANEL, TEXT, MUTED, ACCENT, ACCENT2, LINE}; }
                @Override public void goHome() { showHome(); }
                @Override public void openModule(String module) { openModuleByKey(module); }
                @Override public void loadDocument(SaveFileCodec.SaveDocument document) { loadSaveDocument(document); }
                @Override public void refreshCurrent() { if (shell != null) shell.refresh(); }
                @Override public boolean embedded() { return shell != null; }
            });
        }
        return career;
    }

    private void showHome() {
        if (shell != null) shell.open("home", null);
    }

    /**
     * Semua layar (baru maupun lama) tampil di dalam kerangka game: rail/tab/bilah atas tetap ada,
     * hanya area konten yang berganti.
     */
    @Override public void setContentView(View view) {
        if (shell != null && !installingRoot && view != null && view != shell.root()) {
            if (career != null && !CareerScreens.TAG.equals(view.getTag())) career.clearBack();
            shell.showExternal(view);
            return;
        }
        super.setContentView(view);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(VolumeService.EXTRA_OPEN_MUSIC_PANEL, false)) {
            pendingVolumeMusicPanel = true;
            getWindow().getDecorView().post(this::openPendingVolumeMusicPanel);
        }
    }

    private void openPendingVolumeMusicPanel() {
        if (!pendingVolumeMusicPanel || isFinishing() || shell == null || shell.root() == null) return;
        pendingVolumeMusicPanel = false;
        if (!VipStatus.active(this)) {
            showMusicScreen();
            return;
        }
        installFloatingMusicControl();
        if (musicOverlay != null) musicOverlay.showFullPlayer();
        else toggleFloatingMusicPopup();
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (shell != null) shell.onConfigurationChanged();
        if (career != null) career.onConfigurationChanged();
        if (floatingMusicPopup != null && floatingMusicPopup.isShowing()) floatingMusicPopup.dismiss();
        if (floatingMusicButton != null) floatingMusicButton.post(this::positionFloatingMusic);
    }

    @Override public void onBackPressed() { if (KxLoginGate.showing(this)) { moveTaskToBack(true); return; }
        if (KxPanels.close()) return;
        if (musicOverlay != null && musicOverlay.handleBack()) return;
        if (career != null && career.handleBack()) return;
        if (shell != null && shell.handleBack()) return;
        super.onBackPressed();
    }

    /** Membuka modul berdasarkan kunci (dipakai layar karier & tab kerangka game). */
    private void openModuleByKey(String key) {
        switch (key) {
            case "players": if (shell != null) shell.open("players", "Pemain"); else career().showPlayers(); break;
            case "pitch": if (shell != null) shell.open("club", "Skuad"); else career().showPitch(); break;
            case "squad": if (shell != null) shell.open("editor", "Formasi"); else showSquadScreen(); break;
            case "league": if (shell != null) shell.open("season", "Liga"); else showClubLeagueScreen(); break;
            case "money":
            case "finance": if (shell != null) shell.open("finance", "Ikhtisar"); else showFinanceScreen(); break;
            case "transfer": if (shell != null) shell.open("transfer", "Pasar"); else showTransferScreen(); break;
            case "contract": if (shell != null) shell.open("club", "Kontrak"); else showContractScreen(); break;
            case "coach": if (shell != null) shell.open("coach", "Profil"); else career().showCoach(); break;
            case "history": if (shell != null) shell.open("hist", "Riwayat"); else career().showHistory(); break;
            case "music":
                if (shell != null) shell.open("settings", "Musik");
                else { installFloatingMusicControl(); if (musicOverlay != null) musicOverlay.toggle(); }
                break;
            case "theme": if (shell != null) shell.open("settings", "Tema"); else showThemeScreen(); break;
            case "settings": if (shell != null) shell.open("settings", "Umum"); else showSettingsScreen(); break;
            case "account": if (shell != null) shell.open("settings", "Akun"); else showAccountScreen(); break;
            case "wallet": if (shell != null) shell.open("settings", "Wallet"); else showWalletScreen(); break;
            case "vip": if (shell != null) shell.open("settings", "VIP"); break;
            default: showHome(); break;
        }
    }

    /** Account screen deliberately fails closed until real provider and backend configuration exists. */
    private void showAccountScreen() {
        NativeVipEntitlement.Clock clock = () -> System.currentTimeMillis() / 1000L;
        NativeAccountSessionStore sessions = new NativeAccountSessionStore(this, clock);
        boolean signedIn = KxAccount.hasLogin(this);
        boolean accessTokenReady = sessions.hasValidSession();
        String accountId = signedIn ? sessions.currentAccountId() : null;

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(20), dp(18), dp(24));
        scroll.addView(page);

        page.addView(text("AKUN KEEYX", 12, ACCENT, true));
        Button back = actionButton("Kembali ke Beranda");
        back.setOnClickListener(v -> { showHome(); });
        page.addView(back, margin(0, 10, 0, 14));

        LinearLayout accountPanel = panel();
        accountPanel.addView(text("STATUS AKUN", 11, ACCENT, true));
        accountPanel.addView(text(signedIn ? "Akun terhubung" : "Belum login", 18, TEXT, true), margin(0, 8, 0, 4));
        NativeBackendConfig authConfig = NativeBackendConfig.fromBuildConfig();
        String accountInfo = signedIn
                ? ("ID akun: " + accountId + (accessTokenReady ? "\nSesi akses siap digunakan." : "\nSesi akses akan diperbarui saat diperlukan."))
                : (authConfig.isAuthConfigured()
                    ? "Masuk dengan email dan kode OTP. Akun baru dibuat otomatis saat pertama masuk."
                    : "Login belum aktif. Backend HTTPS KeeyX perlu dikonfigurasi terlebih dahulu.");
        accountPanel.addView(text(accountInfo, 12, MUTED, false));
        page.addView(accountPanel, margin(0, 0, 0, 12));

        LinearLayout vipPanel = panel();
        vipPanel.addView(text("KEEY X VIP", 11, ACCENT, true));
        boolean vipActive = VipStatus.active(this);
        vipPanel.addView(text("Status: " + (vipActive ? "Aktif" : "Belum aktif / belum terverifikasi"), 16, TEXT, true), margin(0, 8, 0, 4));
        vipPanel.addView(text("Status VIP hanya diterima dari Kode VIP sah atau entitlement server yang tanda tangannya valid. Data save tidak dapat mengaktifkannya.", 12, MUTED, false));
        page.addView(vipPanel, margin(0, 0, 0, 12));

        // Login Google dinonaktifkan sementara; autentikasi saat ini hanya melalui Email / OTP.
        Button email = actionButton("Login dengan Email / OTP");
        email.setOnClickListener(v -> KxAccount.emailLogin(this, () -> { if (shell != null) shell.refresh(); }));
        page.addView(email, margin(0, 0, 0, 8));

        Button payments = actionButton("Paket VIP & Pembayaran Indonesia");
        payments.setOnClickListener(v -> showVipPaymentScreen());
        page.addView(payments, margin(0, 8, 0, 8));

        if (signedIn) {
            Button logout = actionButton("Keluar dari Akun");
            logout.setOnClickListener(v -> {
                logout.setEnabled(false);
                logout.setText("Keluar...");
                KxAccount.logout(this, () -> {
                    KxToast.make(this, "Berhasil keluar dari akun KeeyX.", Toast.LENGTH_LONG).show();
                    showAccountScreen();
                    if (shell != null) shell.refresh();
                });
            });
            page.addView(logout, margin(0, 8, 0, 0));
        }
        page.addView(text(authConfig.isAuthConfigured()
                ? "Login terhubung ke layanan akun KeeyX. Sesi akses diperbarui secara aman saat diperlukan."
                : "Untuk mengaktifkan login, konfigurasi backend HTTPS KeeyX dan layanan email OTP.",
                11, MUTED, false), margin(2, 14, 2, 0));
        setContentView(scroll);
    }

    /** Native wallet screen; all balance and transaction data comes from the authenticated server. */
    private void showWalletScreen() { setContentView(buildWalletView(false)); }

    /** Isi dompet; embedded=true dipakai di dalam tab Pengaturan > Wallet (tanpa tombol kembali). */
    private View buildWalletView(boolean embedded) {
        NativeVipEntitlement.Clock clock = () -> System.currentTimeMillis() / 1000L;
        NativeAccountSessionStore sessions = new NativeAccountSessionStore(this, clock);
        NativeBackendConfig config = NativeBackendConfig.fromBuildConfig();
        boolean signedIn = KxAccount.hasLogin(this);
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(dp(18), dp(20), dp(18), dp(24)); scroll.addView(page);
        page.addView(text("KEEY X WALLET • INDONESIA", 12, ACCENT, true));
        if (!embedded) { Button back = actionButton("Kembali ke Beranda"); back.setOnClickListener(v -> { showHome(); }); page.addView(back, margin(0, 10, 0, 14)); }
        LinearLayout balancePanel = panel(); balancePanel.addView(text("SALDO KEEYX", 11, ACCENT, true));
        TextView balance = text("Rp—", 27, TEXT, true); balancePanel.addView(balance, margin(0, 8, 0, 3));
        TextView walletNote = text(!signedIn ? "Login diperlukan untuk melihat saldo." : (!config.hasApiEndpoint() ? "Backend HTTPS belum dikonfigurasi." : "Saldo ditampilkan dari server KeeyX."), 12, MUTED, false); balancePanel.addView(walletNote);
        page.addView(balancePanel, margin(0, 0, 0, 12));
        TextView transferInstructions = text("Memuat rekening tujuan KeeyX...", 12, MUTED, false);
        page.addView(transferInstructions, margin(0, 0, 0, 12));
        EditText amountInput = new EditText(this); amountInput.setSingleLine(true); amountInput.setInputType(InputType.TYPE_CLASS_NUMBER); amountInput.setHint("Nominal transfer (Rp10.000–Rp5.000.000)"); amountInput.setTextColor(TEXT); amountInput.setHintTextColor(MUTED); amountInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        page.addView(amountInput, margin(0, 0, 0, 8));
        EditText payerNameInput = new EditText(this); payerNameInput.setSingleLine(true); payerNameInput.setHint("Nama pengirim sesuai rekening"); payerNameInput.setTextColor(TEXT); payerNameInput.setHintTextColor(MUTED); payerNameInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        page.addView(payerNameInput, margin(0, 0, 0, 8));
        EditText paymentReferenceInput = new EditText(this); paymentReferenceInput.setSingleLine(true); paymentReferenceInput.setHint("Nomor referensi transaksi bank"); paymentReferenceInput.setTextColor(TEXT); paymentReferenceInput.setHintTextColor(MUTED); paymentReferenceInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        page.addView(paymentReferenceInput, margin(0, 0, 0, 8));
        Button topup = actionButton("Ajukan Top-up Manual"); topup.setEnabled(signedIn && config.hasApiEndpoint()); topup.setAlpha(topup.isEnabled()?1f:0.55f); page.addView(topup, margin(0, 0, 0, 8));
        final String[] latestTopupId = {null};
        Button check = actionButton("Periksa Status Top-up Terakhir"); check.setEnabled(false); check.setAlpha(0.55f); page.addView(check, margin(0, 0, 0, 8));
        TextView status = text("Belum ada top-up yang diajukan.", 12, MUTED, false); page.addView(status, margin(0, 0, 0, 10));
        Button refresh = actionButton("Muat Saldo & Riwayat"); refresh.setEnabled(signedIn && config.hasApiEndpoint()); refresh.setAlpha(refresh.isEnabled()?1f:0.55f); page.addView(refresh, margin(0, 0, 0, 8));
        TextView history = text("Riwayat wallet belum dimuat.", 12, MUTED, false); page.addView(history, margin(0, 0, 0, 10));

        LinearLayout vipPanel = panel();
        vipPanel.addView(text("BELI VIP DENGAN SALDO WALLET", 11, ACCENT, true));
        vipPanel.addView(text("Pilih paket. Harga dan kelayakan pembelian tetap divalidasi oleh server.", 12, MUTED, false), margin(0, 6, 0, 10));
        String[][] walletVipPlans = vipPlans(); // katalog + harga promo (semua paket)
        for (String[] plan : walletVipPlans) {
            Button purchase = actionButton("Beli VIP " + plan[0] + " • " + plan[2]);
            boolean purchaseEnabled = signedIn && config.hasApiEndpoint();
            purchase.setEnabled(purchaseEnabled); purchase.setAlpha(purchaseEnabled ? 1f : 0.55f);
            purchase.setOnClickListener(v -> {
                new KxDialog(this)
                    .setTitle("Konfirmasi pembelian VIP")
                    .setMessage("Beli paket " + plan[0] + " seharga " + plan[2] + " menggunakan saldo KeeyX Wallet?\n\nSaldo akan dipotong hanya jika server mengonfirmasi transaksi berhasil.")
                    .setNegativeButton("Batal", (dialog, which) -> dialog.dismiss())
                    .setPositiveButton("Konfirmasi", (dialog, which) -> {
                        if (!KxAccount.hasLogin(this)) { status.setText("Login terlebih dahulu untuk membeli VIP."); return; }
                        purchase.setEnabled(false); purchase.setText("Memproses pembelian...");
                        new Thread(() -> {
                            try {
                                String token = KxAccount.prepareCloudAccessToken(MainActivity.this);
                                if (token == null) throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                                NativeWalletApiClient.VipPurchase result = new NativeWalletApiClient(config.apiBaseUrl).purchaseVipWithWallet(token, plan[1]);
                                NativeWalletVipStatusSync.Result vipStatus = NativeWalletVipStatusSync.Result.unavailable();
                                if (config.isVipConfigured()) {
                                    NativeVipApiClient vipApi = new NativeVipApiClient(config.vipEntitlementEndpoint());
                                    NativeVipRsaSignatureVerifier verifier = new NativeVipRsaSignatureVerifier(config.vipPublicKeyBase64);
                                    NativeWalletVipStatusSync sync = new NativeWalletVipStatusSync(
                                            new NativeWalletVipStatusSync.Session() {
                                                @Override public String accountId() { return sessions.currentAccountId(); }
                                                @Override public String accessToken() { return sessions.currentAccessToken(); }
                                            }, vipApi::fetch, clock, verifier);
                                    vipStatus = sync.refresh();
                                }
                                final NativeWalletVipStatusSync.Result verifiedStatus = vipStatus;
                                runOnUiThread(() -> {
                                    purchase.setEnabled(true); purchase.setText("Beli VIP " + plan[0] + " • " + plan[2]);
                                    balance.setText("Rp" + String.format(java.util.Locale.US, "%,d", result.balance));
                                    if (verifiedStatus.state == NativeWalletVipStatusSync.State.ACTIVE) {
                                        String expiryLabel = new java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(verifiedStatus.expiresAtEpochSeconds * 1000L));
                                        status.setText("Pembelian " + result.id + " berhasil. Status VIP terverifikasi aktif sampai " + expiryLabel + ".");
                                        walletNote.setText("Status VIP diverifikasi melalui tanda tangan server.");
                                        KxToast.make(this, "Pembelian berhasil dan VIP terverifikasi aktif.", Toast.LENGTH_LONG).show();
                                    } else if (verifiedStatus.state == NativeWalletVipStatusSync.State.INACTIVE) {
                                        status.setText("Pembelian " + result.id + " berhasil, tetapi server melaporkan VIP belum aktif. Periksa kembali status akun.");
                                        walletNote.setText("Pembayaran tercatat; status VIP belum aktif menurut server.");
                                        KxToast.make(this, "Pembelian tercatat. Status VIP belum aktif.", Toast.LENGTH_LONG).show();
                                    } else {
                                        status.setText("Pembelian " + result.id + " berhasil. Status VIP belum dapat diverifikasi; periksa kembali saat koneksi tersedia.");
                                        walletNote.setText("Pembelian berhasil, tetapi sinkronisasi status VIP belum tersedia.");
                                        KxToast.make(this, "Pembelian berhasil; status VIP menunggu verifikasi server.", Toast.LENGTH_LONG).show();
                                    }
                                    refresh.performClick();
                                });
                            } catch (Exception failure) {
                                runOnUiThread(() -> {
                                    purchase.setEnabled(true); purchase.setText("Coba Beli Lagi • " + plan[0]);
                                    status.setText(failure.getMessage() == null ? "Pembelian VIP belum berhasil." : failure.getMessage());
                                });
                            }
                        }, "keeyx-wallet-vip-purchase").start();
                    }).show();
            });
            vipPanel.addView(purchase, margin(0, 0, 0, 7));
        }
        if (!signedIn || !config.hasApiEndpoint()) {
            vipPanel.addView(text("Login dan backend HTTPS diperlukan untuk membeli VIP.", 11, MUTED, false), margin(0, 4, 0, 0));
        }
        page.addView(vipPanel, margin(0, 0, 0, 12));
        page.addView(text("Top-up dilakukan melalui transfer bank manual. Saldo baru masuk setelah admin memeriksa pembayaran. Wallet adalah kredit internal aplikasi, bukan uang tunai dan tidak dapat ditarik ke rekening.", 11, MUTED, false), margin(2, 8, 2, 0));
        topup.setOnClickListener(v -> {
            if (!KxAccount.hasLogin(this)) { status.setText("Login terlebih dahulu untuk melakukan top-up."); return; }
            String raw=amountInput.getText().toString().replace(",","").replace(".","").trim();
            long amount; try{amount=Long.parseLong(raw);}catch(Exception e){status.setText("Masukkan nominal angka yang valid.");return;}
            String payerName=payerNameInput.getText().toString().trim();
            String paymentReference=paymentReferenceInput.getText().toString().trim();
            topup.setEnabled(false);topup.setText("Mengirim permintaan...");
            new Thread(() -> {try{
                String token=KxAccount.prepareCloudAccessToken(MainActivity.this);
                if(token==null)throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                NativeWalletApiClient.Topup t=new NativeWalletApiClient(config.apiBaseUrl).createTopup(token,amount,payerName,paymentReference);
                runOnUiThread(() -> {
                    topup.setEnabled(true);topup.setText("Ajukan Top-up Manual");latestTopupId[0]=t.id;
                    check.setEnabled(true);check.setAlpha(1f);
                    status.setText("Permintaan "+t.id+" terkirim. Menunggu verifikasi admin; saldo belum ditambahkan.");
                });
            }catch(Exception e){runOnUiThread(() -> {topup.setEnabled(true);topup.setText("Ajukan Top-up Manual");status.setText(e.getMessage()==null?"Top-up gagal.":e.getMessage());});}
            },"keeyx-wallet-topup").start();
        });
        check.setOnClickListener(v -> {
            String id=latestTopupId[0];
            if(!KxAccount.hasLogin(this)||id==null){status.setText("Login kembali atau ajukan top-up terlebih dahulu.");return;}
            check.setEnabled(false);
            new Thread(() -> {try{
                String token=KxAccount.prepareCloudAccessToken(MainActivity.this);
                if(token==null)throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                NativeWalletApiClient.Topup t=new NativeWalletApiClient(config.apiBaseUrl).getTopupStatus(token,id);
                String label="paid".equalsIgnoreCase(t.status)?"Disetujui — saldo sudah masuk":
                    "failed".equalsIgnoreCase(t.status)?"Ditolak":"Menunggu verifikasi admin";
                if("failed".equalsIgnoreCase(t.status)&&t.reviewNote!=null&&!t.reviewNote.isEmpty())label+=" • "+t.reviewNote;
                final String labelResult=label;
                runOnUiThread(() -> {status.setText("Top-up "+t.id+" • "+labelResult);check.setEnabled(true);});
            }catch(Exception e){runOnUiThread(() -> {status.setText(e.getMessage()==null?"Status belum tersedia.":e.getMessage());check.setEnabled(true);});}
            },"keeyx-wallet-status").start();
        });
        refresh.setOnClickListener(v -> {if(!KxAccount.hasLogin(this)){walletNote.setText("Login kembali untuk memuat wallet.");return;}refresh.setEnabled(false);refresh.setText("Memuat...");new Thread(() -> {try{String token=KxAccount.prepareCloudAccessToken(MainActivity.this);if(token==null)throw new IllegalStateException("Sesi akun berakhir. Login kembali.");NativeWalletApiClient api=new NativeWalletApiClient(config.apiBaseUrl);NativeWalletApiClient.Wallet w=api.getWallet(token);NativeWalletApiClient.Transaction[] rows=api.getTransactions(token);StringBuilder out=new StringBuilder();if(rows.length==0)out.append("Belum ada transaksi wallet.");for(NativeWalletApiClient.Transaction x:rows){if(x==null)continue;out.append(x.type.equals("credit")?"+":"-").append("Rp").append(String.format(java.util.Locale.US,"%,d",x.amount)).append(" • ").append(x.description).append("\n");}String h=out.toString();runOnUiThread(() -> {balance.setText("Rp"+String.format(java.util.Locale.US,"%,d",w.balance));history.setText(h);walletNote.setText("Saldo berhasil diperbarui dari server.");refresh.setEnabled(true);refresh.setText("Muat Ulang Saldo & Riwayat");});}catch(Exception e){runOnUiThread(() -> {walletNote.setText(e.getMessage()==null?"Gagal memuat wallet.":e.getMessage());refresh.setEnabled(true);refresh.setText("Coba Muat Lagi");});}},"keeyx-wallet-load").start();});
        if(signedIn && config.hasApiEndpoint()) {
            refresh.performClick();
            new Thread(() -> {
                try {
                    String token=KxAccount.prepareCloudAccessToken(MainActivity.this);
                    if(token==null)throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                    NativeWalletApiClient.TopupInstructions info=new NativeWalletApiClient(config.apiBaseUrl).getTopupInstructions(token);
                    String details="TRANSFER MANUAL KE REKENING KEEYX\n"+info.bankName+"\nNo. rekening: "+info.accountNumber+
                            "\nAtas nama: "+info.accountName+"\n\n"+info.instructions+
                            "\n\nSetelah transfer, isi nama pengirim dan nomor referensi bank di bawah.";
                    runOnUiThread(() -> transferInstructions.setText(details));
                } catch(Exception e) {
                    runOnUiThread(() -> transferInstructions.setText(e.getMessage()==null?"Instruksi transfer belum tersedia.":e.getMessage()));
                }
            },"keeyx-wallet-instructions").start();
        } else {
            transferInstructions.setText(!signedIn?"Login diperlukan untuk melihat rekening tujuan.":"Backend HTTPS belum dikonfigurasi.");
        }
        return scroll;
    }

    /** Indonesia-first VIP checkout. Network work always runs away from the UI thread. */
    /** {label, id, harga tampil}. Promo workflow "Atur Promo VIP" berlaku untuk semua paket; server menagih harga yang sama. */
    private String[][] vipPlans() {
        String[][] out = new String[KxPromo.PLANS.length][];
        for (int i = 0; i < out.length; i++) {
            Object[] pl = KxPromo.PLANS[i];
            long normal = (Long) pl[3], now = KxPromo.priceNow(this, normal);
            out[i] = new String[]{(String) pl[0], (String) pl[1], KxPromo.rupiah(now, false)
                    + (now < normal ? " (normal " + KxPromo.rupiah(normal, false) + ")" : "")};
        }
        return out;
    }

    private void showVipPaymentScreen() {
        NativeVipEntitlement.Clock clock = () -> System.currentTimeMillis() / 1000L;
        NativeAccountSessionStore sessions = new NativeAccountSessionStore(this, clock);
        boolean signedIn = KxAccount.hasLogin(this);
        NativeBackendConfig config = NativeBackendConfig.fromBuildConfig();

        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(20), dp(18), dp(24)); scroll.addView(page);
        page.addView(text("PAKET VIP KEEYX • INDONESIA", 12, ACCENT, true));
        Button back = actionButton("Kembali ke Akun"); back.setOnClickListener(v -> showAccountScreen());
        page.addView(back, margin(0, 10, 0, 14));
        page.addView(text("Pembayaran menggunakan Rupiah (IDR) melalui checkout Midtrans. Metode yang tampil mengikuti aktivasi merchant.", 12, MUTED, false), margin(0, 0, 0, 12));

        if (!signedIn) {
            LinearLayout notice = panel();
            notice.addView(text("Login diperlukan", 16, TEXT, true));
            notice.addView(text("Masuk ke akun KeeyX terlebih dahulu sebelum membuat order. Login belum aktif sampai backend autentikasi dikonfigurasi.", 12, MUTED, false), margin(0, 6, 0, 0));
            page.addView(notice, margin(0, 0, 0, 12));
        } else if (!config.hasApiEndpoint()) {
            page.addView(text("Backend pembayaran belum dikonfigurasi. Checkout dinonaktifkan dengan aman.", 13, MUTED, false), margin(0, 0, 0, 12));
        }

        String[][] plans = vipPlans(); // katalog + harga promo (semua paket)
        final String[] latestOrderId = {null};
        Button checkStatus = actionButton("Periksa Status Pembayaran Terakhir");
        checkStatus.setEnabled(false); checkStatus.setAlpha(0.55f);
        TextView paymentStatus = text("Status: belum ada order yang dipilih.", 12, MUTED, false);
        for (String[] plan : plans) {
            LinearLayout card = panel();
            card.addView(text(plan[0], 16, TEXT, true));
            card.addView(text(plan[2], 14, ACCENT, true), margin(0, 4, 0, 8));
            Button buy = actionButton(signedIn && config.hasApiEndpoint() ? "Lanjut ke Pembayaran" : "Belum Tersedia");
            buy.setEnabled(signedIn && config.hasApiEndpoint());
            buy.setAlpha(buy.isEnabled() ? 1f : 0.55f);
            buy.setOnClickListener(v -> {
                if (!KxAccount.hasLogin(this)) { KxToast.make(this, "Login terlebih dahulu untuk membeli VIP.", Toast.LENGTH_LONG).show(); return; }
                buy.setEnabled(false); buy.setText("Membuat order...");
                new Thread(() -> {
                    try {
                        String token = KxAccount.prepareCloudAccessToken(MainActivity.this);
                        if (token == null) throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                        NativeMidtransPaymentApiClient client = new NativeMidtransPaymentApiClient(config.apiBaseUrl);
                        NativeMidtransPaymentApiClient.Order order = client.createOrder(token, plan[1]);
                        runOnUiThread(() -> {
                            buy.setEnabled(true); buy.setText("Lanjut ke Pembayaran");
                            try {
                                Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(order.checkoutUrl));
                                latestOrderId[0] = order.id;
                                checkStatus.setEnabled(true); checkStatus.setAlpha(1f);
                                paymentStatus.setText("Order " + order.id + " • Menunggu pembayaran. Kembali ke sini lalu periksa status.");
                                startActivity(intent);
                                KxToast.make(this, "Checkout dibuat. Selesaikan pembayaran di Midtrans.", Toast.LENGTH_LONG).show();
                            } catch (Exception openFailure) {
                                KxToast.make(this, "Checkout dibuat, tetapi browser tidak dapat dibuka.", Toast.LENGTH_LONG).show();
                            }
                        });
                    } catch (Exception failure) {
                        runOnUiThread(() -> { buy.setEnabled(true); buy.setText("Coba Lagi");
                            KxToast.make(this, failure.getMessage() == null ? "Checkout gagal." : failure.getMessage(), Toast.LENGTH_LONG).show(); });
                    }
                }, "keeyx-payment-order").start();
            });
            card.addView(buy, matchWrap()); page.addView(card, margin(0, 0, 0, 9));
        }

        Button history = actionButton("Muat Riwayat Pembayaran");
        history.setEnabled(signedIn && config.hasApiEndpoint()); history.setAlpha(history.isEnabled()?1f:0.55f);
        page.addView(history, margin(0, 8, 0, 8));
        TextView historyResult = text("Riwayat belum dimuat.", 12, MUTED, false); page.addView(historyResult, margin(0, 0, 0, 8));
        page.addView(checkStatus, margin(0, 0, 0, 10));
        page.addView(paymentStatus, margin(0, 0, 0, 8));
        checkStatus.setOnClickListener(v -> {
            String orderId = latestOrderId[0];
            if (!KxAccount.hasLogin(this) || orderId == null) { paymentStatus.setText("Login kembali atau buat order terlebih dahulu."); return; }
            checkStatus.setEnabled(false); checkStatus.setText("Memeriksa...");
            new Thread(() -> {
                try {
                    String token = KxAccount.prepareCloudAccessToken(MainActivity.this);
                    if (token == null) throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                    NativeMidtransPaymentApiClient.HistoryItem item = new NativeMidtransPaymentApiClient(config.apiBaseUrl).getOrderStatus(token, orderId);
                    String label = paymentStatusLabel(item.status);
                    runOnUiThread(() -> { paymentStatus.setText("Order " + item.id + " • " + label); checkStatus.setEnabled(true); checkStatus.setText("Periksa Ulang Status Pembayaran"); });
                } catch (Exception failure) {
                    runOnUiThread(() -> { paymentStatus.setText(failure.getMessage() == null ? "Status belum dapat diperiksa." : failure.getMessage()); checkStatus.setEnabled(true); checkStatus.setText("Coba Periksa Lagi"); });
                }
            }, "keeyx-payment-status").start();
        });
        history.setOnClickListener(v -> {
            if(!KxAccount.hasLogin(this)){historyResult.setText("Login terlebih dahulu untuk melihat riwayat pembayaran.");return;}
            history.setEnabled(false); history.setText("Memuat...");
            new Thread(() -> {
                try {
                    String token=KxAccount.prepareCloudAccessToken(MainActivity.this);
                    if(token==null)throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                    NativeMidtransPaymentApiClient.HistoryItem[] rows = new NativeMidtransPaymentApiClient(config.apiBaseUrl).getHistory(token);
                    StringBuilder out = new StringBuilder();
                    if(rows.length>0 && rows[0]!=null) { latestOrderId[0]=rows[0].id; runOnUiThread(() -> { checkStatus.setEnabled(true); checkStatus.setAlpha(1f); paymentStatus.setText("Order terakhir: " + rows[0].id + " • " + paymentStatusLabel(rows[0].status)); }); }
                    if(rows.length==0) out.append("Belum ada transaksi.");
                    for(NativeMidtransPaymentApiClient.HistoryItem row:rows){if(row==null)continue;
                        out.append(row.planId).append(" • Rp").append(String.format(java.util.Locale.US,"%,d",row.amount)).append(" • ").append(row.status).append("\n");}
                    String result=out.toString(); runOnUiThread(() -> {historyResult.setText(result);history.setEnabled(true);history.setText("Muat Ulang Riwayat");});
                } catch(Exception failure){runOnUiThread(() -> {historyResult.setText(failure.getMessage()==null?"Gagal memuat riwayat.":failure.getMessage());history.setEnabled(true);history.setText("Coba Muat Riwayat Lagi");});}
            }, "keeyx-payment-history").start();
        });
        page.addView(text("Status pembayaran dan aktivasi VIP ditentukan server setelah notifikasi Midtrans diverifikasi. Jangan menutup transaksi hanya berdasarkan halaman kembali dari checkout.", 11, MUTED, false), margin(2, 12, 2, 0));
        setContentView(scroll);
    }

    private static String paymentStatusLabel(String status) {
        if ("paid".equalsIgnoreCase(status)) return "Pembayaran berhasil • VIP diproses server";
        if ("failed".equalsIgnoreCase(status)) return "Pembayaran gagal atau kedaluwarsa";
        if ("pending".equalsIgnoreCase(status)) return "Menunggu pembayaran";
        return "Status: " + (status == null ? "tidak diketahui" : status);
    }

    private void showAuthNotConfigured() {
        new KxDialog(this)
                .setTitle("Autentikasi belum dikonfigurasi")
                .setMessage("Login belum dapat dijalankan. KeeyX memerlukan endpoint backend HTTPS dan layanan verifikasi email OTP. Tidak ada akun atau sesi yang dibuat.")
                .setPositiveButton("Mengerti", null)
                .show();
    }

    /** Tombol volume melayang: warna ikut tema, logo klub (VIP), hidupkan lagi bila sempat mati. */
    private void syncVolumeButton() {
        if (KxLoginGate.required(this) || KxLoginGate.showing(this)) {
            VolumeService.stopNow(this);
            installFloatingMusicControl();
            return;
        }
        try {
            android.content.SharedPreferences vp = getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE);
            KxUi u = KxUi.current();
            if (u != null) {
                int c1 = u.ACCENT | 0xFF000000, c2 = u.ACCENT2 | 0xFF000000;
                if (vp.getInt("c1", 0) != c1 || vp.getInt("c2", 0) != c2) vp.edit().putInt("c1", c1).putInt("c2", c2).apply();
            }
            long club = ClubCrests.activeClub;
            if (club > 0 && VipStatus.active(this) && "club".equals(vp.getString("logo_src", "club"))) {
                VolumeService.syncActiveClubLogo(this, club, ClubCrests.activeName);
            }
            VolumeService.start(this);
            // Keep exactly one visible music/volume trigger as overlay permission and VIP state change.
            installFloatingMusicControl();
        } catch (Exception ignored) { }
    }

    private KxMusicOverlay musicOverlay;

    private void installFloatingMusicControl() {
        // Login gate must be visually clean: no floating music/volume controls above it.
        if (KxLoginGate.required(this) || KxLoginGate.showing(this)) {
            VolumeService.stopNow(this);
            if (floatingMusicPopup != null) {
                try { floatingMusicPopup.dismiss(); } catch (RuntimeException ignored) { }
                floatingMusicPopup = null;
            }
            stopFloatingDiscAnimation();
            if (musicOverlay != null) {
                KxMusicOverlay previous = musicOverlay;
                musicOverlay = null;
                try { previous.setActive(false); previous.dispose(); } catch (RuntimeException ignored) { }
                View old = previous.button();
                if (old != null && old.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup) old.getParent()).removeView(old);
            }
            View old = floatingMusicButton;
            if (old != null && old.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup) old.getParent()).removeView(old);
            floatingMusicButton = null;
            floatingMusicTitle = floatingMusicState = floatingMusicPlay = floatingMusicMode = null;
            floatingMusicArtwork = null;
            floatingMusicLyric = null;
            floatingMusicVolume = null;
            floatingArtShown = null;
            return;
        }
        // Kontrol luar aplikasi (overlay/floating) hanya tersedia untuk VIP; pemutar dalam aplikasi tetap tersedia untuk Free.
        if (!VipStatus.active(this)) {
            // Bersihkan seluruh kontrol yang mungkin masih tertinggal setelah VIP berakhir,
            // termasuk fallback bubble bila pemasangan overlay native sebelumnya gagal.
            if (floatingMusicPopup != null) {
                try { floatingMusicPopup.dismiss(); } catch (RuntimeException ignored) { }
                floatingMusicPopup = null;
            }
            stopFloatingDiscAnimation();
            if (musicOverlay != null) {
                KxMusicOverlay oldOverlay = musicOverlay;
                musicOverlay = null;
                try {
                    oldOverlay.setActive(false);
                    oldOverlay.dispose();
                } catch (RuntimeException ignored) { }
                View overlayButton = oldOverlay.button();
                if (overlayButton != null && overlayButton.getParent() instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) overlayButton.getParent()).removeView(overlayButton);
                }
            }
            View oldButton = floatingMusicButton;
            if (oldButton != null && oldButton.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) oldButton.getParent()).removeView(oldButton);
            }
            floatingMusicButton = null;
            floatingMusicTitle = null;
            floatingMusicState = null;
            floatingMusicPlay = null;
            floatingMusicMode = null;
            floatingMusicArtwork = null;
            floatingMusicLyric = null;
            floatingMusicVolume = null;
            floatingArtShown = null;
            return;
        }
        // Remove a fallback control left by an earlier failed installation before trying again.
        View previousButton = floatingMusicButton;
        View currentOverlayButton = musicOverlay == null ? null : musicOverlay.button();
        if (previousButton != null && previousButton != currentOverlayButton
                && previousButton.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) previousButton.getParent()).removeView(previousButton);
        }
        floatingMusicButton = currentOverlayButton;

        // Overlay musik model index.html (piringan + panel lengkap dengan album & lirik).
        try {
            if (musicOverlay == null) musicOverlay = new KxMusicOverlay(this, () -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("audio/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*"});
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try { startActivityForResult(i, REQUEST_MUSIC_FILES); }
                catch (RuntimeException e) { KxToast.make(this, "Pemilih file tidak tersedia di HP ini.", Toast.LENGTH_SHORT).show(); }
            });
            if (VolumeService.wanted(this)) musicOverlay.installPanelOnly();
            else musicOverlay.install();
            floatingMusicButton = musicOverlay.button();
            return;
        } catch (RuntimeException ignored) {
            // install() may fail after its Disc has already been attached to the decor.
            // Dispose the partial instance before creating the fallback, otherwise two discs
            // remain visible and the next layout pass may position the wrong one.
            KxMusicOverlay failedOverlay = musicOverlay;
            musicOverlay = null;
            if (failedOverlay != null) {
                try {
                    failedOverlay.setActive(false);
                    failedOverlay.dispose();
                } catch (RuntimeException ignoredCleanup) { }
                View orphan = failedOverlay.button();
                if (orphan != null && orphan.getParent() instanceof android.view.ViewGroup) {
                    ((android.view.ViewGroup) orphan.getParent()).removeView(orphan);
                }
            }
            View partial = floatingMusicButton;
            if (partial != null && partial.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) partial.getParent()).removeView(partial);
            }
            floatingMusicButton = null;
        }
        try {
            android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
            if (floatingMusicButton != null && floatingMusicButton.getParent() != null) return;
            TextView bubble = new TextView(this);
            bubble.setText("♫"); bubble.setTextColor(Color.WHITE); bubble.setTextSize(24f);
            bubble.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFE45B78, 0xFF8D2345});
            bg.setShape(GradientDrawable.OVAL); bg.setStroke(dp(2), 0x99FFFFFF);
            bubble.setBackground(bg); bubble.setElevation(dp(9)); bubble.setContentDescription("KeeyX floating music controls");
            final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(54), dp(54), Gravity.BOTTOM | Gravity.END);
            decor.addView(bubble, lp);
            // Posisi dihitung ulang setiap kali inset/orientasi berubah: di lanskap bilah navigasi sistem ada di
            // samping, dan sebelumnya tombol bisa jatuh di bawah bilah itu sehingga ketukan tidak sampai.
            decor.setOnApplyWindowInsetsListener((v, insets) -> { positionFloatingMusic(); return v.onApplyWindowInsets(insets); });
            decor.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol || b - t != ob - ot) positionFloatingMusic(); });
            bubble.post(this::positionFloatingMusic);
            bubble.setOnClickListener(v -> toggleFloatingMusicPopup());
            floatingMusicButton = bubble;
        } catch (RuntimeException ignored) { }
    }

    /** Letakkan tombol musik di atas menu KeeyX dan di luar bilah sistem (termasuk saat bilah disembunyikan). */
    private void positionFloatingMusic() {
        if (musicOverlay != null) { musicOverlay.place(); return; }
        final View bubble = floatingMusicButton;
        if (bubble == null || !(bubble.getLayoutParams() instanceof FrameLayout.LayoutParams)) return;
        try {
            android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
            boolean land = decor.getWidth() > 0 ? decor.getWidth() > decor.getHeight()
                    : getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
            int bottom = 0, right = 0, left = 0;
            android.view.WindowInsets in = decor.getRootWindowInsets();
            if (in != null) {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets i = in.getInsetsIgnoringVisibility(
                            android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
                    bottom = i.bottom; right = i.right; left = i.left;
                } else {
                    bottom = in.getStableInsetBottom(); right = in.getStableInsetRight(); left = in.getStableInsetLeft();
                }
            }
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bubble.getLayoutParams();
            // Potret: di atas menu bawah (70 dp). Lanskap: menu ada di kiri, jadi cukup jarak dari tepi.
            int nb = bottom + (land ? dp(14) : dp(84));
            int nr = right + dp(land ? 18 : 16);
            if (lp.bottomMargin != nb || lp.rightMargin != nr || lp.gravity != (Gravity.BOTTOM | Gravity.END)) {
                lp.gravity = Gravity.BOTTOM | Gravity.END;
                lp.bottomMargin = nb;
                lp.rightMargin = nr;
                bubble.setLayoutParams(lp);
            }
            bubble.setVisibility(View.VISIBLE);
            bubble.bringToFront();
        } catch (RuntimeException ignored) { }
    }

    private void toggleFloatingMusicPopup() {
        if (floatingMusicPopup != null && floatingMusicPopup.isShowing()) { floatingMusicPopup.dismiss(); return; }
        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(15), dp(16), dp(13));
        boolean glassPopup = KxUi.glass(this);
        int glassT = Math.max(0, Math.min(85, getSharedPreferences("keeyx_prefs", 0).getInt("glass_t", 45)));
        float popupAlpha = glassPopup ? 1f - glassT / 100f : 1f;
        GradientDrawable panelBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{KxUi.alpha(PANEL, popupAlpha), KxUi.alpha(blendColor(PANEL, ACCENT, 0.16f), popupAlpha)});
        panelBg.setCornerRadius(dp(14)); panelBg.setStroke(dp(1), glassPopup ? 0x29FFFFFF : blendColor(ACCENT, Color.WHITE, 0.35f));
        panel.setBackground(panelBg);

        LinearLayout header = new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        floatingMusicArtwork = new ImageView(this);
        floatingMusicArtwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        floatingMusicArtwork.setImageResource(com.keey.x.R.drawable.keeyx_icon);
        GradientDrawable artworkFrame = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF3A1024, 0xFFB52F58});
        artworkFrame.setCornerRadius(dp(12)); artworkFrame.setStroke(dp(2), 0x99FFFFFF);
        floatingMusicArtwork.setBackground(artworkFrame); floatingMusicArtwork.setClipToOutline(true);
        floatingMusicArtwork.setElevation(dp(4));
        LinearLayout.LayoutParams discLp = new LinearLayout.LayoutParams(dp(54), dp(54));
        discLp.setMargins(0, 0, dp(12), 0); header.addView(floatingMusicArtwork, discLp);

        LinearLayout labels = new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
        floatingMusicTitle = text("KeeyX Music", 15, TEXT, true);
        floatingMusicTitle.setSingleLine(true); floatingMusicTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(floatingMusicTitle);
        floatingMusicState = text("Playlist kosong", 11, MUTED, false);
        labels.addView(floatingMusicState, margin(0, 4, 0, 0));
        floatingMusicLyric = text("", 11, ACCENT, false);
        floatingMusicLyric.setSingleLine(true); floatingMusicLyric.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(floatingMusicLyric, margin(0, 4, 0, 0));
        header.addView(labels, new LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        panel.addView(header, margin(0, 0, 0, 14));

        View separator = new View(this); separator.setBackgroundColor(blendColor(LINE, ACCENT, 0.25f));
        panel.addView(separator, new LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout controls = new LinearLayout(this); controls.setGravity(Gravity.CENTER); controls.setOrientation(LinearLayout.HORIZONTAL);
        Button prev = actionButton("|◀"); prev.setOnClickListener(v -> MusicPlaybackService.command(this, MusicPlaybackService.ACTION_PREV));
        controls.addView(prev, new LinearLayout.LayoutParams(0, dp(44), 1));
        floatingMusicPlay = text("▶", 21, TEXT, true); floatingMusicPlay.setGravity(Gravity.CENTER);
        floatingMusicPlay.setOnClickListener(v -> {
            boolean playing = MusicPlaybackService.isPlaying();
            MusicPlaybackService.command(this, playing ? MusicPlaybackService.ACTION_PAUSE : MusicPlaybackService.ACTION_PLAY);
        });
        controls.addView(floatingMusicPlay, new LinearLayout.LayoutParams(0, dp(44), 1));
        Button next = actionButton("▶|"); next.setOnClickListener(v -> MusicPlaybackService.command(this, MusicPlaybackService.ACTION_NEXT));
        controls.addView(next, new LinearLayout.LayoutParams(0, dp(44), 1));
        panel.addView(controls, margin(0, dp(7), 0, 0));

        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        floatingMusicMode = actionButton("Normal"); floatingMusicMode.setOnClickListener(v -> {
            int n = (musicPrefs().getInt("play_mode", 0) + 1) % 3;
            MusicPlaybackService.setPlayMode(this, n); syncFloatingMusicUi();
        });
        row.addView(floatingMusicMode, new LinearLayout.LayoutParams(0, dp(40), 1));
        Button stop = actionButton("Stop"); stop.setOnClickListener(v -> MusicPlaybackService.command(this, MusicPlaybackService.ACTION_STOP));
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(0, dp(40), 1); stopLp.setMargins(dp(8), 0, 0, 0);
        row.addView(stop, stopLp); panel.addView(row, margin(0, dp(8), 0, 0));

        LinearLayout volumeRow = new LinearLayout(this); volumeRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView volumeLabel = text("VOL", 10, MUTED, true); volumeRow.addView(volumeLabel, new LinearLayout.LayoutParams(dp(32), dp(30)));
        floatingMusicVolume = new SeekBar(this); floatingMusicVolume.setMax(100); floatingMusicVolume.setProgress(MusicPlaybackService.getVolumePercent(this));
        floatingMusicVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int value, boolean user) { if (user) MusicPlaybackService.setVolume(MainActivity.this, value); }
            public void onStartTrackingTouch(SeekBar b) { }
            public void onStopTrackingTouch(SeekBar b) { }
        });
        volumeRow.addView(floatingMusicVolume, new LinearLayout.LayoutParams(0, dp(34), 1));
        panel.addView(volumeRow, margin(0, dp(7), 0, 0));

        // Panel musik mengikuti index.html: logo klub tetap di kolom header, tidak mengambang di atas panel.
        floatingMusicPopup = new PopupWindow(panel, dp(304), android.view.ViewGroup.LayoutParams.WRAP_CONTENT, true);
        floatingMusicPopup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        floatingMusicPopup.setOutsideTouchable(true); floatingMusicPopup.setElevation(dp(16));
        floatingMusicPopup.setOnDismissListener(() -> { stopFloatingDiscAnimation(); floatingMusicPopup = null; floatingArtShown = null; floatingMusicLyric = null; });
        try {
            View anchor = floatingMusicButton;
            android.view.View decorView = getWindow().getDecorView();
            int[] at = new int[2];
            if (anchor != null && anchor.isAttachedToWindow()) anchor.getLocationInWindow(at);
            int fromRight = anchor == null ? dp(16) : Math.max(dp(8), decorView.getWidth() - (at[0] + anchor.getWidth()));
            int fromBottom = anchor == null ? dp(150) : Math.max(dp(8), decorView.getHeight() - at[1] + dp(8));
            floatingMusicPopup.showAtLocation(decorView, Gravity.BOTTOM | Gravity.END, fromRight, fromBottom);
        } catch (RuntimeException e) {
            floatingMusicPopup = null;
            KxToast.make(this, "Panel musik gagal dibuka: " + safeMessage(e), Toast.LENGTH_SHORT).show();
            return;
        }
        syncFloatingMusicUi();
    }

    private int blendColor(int from, int to, float amount) {
        float a = Math.max(0f, Math.min(1f, amount));
        return Color.rgb((int)(Color.red(from) * (1-a) + Color.red(to) * a),
                (int)(Color.green(from) * (1-a) + Color.green(to) * a),
                (int)(Color.blue(from) * (1-a) + Color.blue(to) * a));
    }

    private void stopFloatingDiscAnimation() {
        if (floatingMusicArtwork != null) floatingMusicArtwork.clearAnimation();
        floatingDiscAnimation = null;
    }

    private void updateFloatingDiscAnimation(boolean playing) {
        if (floatingMusicArtwork == null) return;
        if (!playing) { stopFloatingDiscAnimation(); return; }
        if (floatingDiscAnimation == null) {
            RotateAnimation spin = new RotateAnimation(0f, 360f, Animation.RELATIVE_TO_SELF, 0.5f,
                    Animation.RELATIVE_TO_SELF, 0.5f);
            spin.setDuration(4200); spin.setRepeatCount(Animation.INFINITE); spin.setInterpolator(new LinearInterpolator());
            floatingDiscAnimation = spin;
        }
        if (floatingMusicArtwork.getAnimation() == null) floatingMusicArtwork.startAnimation(floatingDiscAnimation);
    }

    private android.content.SharedPreferences musicPrefs() { return getSharedPreferences("keeyx_native_music", MODE_PRIVATE); }

    private void syncFloatingMusicUi() {
        if (floatingMusicButton == null && musicOverlay == null) installFloatingMusicControl();
        android.content.SharedPreferences p = musicPrefs();
        String title = p.getString("ui_title", "Belum ada lagu");
        // Status animasi kaset ambil langsung dari MediaPlayer, bukan cache SharedPreferences
        // yang bisa tertinggal satu siklus saat lagu mulai/jeda atau audio focus berubah.
        boolean musicActuallyPlaying = MusicPlaybackService.isPlaying();
        String state = musicActuallyPlaying ? "Playing" : "Paused";
        int count = p.getInt("ui_queue_size", 0), mode = p.getInt("play_mode",0);
        if (floatingMusicTitle != null) floatingMusicTitle.setText(title);
        updateFloatingMusicArtwork(p);
        if (floatingMusicState != null) floatingMusicState.setText(count == 0 ? "Playlist kosong" : (state + "  •  " + count + " lagu"));
        if (floatingMusicPlay != null) floatingMusicPlay.setText("Playing".equals(state) ? "Ⅱ" : "▶");
        if (floatingMusicMode != null) floatingMusicMode.setText(MusicPlaybackService.playModeLabel(mode));
        updateFloatingDiscAnimation("Playing".equals(state));
        if (floatingMusicVolume != null && !floatingMusicVolume.isPressed())
            floatingMusicVolume.setProgress(MusicPlaybackService.getVolumePercent(this));
    }

    /** Sampul, judul/artis dan baris lirik popup, dari {@link MusicNow} (lagu offline maupun Audius). */
    private void updateFloatingMusicArtwork(android.content.SharedPreferences prefs) {
        MusicNow.Snap s = MusicNow.poll(this);
        boolean has = prefs.getInt("ui_queue_size", 0) > 0 && s.uri.length() > 0;
        if (floatingMusicTitle != null && has && s.title.length() > 0)
            floatingMusicTitle.setText(s.artist.length() > 0 ? s.artist + " – " + s.title : s.title);
        if (floatingMusicArtwork != null) {
            Object want = (has && s.art != null) ? s.art : "fallback";
            if (want != floatingArtShown) {
                floatingArtShown = want;
                if (want instanceof Bitmap) floatingMusicArtwork.setImageBitmap((Bitmap) want);
                else floatingMusicArtwork.setImageResource(com.keey.x.R.drawable.keeyx_icon);
            }
        }
        if (floatingMusicLyric != null) {
            String line = "";
            Lrc l = has ? s.lrc : null;
            if (l != null && l.synced) {
                int pos = MusicPlaybackService.positionMs();
                int i = pos < 0 ? -1 : l.indexAt(pos);
                if (i >= 0 && l.line(i).length() > 0) line = "♪ " + l.line(i);
            } else if (has && l == null && s.lyricsLoading) line = "Mencari lirik…";
            if (!line.contentEquals(floatingMusicLyric.getText())) floatingMusicLyric.setText(line);
        }
    }

    // ------------------------------------------------------------------ autosave sesi

    private static final String AUTOSAVE_PREFS = "kx_autosave";
    private static final long AUTOSAVE_INTERVAL_MS = 45_000L;
    private int lastAutosavedChange = -1;
    private final Handler autosaveHandler = new Handler(Looper.getMainLooper());
    private static final ExecutorService AUTOSAVE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "keeyx-autosave");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private final AtomicBoolean autosaveInFlight = new AtomicBoolean(false);
    private final AtomicLong autosaveGeneration = new AtomicLong(0L);
    private final Object autosaveFileLock = new Object();
    private final Runnable autosaveDebounce = () -> autosaveNow();

    private void scheduleAutosaveAfterChange() {
        autosaveHandler.removeCallbacks(autosaveDebounce);
        autosaveHandler.postDelayed(autosaveDebounce, 1500L);
    }
    private final Runnable autosaveTick = new Runnable() {
        @Override public void run() {
            if (isFinishing() || isDestroyed()) return;
            autosaveNow();
            autosaveHandler.postDelayed(this, AUTOSAVE_INTERVAL_MS);
        }
    };

    private File autosaveFile() {
        File dir = new File(getFilesDir(), "autosave");
        if (!dir.exists() && !dir.mkdirs()) return null;
        return new File(dir, "session.Xsave");
    }

    private File legacyAutosaveFile() {
        File dir = new File(getFilesDir(), "autosave");
        return new File(dir, "session.json.gz");
    }

    /** Snapshot konsisten dibuat di main thread; enkripsi dan disk I/O dilakukan di worker. */
    private void autosaveNow() {
        final SaveFileCodec.SaveDocument document = activeSave;
        if (document == null || !document.hasUnexportedChanges()) return;
        final int snapshotChange = document.changeCount();
        if (snapshotChange == lastAutosavedChange || !autosaveInFlight.compareAndSet(false, true)) return;
        // Bind the snapshot to the generation before reading its contents. A later
        // discard/document switch invalidates this exact snapshot, never a newer one.
        final long generation = autosaveGeneration.get();

        final String jsonSnapshot;
        try {
            jsonSnapshot = document.autosaveJsonSnapshot();
        } catch (Exception ignored) {
            autosaveInFlight.set(false);
            return;
        }

        final File target = autosaveFile();
        if (target == null) {
            autosaveInFlight.set(false);
            return;
        }
        final android.content.Context appContext = getApplicationContext();
        AUTOSAVE_EXECUTOR.execute(() -> {
            File tmp = new File(target.getParentFile(), "session.tmp");
            boolean saved = false;
            try {
                NativeAutosaveCodec.write(appContext, tmp, jsonSnapshot);
                synchronized (autosaveFileLock) {
                    if (generation != autosaveGeneration.get()) {
                        // Clear/export yang lebih baru membatalkan snapshot lama.
                        //noinspection ResultOfMethodCallIgnored
                        tmp.delete();
                    } else {
                        File backup = new File(target.getParentFile(), "session.previous");
                        File invalid = new File(target.getParentFile(), "session.invalid");
                        boolean discardCommitted = AutosaveDiscardMarker.isPresent(target.getParentFile());
                        boolean hasExistingCandidate = target.exists() || backup.exists();
                        boolean hasReadableExistingCandidate = isValidEncryptedAutosave(target)
                                || isValidEncryptedAutosave(backup);
                        // If a prior encrypted candidate exists but neither can be opened,
                        // do not create a replacement Keystore key and silently overwrite it.
                        // Explicit Buang is the only authorization to replace unreadable stale data.
                        if (!discardCommitted && hasExistingCandidate && !hasReadableExistingCandidate) {
                            throw new IOException("Cadangan lama tidak dapat diverifikasi dengan kunci perangkat; file dipertahankan.");
                        }
                        // The transaction validates the temporary .Xsave, preserves a valid
                        // previous candidate, and verifies the installed target before cleanup.
                        AutosaveFileTransaction.install(target, tmp, backup, invalid,
                                this::isValidEncryptedAutosave);
                        // Hapus format autosave lama hanya setelah autosave internal terenkripsi tersimpan.
                        File legacy = legacyAutosaveFile();
                        if (legacy.isFile()) {
                            //noinspection ResultOfMethodCallIgnored
                            legacy.delete();
                        }
                        // The new candidate is authenticated and installed. Only now
                        // may a prior discard tombstone be removed.
                        if (!AutosaveDiscardMarker.clear(target.getParentFile())) {
                            throw new IOException("Penanda Buang lama tidak dapat dibersihkan");
                        }
                        appContext.getSharedPreferences(AUTOSAVE_PREFS, 0).edit()
                                .putLong("at", System.currentTimeMillis()).apply();
                        saved = true;
                    }
                }
            } catch (Exception failure) {
                // Kegagalan Keystore/storage tidak boleh menghapus kandidat lama.
                android.util.Log.w("KeeyXAutosave", "Autosave baru gagal; kandidat sebelumnya dipertahankan", failure);
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            } finally {
                final boolean didSave = saved;
                runOnUiThread(() -> {
                    if (didSave && activeSave == document) {
                        lastAutosavedChange = snapshotChange;
                        if (document.changeCount() == snapshotChange
                                && pendingCloudRestoreDocument == document) {
                            completePendingCloudRestore(document);
                        }
                    }
                    autosaveInFlight.set(false);
                    // Perubahan baru saat worker menulis, atau kegagalan I/O, dijadwalkan ulang.
                    if (activeSave != null && activeSave.hasUnexportedChanges()
                            && (activeSave != document || !didSave || document.changeCount() != snapshotChange)) {
                        autosaveHandler.removeCallbacks(autosaveDebounce);
                        autosaveHandler.postDelayed(autosaveDebounce, activeSave == document && !didSave ? 5000L : 1200L);
                    }
                });
            }
        });
    }

    /** Batalkan snapshot sesi sebelumnya agar tidak menimpa autosave dokumen yang baru dimuat. */
    private boolean invalidateAutosaveForDocumentSwitch() {
        synchronized (autosaveFileLock) {
            autosaveGeneration.incrementAndGet();
            try {
                File current = autosaveFile();
                if (current == null) return false;
                // Persist invalidation first. If storage refuses the tombstone, leave
                // all candidates untouched and reject the document switch.
                AutosaveDiscardMarker.write(current.getParentFile());
                if (current.exists()) current.delete();
                File legacy = legacyAutosaveFile();
                if (legacy.exists()) legacy.delete();
                File tmp = new File(current.getParentFile(), "session.tmp");
                if (tmp.exists()) tmp.delete();
                File previous = new File(current.getParentFile(), "session.previous");
                if (previous.exists()) previous.delete();
                File invalid = new File(current.getParentFile(), "session.invalid");
                if (invalid.exists()) invalid.delete();
            } catch (Exception failure) {
                android.util.Log.e("KeeyXAutosave", "Autosave invalidation could not be committed", failure);
                return false;
            }
        }
        getSharedPreferences(AUTOSAVE_PREFS, 0).edit().clear().apply();
        lastAutosavedChange = -1;
        return true;
    }

    private void clearAutosave() {
        synchronized (autosaveFileLock) {
            autosaveGeneration.incrementAndGet();
            try {
                File f = autosaveFile();
                if (f == null) return;
                // A durable tombstone is committed before deleting any candidate.
                // If writing it fails, retain the files so the user can retry safely.
                AutosaveDiscardMarker.write(f.getParentFile());
                if (f != null && f.exists()) //noinspection ResultOfMethodCallIgnored
                    f.delete();
                File legacy = legacyAutosaveFile();
                if (legacy.exists()) //noinspection ResultOfMethodCallIgnored
                    legacy.delete();
                File tmp = f == null ? null : new File(f.getParentFile(), "session.tmp");
                if (tmp != null && tmp.exists()) //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                File previous = f == null ? null : new File(f.getParentFile(), "session.previous");
                if (previous != null && previous.exists()) //noinspection ResultOfMethodCallIgnored
                    previous.delete();
                File invalid = f == null ? null : new File(f.getParentFile(), "session.invalid");
                if (invalid != null && invalid.exists()) //noinspection ResultOfMethodCallIgnored
                    invalid.delete();
            } catch (Exception failure) {
                android.util.Log.e("KeeyXAutosave", "Autosave invalidation could not be committed", failure);
                return;
            }
        }
        getSharedPreferences(AUTOSAVE_PREFS, 0).edit().clear().apply();
        lastAutosavedChange = -1;
    }

    /** Validasi kandidat autosave terenkripsi: autentikasi GCM, gzip, envelope, dan sourceSave. */
    private boolean isValidEncryptedAutosave(File candidate) {
        if (candidate == null || !candidate.isFile() || candidate.length() <= 0) return false;
        try {
            byte[] json = NativeAutosaveCodec.read(getApplicationContext(), candidate);
            try (InputStream in = new java.io.ByteArrayInputStream(json)) {
                SaveFileCodec.read(in);
            }
            return true;
        } catch (Exception invalid) {
            android.util.Log.w("KeeyXAutosave", "Kandidat autosave tidak valid: " + candidate.getName(), invalid);
            return false;
        }
    }

    /**
     * Validasi target dan backup sebelum memilih. File previous tidak pernah dipulihkan
     * hanya berdasarkan keberadaan/ukuran; isinya harus lolos autentikasi dan parser .Xsave.
     */
    private void offerAutosaveRestore() {
        if (isFinishing() || isDestroyed() || activeSave != null) return;
        final File target = autosaveFile();
        if (target == null) return;
        final File backup = new File(target.getParentFile(), "session.previous");
        AUTOSAVE_EXECUTOR.execute(() -> {
            boolean targetValid;
            synchronized (autosaveFileLock) {
                if (AutosaveDiscardMarker.isPresent(target.getParentFile())) return;
                targetValid = isValidEncryptedAutosave(target);
                boolean backupValid = isValidEncryptedAutosave(backup);
                AutosaveRecoveryPolicy.Choice choice =
                        AutosaveRecoveryPolicy.choose(targetValid, backupValid);
                if (choice == AutosaveRecoveryPolicy.Choice.PREVIOUS) {
                    File invalid = new File(target.getParentFile(), "session.invalid");
                    if (target.exists() && !target.renameTo(invalid)) {
                        android.util.Log.w("KeeyXAutosave", "Target rusak tidak dapat dipindahkan; backup dipertahankan");
                    } else if (!backup.renameTo(target)) {
                        if (invalid.exists()) //noinspection ResultOfMethodCallIgnored
                            invalid.renameTo(target);
                        android.util.Log.w("KeeyXAutosave", "Backup valid tidak dapat dipulihkan");
                    } else {
                        targetValid = true;
                        if (invalid.exists()) //noinspection ResultOfMethodCallIgnored
                            invalid.delete();
                    }
                } else if (choice == AutosaveRecoveryPolicy.Choice.TARGET && backup.exists()) {
                    // Target valid lebih baru/lebih lengkap; backup hanya dibuang setelah validasi target.
                    //noinspection ResultOfMethodCallIgnored
                    backup.delete();
                }
            }
            final boolean currentValid = targetValid;
            runOnUiThread(() -> showAutosaveRestorePrompt(currentValid));
        });
    }

    private void showAutosaveRestorePrompt(boolean currentValid) {
        if (isFinishing() || isDestroyed() || activeSave != null) return;
        File f = autosaveFile();
        if (f == null || AutosaveDiscardMarker.isPresent(f.getParentFile())) return;
        File legacy = legacyAutosaveFile();
        boolean hasCurrent = currentValid && f != null && f.isFile() && f.length() > 0;
        boolean hasLegacy = legacy.isFile() && legacy.length() > 0;
        if (!hasCurrent && !hasLegacy) return;
        long at = getSharedPreferences(AUTOSAVE_PREFS, 0).getLong("at",
                hasCurrent ? f.lastModified() : legacy.lastModified());
        String when = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                .format(new java.util.Date(at));
        new KxDialog(this)
                .setTitle(uiLabel("Pulihkan sesi terakhir?"))
                .setMessage(uiLabel("Ada perubahan yang belum diekspor, disimpan otomatis pada ") + when
                        + uiLabel(". Pulihkan agar tidak hilang. File .Xsave asli tidak diubah."))
                .setPositiveButton(uiLabel("Pulihkan"), (d, w) -> restoreAutosave())
                .setNeutralButton(uiLabel("Nanti"), null)
                .setNegativeButton(uiLabel("Buang"), (d, w) -> clearAutosave())
                .show();
    }

    private void restoreAutosave() {
        if (isFinishing() || isDestroyed()) return;
        final File current = autosaveFile();
        final File legacy = legacyAutosaveFile();
        if (current == null || AutosaveDiscardMarker.isPresent(current.getParentFile())) return;
        final AlertDialog busy = busyDialog("Memeriksa cadangan…");
        AUTOSAVE_EXECUTOR.execute(() -> {
            SaveFileCodec.SaveDocument restored = null;
            boolean restoredLegacy = false;
            Exception failure = null;
            synchronized (autosaveFileLock) {
                // Re-check under the same lock used by Buang/document-switch invalidation.
                // A queued restore must never read candidates after a discard is committed.
                if (AutosaveDiscardMarker.isPresent(current.getParentFile())) {
                    failure = new IOException("Sesi sudah dibuang; cadangan lama tidak dipulihkan.");
                }
                Exception currentFailure = null;
                if (failure == null && current.isFile() && current.length() > 0) {
                    try {
                        byte[] json = NativeAutosaveCodec.read(getApplicationContext(), current);
                        try (InputStream in = new java.io.ByteArrayInputStream(json)) {
                            restored = SaveFileCodec.read(in);
                        }
                    } catch (Exception error) {
                        currentFailure = error;
                        android.util.Log.w("KeeyXAutosave", "Autosave terenkripsi gagal dipulihkan; mencoba legacy", error);
                    }
                }
                if (failure == null && restored == null && legacy.isFile() && legacy.length() > 0) {
                    try (FileInputStream in = new FileInputStream(legacy)) {
                        restored = SaveFileCodec.read(in);
                        restoredLegacy = true;
                    } catch (Exception legacyFailure) {
                        if (currentFailure != null) legacyFailure.addSuppressed(currentFailure);
                        failure = legacyFailure;
                    }
                } else if (failure == null && restored == null) {
                    failure = currentFailure != null ? currentFailure
                            : new IOException("Autosave tidak tersedia atau rusak.");
                }
            }
            final SaveFileCodec.SaveDocument result = restored;
            final boolean usedLegacy = restoredLegacy;
            final Exception restoreFailure = failure;
            runOnUiThread(() -> {
                KxDialog.close(busy);
                if (isFinishing() || isDestroyed()) return;
                if (current == null || AutosaveDiscardMarker.isPresent(current.getParentFile())) {
                    KxToast.make(this, uiLabel("Sesi sudah dibuang. Cadangan lama tidak dipulihkan."),
                            Toast.LENGTH_LONG).show();
                    return;
                }
                if (result == null) {
                    String detail = restoreFailure == null ? "autosave tidak tersedia atau rusak." : safeMessage(restoreFailure);
                    KxToast.make(this, uiLabel("Gagal memulihkan sesi: ") + detail, Toast.LENGTH_LONG).show();
                    return;
                }
                try {
                    result.markDirty();
                    loadSaveDocument(result);
                    lastAutosavedChange = -1;
                    String message = usedLegacy
                            ? "Sesi legacy dipulihkan. Simpan otomatis akan dinormalisasi pada siklus berikutnya; ekspor untuk membuat file .Xsave."
                            : "Sesi terakhir dipulihkan. Ekspor untuk menyimpan ke file .Xsave.";
                    KxToast.make(this, uiLabel(message), Toast.LENGTH_LONG).show();
                } catch (Exception error) {
                    KxToast.make(this, uiLabel("Gagal memulihkan sesi: ") + safeMessage(error), Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    @Override protected void onPostCreate(Bundle state) {
        super.onPostCreate(state);
        if (state == null) getWindow().getDecorView().post(this::offerStartupRecovery);
    }

    /** Cloud restore journal takes priority over the ordinary local autosave recovery prompt. */
    private void offerStartupRecovery() {
        if (isFinishing() || isDestroyed() || activeSave != null) return;
        if (CloudRestoreJournal.isPresent(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Lanjutkan pemulihan Cloud?")
                    .setMessage("Ada hasil download Cloud yang sudah diamankan secara terenkripsi, tetapi belum dikonfirmasi tersimpan sebagai autosave lokal. Pulihkan untuk melanjutkan proses.")
                    .setPositiveButton("Pulihkan Cloud", (dialog, which) -> restorePendingCloudRestore())
                    .setNeutralButton("Nanti", (dialog, which) -> offerAutosaveRestore())
                    .setNegativeButton("Buang salinan Cloud", (dialog, which) -> {
                        if (!CloudRestoreJournal.clear(this)) {
                            KxToast.make(this, "Jurnal Cloud belum dapat dibuang; berkas tetap dipertahankan.", Toast.LENGTH_LONG).show();
                        }
                        offerAutosaveRestore();
                    }).show();
        } else {
            offerAutosaveRestore();
        }
    }

    private void restorePendingCloudRestore() {
        final AlertDialog busy = busyDialog("Memeriksa pemulihan Cloud…");
        AUTOSAVE_EXECUTOR.execute(() -> {
            SaveFileCodec.SaveDocument restored = null;
            CloudRestoreJournal.Pending pending = null;
            Exception failure = null;
            try {
                pending = CloudRestoreJournal.read(getApplicationContext());
                if (pending == null) throw new IOException("Jurnal pemulihan Cloud tidak ditemukan.");
                String activeAccountId = KxAccount.accountId(MainActivity.this);
                if (!CloudRestoreJournal.belongsToAccount(pending, activeAccountId))
                    throw new IOException("Jurnal Cloud berasal dari akun lain. Masuk ke akun asal sebelum memulihkannya.");
                try (InputStream in = new java.io.ByteArrayInputStream(pending.json.getBytes(StandardCharsets.UTF_8))) {
                    restored = SaveFileCodec.read(in);
                }
                restored.markDirty();
            } catch (Exception error) {
                failure = error;
            }
            final SaveFileCodec.SaveDocument result = restored;
            final CloudRestoreJournal.Pending saved = pending;
            final Exception problem = failure;
            runOnUiThread(() -> {
                KxDialog.close(busy);
                if (isFinishing() || isDestroyed()) return;
                if (result == null || saved == null) {
                    KxToast.make(this, "Pemulihan Cloud belum berhasil: "
                            + (problem == null ? "data tidak tersedia." : safeMessage(problem))
                            + " Jurnal tetap dipertahankan.", Toast.LENGTH_LONG).show();
                    offerAutosaveRestore();
                    return;
                }
                // Recheck account at the activation boundary: the account may have changed
                // while the encrypted journal was being read and the .Xsave was being validated.
                String currentAccountId = KxAccount.accountId(MainActivity.this);
                if (!CloudRestoreJournal.belongsToAccount(saved, currentAccountId)) {
                    KxToast.make(this, "Akun berubah selama pemeriksaan. Pemulihan Cloud dibatalkan; jurnal tetap aman.", Toast.LENGTH_LONG).show();
                    return;
                }
                if (activeSave != null) {
                    KxToast.make(this, "Ada save aktif. Pemulihan Cloud tidak akan menimpanya.", Toast.LENGTH_LONG).show();
                    return;
                }
                pendingCloudRestoreDocument = result;
                pendingCloudRestoreAccount = saved.accountId;
                pendingCloudRestoreRevision = saved.revision;
                loadSaveDocument(result);
                if (activeSave == result) {
                    KxToast.make(this, "Save Cloud dipulihkan dari salinan terenkripsi. Menunggu autosave lokal selesai.", Toast.LENGTH_LONG).show();
                } else {
                    KxToast.make(this, "Save Cloud belum dapat dipasang. Salinan pemulihan tetap tersedia.", Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    /** Mark Cloud revision as locally accepted only after the encrypted autosave transaction commits. */
    private void completePendingCloudRestore(SaveFileCodec.SaveDocument document) {
        if (document == null || pendingCloudRestoreDocument != document
                || pendingCloudRestoreAccount == null || pendingCloudRestoreRevision < 1L) return;
        final String account = pendingCloudRestoreAccount;
        final long revision = pendingCloudRestoreRevision;
        // Clear the staged replay copy before advancing the baseline. If the process dies
        // between these commits, the old baseline merely causes a safe conflict on next upload;
        // it must never replay an older Cloud snapshot over later local edits.
        if (!CloudRestoreJournal.clear(getApplicationContext())) {
            android.util.Log.w("KeeyXCloudRestore", "Autosave committed but staged journal cleanup failed; journal retained.");
            return;
        }
        pendingCloudRestoreDocument = null;
        pendingCloudRestoreAccount = null;
        pendingCloudRestoreRevision = -1L;
        boolean revisionSaved = getSharedPreferences("kx_cloud_sync", 0).edit()
                .putLong("revision.career_main." + account, revision)
                .remove("pending.sha256.career_main." + account)
                .remove("pending.base.career_main." + account).commit();
        if (!revisionSaved) {
            android.util.Log.w("KeeyXCloudRestore", "Autosave committed and staging cleared, but Cloud revision metadata failed; next upload will require conflict review.");
            KxToast.make(this, "Save lokal aman. Baseline Cloud belum tersimpan; tinjau Cloud sebelum upload berikutnya.", Toast.LENGTH_LONG).show();
            return;
        }
        KxToast.make(this, "Pemulihan Cloud tersimpan aman di perangkat.", Toast.LENGTH_SHORT).show();
    }

    @Override protected void onStop() {
        autosaveNow();
        // Free tidak memiliki audio; hentikan defensif bila ada service lama yang masih hidup.
        if (!VipStatus.active(this)) {
            KxBackgroundSoundtrack.stop(this);
            if (MusicPlaybackService.isRunning()) {
                MusicPlaybackService.command(this, MusicPlaybackService.ACTION_STOP);
            }
        }
        // Bubble sistem baru boleh muncul setelah MainActivity benar-benar tidak terlihat.
        KxMusicBubble.setMainAppVisible(this, false);
        super.onStop();
    }

    @Override protected void onResume() {
        super.onResume();
        syncLauncherIcon();
        lastMusicVipState = VipStatus.active(this);
        if (lastMusicVipState) ExternalMediaSessionListener.promptIfNeeded(this);
        KxMusicBubble.setMainAppVisible(this, true);
        autosaveHandler.removeCallbacks(autosaveTick);
        autosaveHandler.postDelayed(autosaveTick, AUTOSAVE_INTERVAL_MS);
        KxFps.apply(this);
        floatingMusicUiActive = true;
        MusicPlaybackService.addPlaybackStateListener(floatingMusicPlaybackListener);
        installFloatingMusicControl();
        if (musicOverlay != null) musicOverlay.setActive(true);
        syncVolumeButton();
        floatingMusicHandler.removeCallbacks(floatingMusicSync);
        floatingMusicHandler.post(floatingMusicSync);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) { super.onWindowFocusChanged(hasFocus); if (hasFocus && shell != null) shell.reapplySystemBars(); }
    @Override protected void onPause() {
        // Dialog atau Activity sementara tidak boleh mematikan sesi VIP yang masih aktif.
        floatingMusicUiActive = false;
        MusicPlaybackService.removePlaybackStateListener(floatingMusicPlaybackListener);
        if (musicOverlay != null) musicOverlay.setActive(false);
        autosaveHandler.removeCallbacks(autosaveTick);
        floatingMusicHandler.removeCallbacks(floatingMusicSync);
        super.onPause();
    }
    @Override protected void onDestroy() {
        floatingMusicUiActive = false;
        MusicPlaybackService.removePlaybackStateListener(floatingMusicPlaybackListener);
        floatingMusicHandler.removeCallbacksAndMessages(null);
        autosaveHandler.removeCallbacksAndMessages(null);
        if (floatingMusicPopup != null) {
            try { floatingMusicPopup.dismiss(); } catch (RuntimeException ignored) { }
            floatingMusicPopup = null;
        }
        // Activity lama tidak boleh menerima event playback atau meninggalkan View overlay
        // setelah rotasi / konfigurasi layar membuat Activity baru.
        KxMusicOverlay oldOverlay = musicOverlay;
        musicOverlay = null;
        if (oldOverlay != null) {
            try {
                oldOverlay.setActive(false);
                oldOverlay.dispose();
            } catch (RuntimeException ignored) { }
        }
        try {
            if (floatingMusicButton != null
                    && floatingMusicButton.getParent() instanceof android.view.ViewGroup) {
                ((android.view.ViewGroup) floatingMusicButton.getParent()).removeView(floatingMusicButton);
            }
        } catch (RuntimeException ignored) { }
        floatingMusicButton = null;
        super.onDestroy();
    }

    private void showMusicScreen() {
        if (!VipStatus.active(this)) {
            new KxDialog(this).setTitle("Pemutar Musik VIP")
                    .setMessage("Semua fitur musik hanya tersedia untuk VIP. Akun Free tidak memutar soundtrack maupun audio apa pun dari KeeyX.")
                    .setPositiveButton("Lihat VIP", (d, w) -> { if (shell != null) shell.open("settings", "VIP"); })
                    .setNegativeButton("Tutup", null).show();
            return;
        }
        ScrollView scroll = new ScrollView(this); scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(dp(18),dp(20),dp(18),dp(24)); scroll.addView(page);
        page.addView(text(getString(R.string.music_screen_title),12,ACCENT,true));
        Button back=actionButton(getString(R.string.music_back_home)); back.setOnClickListener(v->{showHome();}); page.addView(back,margin(0,10,0,14));
        LinearLayout box=panel(); box.addView(text(getString(R.string.music_player_title),17,TEXT,true));
        box.addView(text(getString(R.string.music_player_description),12,MUTED,false),margin(0,5,0,12));
        Button choose=actionButton(getString(R.string.music_choose_files)); choose.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("audio/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*"});i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,REQUEST_MUSIC_FILES);}); box.addView(choose,matchWrap());
        Button legacyImport=actionButton(uiLabel("Import Playlist Backup (.json)"));
        legacyImport.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");startActivityForResult(i,REQUEST_LEGACY_PLAYLIST);});
        box.addView(legacyImport,margin(0,8,0,0));
        Button play=actionButton(getString(R.string.music_play_resume));play.setOnClickListener(v->MusicPlaybackService.command(this,MusicPlaybackService.ACTION_PLAY));box.addView(play,margin(0,8,0,0));
        Button pause=actionButton(getString(R.string.music_pause_button));pause.setOnClickListener(v->MusicPlaybackService.command(this,MusicPlaybackService.ACTION_PAUSE));box.addView(pause,margin(0,8,0,0));
        Button next=actionButton(getString(R.string.music_next_track));next.setOnClickListener(v->MusicPlaybackService.command(this,MusicPlaybackService.ACTION_NEXT));box.addView(next,margin(0,8,0,0));
        Button prev=actionButton(getString(R.string.music_previous_track));prev.setOnClickListener(v->MusicPlaybackService.command(this,MusicPlaybackService.ACTION_PREV));box.addView(prev,margin(0,8,0,0));
        Button mode=actionButton("Mode putar: "+MusicPlaybackService.playModeLabel(MusicPlaybackService.getPlayMode(this)));mode.setOnClickListener(v->{int newMode=(MusicPlaybackService.getPlayMode(this)+1)%3;MusicPlaybackService.setPlayMode(this,newMode);mode.setText("Mode putar: "+MusicPlaybackService.playModeLabel(newMode));});box.addView(mode,margin(0,8,0,0));
        Button stop=actionButton(getString(R.string.music_stop_player));stop.setOnClickListener(v->MusicPlaybackService.command(this,MusicPlaybackService.ACTION_STOP));box.addView(stop,margin(0,8,0,0));
        box.addView(text(getString(R.string.music_volume),13,TEXT,true),margin(0,14,0,4));
        SeekBar volume=new SeekBar(this);volume.setMax(100);volume.setProgress(getSharedPreferences("keeyx_native_music",0).getInt("volume",80));volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int value,boolean user){if(user)MusicPlaybackService.setVolume(MainActivity.this,value);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});box.addView(volume,matchWrap());
        page.addView(box,matchWrap());
        // Timer tidur (port dari sleepSet() pemutar lama): musik dijeda otomatis.
        LinearLayout sleep=panel(); sleep.addView(text("Timer tidur",15,TEXT,true));
        long sleepAt=MusicPlaybackService.sleepAt(this);
        TextView sleepState=text(sleepAt>0?"Aktif • musik dijeda pukul "+new java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(new java.util.Date(sleepAt)):"Tidak aktif",12,MUTED,false);
        sleep.addView(sleepState,margin(0,4,0,8));
        LinearLayout sleepRow=new LinearLayout(this);
        int[] mins={15,30,45,60,90};
        for(int k=0;k<mins.length;k++){final int m=mins[k];Button b=actionButton(m+"m");b.setTextSize(12);b.setPadding(dp(2),dp(2),dp(2),dp(2));
            b.setOnClickListener(v->{MusicPlaybackService.setSleepTimer(this,m);KxToast.make(this,"Musik akan dijeda dalam "+m+" menit",Toast.LENGTH_SHORT).show();showMusicScreen();});
            LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(0,dp(42),1f);if(k>0)sl.leftMargin=dp(6);sleepRow.addView(b,sl);}
        sleep.addView(sleepRow);
        Button sleepOff=actionButton("Matikan timer");sleepOff.setOnClickListener(v->{MusicPlaybackService.setSleepTimer(this,0);KxToast.make(this,"Timer tidur dimatikan",Toast.LENGTH_SHORT).show();showMusicScreen();});
        sleep.addView(sleepOff,margin(0,8,0,0));
        page.addView(sleep,margin(0,12,0,0));
        page.addView(text(getString(R.string.music_note),11,MUTED,false),margin(2,12,2,0));setContentView(scroll);
    }

    private void showFinanceScreen() {
        if (activeSave == null) {
            KxToast.make(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeFinanceRepository repo = new NativeFinanceRepository(activeSave);
            JSONObject overview = repo.getOverview();
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("KEUANGAN", 12, ACCENT, true));
            Button back = actionButton(getString(R.string.back_home));
            back.setOnClickListener(v -> { showHome(); });
            page.addView(back, margin(0, 10, 0, 14));
            addClubInfo(page, "Budget tersimpan", formatAmount(overview.optDouble("budget", 0)));
            addClubInfo(page, "Budget awal", formatAmount(overview.optDouble("start", 0)));
            addClubInfo(page, "Pendapatan mingguan", formatAmount(overview.optDouble("weekly_revenue", 0)));
            addClubInfo(page, "Alokasi gaji", formatAmount(overview.optDouble("wage_allocation", 0)));
            addClubInfo(page, "Biaya operasional", formatAmount(overview.optDouble("operations", 0)));
            addClubInfo(page, "Jumlah transaksi", String.valueOf(overview.optInt("ledger_entries", 0)));
            page.addView(text("RIWAYAT TERBARU", 11, ACCENT, true), margin(0, 12, 0, 8));
            JSONArray ledger = repo.getRecentLedger(30);
            for (int i = 0; i < ledger.length(); i++) {
                JSONObject item = ledger.optJSONObject(i);
                if (item == null) continue;
                String kind = item.optString("kind", "Transaksi");
                String amount = formatAmount(item.optDouble("amount", 0));
                String date = item.optString("date", item.optString("time", ""));
                page.addView(clubRow(kind + " • " + amount, date), margin(0, 0, 0, 5));
            }
            page.addView(text("Data hanya dibaca dari save. Belum ada transaksi yang diubah oleh layar ini.", 10, MUTED, false), margin(0, 10, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Data keuangan tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showTransferScreen() {
        if (activeSave == null) {
            KxToast.make(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeTransferRepository repo = new NativeTransferRepository(activeSave);
            JSONObject window = repo.getWindowStatus();
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("PASAR TRANSFER", 12, ACCENT, true));
            Button back = actionButton(getString(R.string.back_home));
            back.setOnClickListener(v -> { showHome(); });
            page.addView(back, margin(0, 10, 0, 14));
            addClubInfo(page, "Musim", String.valueOf(window.optInt("world_season", 0)));
            addClubInfo(page, "Jendela transfer", window.optString("window_id", "Tidak tersedia"));
            addClubInfo(page, "Batas jendela", window.optString("to", "Tidak tersedia"));
            addClubInfo(page, "Antrean beli / jual", window.optInt("buys_count", 0) + " / " + window.optInt("sells_count", 0));

            page.addView(text("CARI PEMAIN", 11, ACCENT, true), margin(0, 14, 0, 6));
            EditText search = editorTextField(page, "Nama atau posisi", "");
            Button searchButton = actionButton("Cari pemain di pasar");
            page.addView(searchButton, margin(0, 6, 0, 8));
            LinearLayout results = new LinearLayout(this);
            results.setOrientation(LinearLayout.VERTICAL);
            page.addView(results, matchWrap());
            searchButton.setOnClickListener(v -> {
                try {
                    results.removeAllViews();
                    JSONArray found = repo.searchPlayers(search.getText().toString(), 50);
                    for (int i = 0; i < found.length(); i++) {
                        JSONObject player = found.optJSONObject(i);
                        if (player == null) continue;
                        String id = player.optString("world_player_id", "");
                        String name = PlayerNames.formatDisplayName(player.optString("name", "Pemain"));
                        String detail = player.optString("position", "") + " • OVR " + player.optInt("overall", 0)
                                + " • Klub ID " + player.optLong("club_id", -1);
                        Button item = actionButton(name + " • " + detail);
                        item.setOnClickListener(x -> showTransferCommitDialog(id, name,
                                player.optLong("club_id", -1) == 0));
                        results.addView(item, margin(0, 0, 0, 5));
                    }
                    if (found.length() == 0) results.addView(text("Tidak ada pemain yang cocok.", 12, MUTED, false));
                } catch (Exception e) {
                    KxToast.make(this, safeMessage(e), Toast.LENGTH_LONG).show();
                }
            });

            page.addView(text("JUAL PEMAIN KLUB AKTIF", 11, ACCENT, true), margin(0, 14, 0, 8));
            // Keep the transfer market usable even when an imported save has
            // world data but no complete career/league state metadata.
            try {
                long activeClubId = new NativeClubLeagueRepository(activeSave).getCurrentClubId();
                if (activeClubId <= 0) {
                    page.addView(text("Klub aktif belum tersedia pada save ini.", 11, MUTED, false));
                } else {
                    JSONArray ownedPlayers = repo.listClubPlayers(activeClubId);
                    for (int i = 0; i < ownedPlayers.length(); i++) {
                        JSONObject player = ownedPlayers.optJSONObject(i);
                        if (player == null) continue;
                        String id = player.optString("world_player_id", "");
                        String name = PlayerNames.formatDisplayName(player.optString("name", "Pemain"));
                        Button sell = actionButton("Jual • " + name + " • "
                                + player.optString("position", "") + " • OVR "
                                + player.optInt("overall", 0));
                        sell.setOnClickListener(v -> showSellPlayerDialog(id, name, activeClubId, player.optDouble("value", 0)));
                        page.addView(sell, margin(0, 0, 0, 5));
                    }
                    if (ownedPlayers.length() == 0) {
                        page.addView(text("Tidak ada pemain klub aktif yang dapat ditampilkan.", 11, MUTED, false));
                    }
                }
            } catch (Exception clubStateError) {
                page.addView(text("Daftar jual pemain tidak tersedia: "
                        + safeMessage(clubStateError), 11, MUTED, false));
            }

            page.addView(text("FREE AGENT", 11, ACCENT, true), margin(0, 14, 0, 8));
            JSONArray freeAgents = repo.listFreeAgents(100);
            for (int i = 0; i < freeAgents.length(); i++) {
                JSONObject player = freeAgents.optJSONObject(i);
                if (player == null) continue;
                String id = player.optString("world_player_id", "");
                String name = PlayerNames.formatDisplayName(player.optString("name", "Pemain"));
                Button item = actionButton(name + " • " + player.optString("position", "")
                        + " • OVR " + player.optInt("overall", 0) + " • Rekrut");
                item.setOnClickListener(v -> showTransferCommitDialog(id, name, true));
                page.addView(item, margin(0, 0, 0, 5));
            }
            page.addView(text("RIWAYAT TRANSFER", 11, ACCENT, true), margin(0, 14, 0, 8));
            JSONArray history = repo.getTransferHistory(30);
            for (int i = 0; i < history.length(); i++) {
                JSONObject item = history.optJSONObject(i);
                if (item == null) continue;
                page.addView(clubRow(PlayerNames.formatDisplayName(item.optString("name", item.optString("player", "Transfer tercatat"))),
                        "Fee: " + item.optString("fee", "0") + " • " + item.optString("date", item.optString("season", "Riwayat tersimpan"))), margin(0, 0, 0, 5));
            }
            page.addView(text("Transaksi yang berhasil akan mengubah kepemilikan pemain, kontrak, payroll, anggaran klub, antrean jendela, dan riwayat pada save aktif. Ekspor .Xsave untuk menyimpan perubahan ke file.", 10, MUTED, false), margin(0, 12, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Pasar transfer tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showTransferCommitDialog(String playerId, String playerName, boolean freeAgent) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        EditText clubId = editorField(form, "ID klub tujuan", 1);
        EditText fee = editorField(form, "Biaya transfer (0 untuk free agent)", 0);
        EditText wage = editorField(form, "Gaji mingguan", 1);
        EditText years = editorField(form, "Durasi kontrak (tahun)", 2);
        if (freeAgent) fee.setText("0");
        new KxDialog(this).setTitle("Rekrut " + playerName).setView(form)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Konfirmasi transaksi", (dialog, which) -> {
                    try {
                        long target = Long.parseLong(clubId.getText().toString().trim());
                        double transferFee = Double.parseDouble(fee.getText().toString().trim());
                        double weeklyWage = Double.parseDouble(wage.getText().toString().trim());
                        int contractYears = Integer.parseInt(years.getText().toString().trim());
                        NativeTransferRepository repository = new NativeTransferRepository(activeSave);
                        JSONObject result = freeAgent
                                ? repository.signFreeAgent(playerId, target, weeklyWage, contractYears)
                                : repository.commitTransfer(playerId, target, transferFee, weeklyWage, contractYears);
                        if (!result.optBoolean("committed")) throw new IllegalStateException("Transaksi belum tersimpan.");
                        KxToast.make(this, "Transaksi berhasil. Ekspor .Xsave untuk menyimpan file.", Toast.LENGTH_LONG).show();
                        if (shell != null) shell.open("transfer", "Pasar"); else showTransferScreen();
                    } catch (Exception error) {
                        KxToast.make(this, "Transaksi ditolak: " + safeMessage(error), Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void showSellPlayerDialog(String playerId, String playerName, long sellerClubId, double suggestedFee) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        EditText clubId = editorField(form, "ID klub pembeli", 1);
        EditText fee = editorField(form, suggestedFee > 0
                ? "Harga jual (referensi nilai pasar)" : "Harga jual (wajib lebih dari 0)",
                suggestedFee > 0 ? (int) Math.ceil(suggestedFee) : 0);
        fee.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText wage = editorField(form, "Gaji mingguan di klub baru", 1);
        EditText years = editorField(form, "Durasi kontrak (tahun)", 2);
        new KxDialog(this).setTitle("Jual " + playerName).setView(form)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Konfirmasi penjualan", (dialog, which) -> {
                    try {
                        long buyer = Long.parseLong(clubId.getText().toString().trim());
                        String feeText = fee.getText() == null ? "" : fee.getText().toString().trim();
                        if (feeText.isEmpty()) throw new IllegalArgumentException("Harga jual wajib diisi.");
                        double transferFee = Double.parseDouble(feeText);
                        if (!Double.isFinite(transferFee) || transferFee <= 0)
                            throw new IllegalArgumentException("Harga jual harus lebih dari 0. Isi harga jual terlebih dahulu.");
                        double weeklyWage = Double.parseDouble(wage.getText().toString().trim());
                        int contractYears = Integer.parseInt(years.getText().toString().trim());
                        NativeTransferRepository repository = new NativeTransferRepository(activeSave);
                        JSONObject result = repository.sellPlayer(playerId, sellerClubId, buyer,
                                transferFee, weeklyWage, contractYears);
                        if (!result.optBoolean("committed"))
                            throw new IllegalStateException("Penjualan belum tersimpan.");
                        KxToast.make(this, "Pemain berhasil dijual. Ekspor .Xsave untuk menyimpan file.",
                                Toast.LENGTH_LONG).show();
                        if (shell != null) shell.open("transfer", "Pasar"); else showTransferScreen();
                    } catch (Exception error) {
                        KxToast.make(this, "Penjualan ditolak: " + safeMessage(error),
                                Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void showContractScreen() {
        if (activeSave == null) {
            KxToast.make(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeContractRepository repo = new NativeContractRepository(activeSave);
            JSONArray contracts = repo.listSquadContracts();
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("KONTRAK PEMAIN", 12, ACCENT, true));
            Button back = actionButton(getString(R.string.back_home));
            back.setOnClickListener(v -> { showHome(); });
            page.addView(back, margin(0, 10, 0, 14));
            page.addView(text(contracts.length() + " data kontrak terbaca", 13, MUTED, false), margin(0, 0, 0, 10));
            for (int i = 0; i < contracts.length(); i++) {
                JSONObject item = contracts.optJSONObject(i);
                if (item == null) continue;
                JSONObject contract = item.optJSONObject("contract");
                String name = PlayerNames.formatDisplayName(item.optString("player_name", "Pemain tanpa nama"));
                String wage = contract != null && contract.has("wage")
                        ? formatAmount(contract.optDouble("wage", 0))
                        : item.isNull("world_wage") ? "Tidak tersedia"
                        : formatAmount(item.optDouble("world_wage", 0));
                String until = contract != null ? contract.optString("until", "")
                        : item.optString("world_until", "");
                LinearLayout line = new LinearLayout(this);
                line.setGravity(android.view.Gravity.CENTER_VERTICAL);
                line.addView(clubRow(name + " • " + wage, "ID " + item.optString("card_id", "")
                        + (until.isEmpty() ? "" : " • Hingga " + until)),
                        new LinearLayout.LayoutParams(0, -2, 1f));
                Button renew = actionButton("Perpanjang");
                String cardId = item.optString("card_id", "");
                renew.setOnClickListener(v -> showContractRenewalDialog(cardId, name,
                        contract != null ? contract.optDouble("wage", 0) : item.optDouble("world_wage", 0),
                        contract != null ? contract.optInt("until", 0) : item.optInt("world_until", 0)));
                line.addView(renew, margin(8, 0, 0, 0));
                page.addView(line, margin(0, 0, 0, 6));
            }
            page.addView(text("Perpanjangan hanya tersedia pada karier Offline. Perubahan disimpan atomik ke kontrak kartu, data dunia, payroll klub, dan riwayat negosiasi.",
                    10, MUTED, false), margin(0, 12, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Data kontrak tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showContractRenewalDialog(String cardId, String playerName,
                                            double currentWage, int currentUntil) {
        if (!isOfflineCareerContext() || activeSave == null) {
            KxToast.make(this, "Perpanjangan kontrak hanya tersedia pada karier Offline.",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            int season = new NativeClubLeagueRepository(activeSave).getSeason();
            LinearLayout form = new LinearLayout(this);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(20), dp(8), dp(20), dp(4));
            EditText wage = editorField(form, "Gaji mingguan", 1);
            wage.setText(formatAmount(currentWage));
            EditText until = editorField(form, "Berakhir di akhir musim ke-", 2);
            until.setText(String.valueOf(currentUntil > season ? currentUntil : season + 3));
            new KxDialog(this).setTitle("Perpanjang kontrak · " + playerName).setView(form)
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Simpan", (dialog, which) -> {
                        if (!isOfflineCareerContext() || activeSave == null) {
                            KxToast.make(this, "Perpanjangan kontrak hanya tersedia pada karier Offline.",
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            double weeklyWage = Double.parseDouble(wage.getText().toString().trim());
                            int endSeason = Integer.parseInt(until.getText().toString().trim());
                            int years = endSeason - season;
                            if (!Double.isFinite(weeklyWage) || weeklyWage < 0)
                                throw new IllegalArgumentException("Gaji mingguan tidak valid");
                            if (years < 1 || years > 5)
                                throw new IllegalArgumentException("Durasi harus 1–5 musim dari sekarang");
                            JSONObject result = new NativeContractRepository(activeSave)
                                    .commitRenewal(cardId, weeklyWage, years);
                            if (!result.optBoolean("committed"))
                                throw new IllegalStateException("Kontrak belum tersimpan");
                            KxToast.make(this, "Kontrak diperbarui. Payroll klub: "
                                    + formatAmount(result.optDouble("payroll_after")),
                                    Toast.LENGTH_LONG).show();
                            showContractScreen();
                        } catch (Exception error) {
                            KxToast.make(this, "Perpanjangan ditolak: " + safeMessage(error),
                                    Toast.LENGTH_LONG).show();
                        }
                    }).show();
        } catch (Exception error) {
            KxToast.make(this, "Data kontrak tidak dapat dibaca: " + safeMessage(error),
                    Toast.LENGTH_LONG).show();
        }
    }

    private String formatAmount(double amount) {
        return String.format(java.util.Locale.US, "%.2f", amount);
    }

    private void showClubLeagueScreen() {
        if (activeSave == null) {
            KxToast.make(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeClubLeagueRepository repo = new NativeClubLeagueRepository(activeSave);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("KLUB & LIGA", 12, ACCENT, true));
            Button back = actionButton(getString(R.string.back_home));
            back.setOnClickListener(v -> { showHome(); });
            page.addView(back, margin(0, 10, 0, 14));

            JSONObject current = repo.getCurrentClub();
            JSONObject competition = null;
            long competitionId = repo.getCompetitionId();
            if (current == null) {
                addClubInfo(page, "Klub aktif tidak ditemukan", "ID klub: " + repo.getCurrentClubId());
            } else {
                addClubInfo(page, current.optString("name", "Klub " + repo.getCurrentClubId()),
                        "ID " + repo.getCurrentClubId() + " • Musim " + repo.getSeason()
                                + " • Fixture " + repo.getCurrentFixture());
            }
            addClubInfo(page, "Kompetisi", "Competition ID: " + competitionId);

            java.util.List<JSONObject> clubs = repo.getLeagueClubs(competitionId);
            addClubInfo(page, "Peserta liga", clubs.size() + " klub terdaftar");
            for (JSONObject club : clubs) {
                String clubName = club.optString("name", "Klub " + club.optLong("club_id"));
                String extra = "ID " + club.optLong("club_id");
                page.addView(clubRow(clubName, extra), margin(0, 0, 0, 6));
            }

            JSONObject next = repo.getNextScheduledFixture();
            if (next == null) {
                addClubInfo(page, "Jadwal berikutnya", "Tidak ada fixture mendatang yang belum tercatat.");
            } else {
                StringBuilder detail = new StringBuilder("Fixture ").append(next.optInt("fixture", -1));
                if (next.has("date")) detail.append(" • ").append(next.optString("date"));
                if (next.has("round")) detail.append(" • ").append(next.optString("round"));
                addClubInfo(page, "Jadwal berikutnya", detail.toString());
                JSONArray matches = next.optJSONArray("matches");
                if (matches != null) {
                    for (int i = 0; i < matches.length(); i++) {
                        JSONObject match = matches.optJSONObject(i);
                        if (match == null) continue;
                        JSONObject home = repo.getClub(match.optLong("home_team_id", -1));
                        JSONObject away = repo.getClub(match.optLong("away_team_id", -1));
                        String hn = home == null ? "Home " + match.optLong("home_team_id") : home.optString("name", "Home");
                        String an = away == null ? "Away " + match.optLong("away_team_id") : away.optString("name", "Away");
                        page.addView(clubRow(hn + " vs " + an, "Pertandingan " + (i + 1)), margin(0, 0, 0, 6));
                    }
                }
            }

            java.util.List<JSONObject> table = repo.getRecordedStandings(competitionId);
            addClubInfo(page, "Klasemen", table.size() + " klub • dihitung dari hasil pertandingan yang tercatat");
            LinearLayout heading = new LinearLayout(this);
            heading.setPadding(dp(10), dp(8), dp(10), dp(8));
            heading.setBackgroundColor(PANEL);
            heading.addView(text("#  Klub", 11, ACCENT, true), new LinearLayout.LayoutParams(0, -2, 1f));
            heading.addView(text("M  SG  P", 11, ACCENT, true));
            page.addView(heading, margin(0, 0, 0, 5));
            for (JSONObject row : table) {
                String name = row.optInt("rank") + ".  " + row.optString("name");
                String stats = row.optInt("played") + "  " + row.optInt("gd") + "  " + row.optInt("points");
                LinearLayout line = new LinearLayout(this);
                line.setGravity(Gravity.CENTER_VERTICAL);
                line.setPadding(dp(10), dp(10), dp(10), dp(10));
                line.addView(text(name, 12, TEXT, row.optLong("club_id") == repo.getCurrentClubId()),
                        new LinearLayout.LayoutParams(0, -2, 1f));
                line.addView(text(stats, 11, MUTED, true));
                page.addView(line, margin(0, 0, 0, 3));
            }
            page.addView(text("Klasemen ini merupakan hasil perhitungan dari hasil pertandingan yang tersimpan; bukan prediksi atau klasemen live.",
                    10, MUTED, false), margin(0, 10, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Data klub/liga tidak dapat dibaca: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void addClubInfo(LinearLayout parent, String title, String detail) {
        LinearLayout card = panel();
        card.addView(text(title, 15, TEXT, true));
        card.addView(text(detail, 11, MUTED, false), margin(0, 4, 0, 0));
        parent.addView(card, margin(0, 0, 0, 8));
    }

    private View clubRow(String title, String subtitle) {
        LinearLayout row = panel();
        row.addView(text(title, 13, TEXT, true));
        row.addView(text(subtitle, 10, MUTED, false), margin(0, 3, 0, 0));
        return row;
    }

    private void showPlayerList() {
        if (activeSave != null) { career().showPlayers(); return; }
        if (activeSave == null) {
            KxToast.make(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeSaveRepository repository = new NativeSaveRepository(activeSave);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("DAFTAR PEMAIN", 12, ACCENT, true));
            page.addView(text(repository.getPlayerCount() + " pemain ditemukan", 18, TEXT, true), margin(0, 8, 0, 12));
            Button back = actionButton(getString(R.string.back_home));
            back.setOnClickListener(v -> { showHome(); });
            page.addView(back, margin(0, 0, 0, 12));
            java.util.List<NativeSaveRepository.PlayerRecord> players = repository.getPlayers();
            // Render every player in the active save; do not silently truncate at 250.
            for (int i = 0; i < players.size(); i++) {
                NativeSaveRepository.PlayerRecord player = players.get(i);
                LinearLayout item = panel();
                String displayName = PlayerNames.formatDisplayName(
                        player.name == null || player.name.trim().isEmpty()
                                ? "Nama belum tersedia • Card " + player.card : player.name);
                item.addView(text(displayName, 14, TEXT, true));
                JSONObject playerData = player.getDataCopy();
                JSONArray playerParams = playerData.optJSONArray("parameters");
                int positionId = playerParams == null ? 0 : playerParams.optInt(NativePlayerEditorRepository.PARAM_POSITION, 0);
                int uniformNumber = playerData.optInt("uniform_number", 0);
                item.addView(text("OVR " + player.overall + " • "
                                + (uniformNumber > 0 ? "#" + uniformNumber + " • " : "")
                                + "Posisi ID " + positionId + " • Card " + player.card,
                        11, MUTED, false), margin(0, 4, 0, 0));
                item.setOnClickListener(v -> showPlayerEditor(player.card, displayName, player.overall,
                        uniformNumber));
                page.addView(item, margin(0, 0, 0, 7));
            }
            page.addView(text("Seluruh " + players.size() + " pemain ditampilkan dari save aktif.", 11, MUTED, false), margin(0, 8, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Gagal membaca pemain: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showSquadScreen() {
        if (activeSave == null) {
            KxToast.make(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            NativeSquadRepository squad = new NativeSquadRepository(activeSave);
            NativeSaveRepository playersRepository = new NativeSaveRepository(activeSave);
            ScrollView scroll = new ScrollView(this);
            scroll.setBackgroundColor(BG);
            LinearLayout page = new LinearLayout(this);
            page.setOrientation(LinearLayout.VERTICAL);
            page.setPadding(dp(18), dp(20), dp(18), dp(24));
            scroll.addView(page);
            page.addView(text("SKUAD & FORMASI", 12, ACCENT, true));
            page.addView(text(squad.getSquadName().isEmpty() ? "Skuad utama" : squad.getSquadName(),
                    19, TEXT, true), margin(0, 7, 0, 4));
            page.addView(text(squad.getPlayerCount() + " pemain terdaftar", 12, MUTED, false), margin(0, 0, 0, 12));
            if (shell == null) {
                Button back = actionButton(getString(R.string.back_home));
                back.setOnClickListener(v -> { showHome(); });
                page.addView(back, margin(0, 0, 0, 12));
            }

            int formationCount = squad.getFormationCount();
            page.addView(text("FORMASI TERSIMPAN: " + formationCount, 11, ACCENT, true), margin(0, 0, 0, 7));
            for (int fi = 0; fi < formationCount; fi++) {
                final int formationIndex = fi;
                LinearLayout formationCard = panel();
                formationCard.addView(text("Preset formasi " + (fi + 1), 14, TEXT, true));
                formationCard.addView(text(squad.getFormationSummary(fi), 12, MUTED, false), margin(0, 5, 0, 8));
                LinearLayout formationActions = new LinearLayout(this);
                Button offensive = compactButton("Edit ofensif");
                offensive.setOnClickListener(v -> showFormationPointPicker(formationIndex, false));
                formationActions.addView(offensive, new LinearLayout.LayoutParams(0, dp(44), 1f));
                Button defensive = compactButton("Edit defensif");
                LinearLayout.LayoutParams defensiveLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                defensiveLp.leftMargin = dp(8);
                defensive.setOnClickListener(v -> showFormationPointPicker(formationIndex, true));
                formationActions.addView(defensive, defensiveLp);
                formationCard.addView(formationActions);
                page.addView(formationCard, margin(0, 0, 0, 7));
            }

            int captainIndex = -1;
            for (int i = 0; i < squad.getPlayerCount(); i++) {
                JSONObject entry = squad.getPlayerEntryCopy(i);
                JSONObject id = entry.optJSONObject("gameplayer_id");
                if (id == null) continue;
                long gameId = id.optLong("id", Long.MIN_VALUE);
                long serial = id.optLong("serial", Long.MIN_VALUE);
                int slot = squad.getSlotForPlayer(i);
                NativeSaveRepository.PlayerRecord record = playersRepository.getPlayerByGameplayerId(gameId, serial);
                String name = PlayerNames.formatDisplayName(
                        record == null || record.name == null || record.name.trim().isEmpty()
                                ? "Pemain " + (i + 1) : record.name);
                int number = entry.optInt("uniform_number", 0);
                if (i == squad.getCaptainPlayerListIndex()) captainIndex = i;
                LinearLayout card = panel();
                String slotName = slot == NativeSquadRepository.RESERVE_SLOT ? "Cadangan / tidak dipasang"
                        : slot < 11 ? "Starter • posisi " + (slot + 1) : "Cadangan • slot " + (slot - 10);
                card.addView(text((number > 0 ? "#" + number + "  " : "") + name, 14, TEXT, true));
                card.addView(text(slotName + (i == squad.getCaptainPlayerListIndex() ? " • KAPTEN" : ""), 12, MUTED, false), margin(0, 4, 0, 8));
                LinearLayout actions = new LinearLayout(this);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                Button assign = compactButton("Atur slot");
                assign.setOnClickListener(v -> showSquadSlotPicker(gameId, serial));
                actions.addView(assign, new LinearLayout.LayoutParams(0, dp(44), 1f));
                Button reserve = compactButton("Cadangkan");
                LinearLayout.LayoutParams reserveLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                reserveLp.leftMargin = dp(6);
                reserve.setOnClickListener(v -> {
                    try { squad.movePlayerToReserve(gameId, serial); KxToast.make(this, uiLabel("Pemain dipindahkan ke cadangan."), Toast.LENGTH_SHORT).show(); showSquadScreen(); }
                    catch (Exception e) { KxToast.make(this, safeMessage(e), Toast.LENGTH_LONG).show(); }
                });
                actions.addView(reserve, reserveLp);
                Button captain = compactButton("Kapten");
                LinearLayout.LayoutParams captainLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                captainLp.leftMargin = dp(6);
                captain.setOnClickListener(v -> {
                    try { squad.setCaptain(gameId, serial); KxToast.make(this, uiLabel("Kapten diperbarui."), Toast.LENGTH_SHORT).show(); showSquadScreen(); }
                    catch (Exception e) { KxToast.make(this, safeMessage(e), Toast.LENGTH_LONG).show(); }
                });
                actions.addView(captain, captainLp);
                card.addView(actions);
                page.addView(card, margin(0, 0, 0, 7));
            }
            if (captainIndex < 0) page.addView(text("Kapten belum ditentukan.", 12, MUTED, false));
            page.addView(text("Perubahan tersimpan di memori save. Gunakan Ekspor Save dari Beranda untuk menyimpan file.",
                    12, MUTED, false), margin(0, 12, 0, 0));
            setContentView(scroll);
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Gagal membaca skuad: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showFormationPointPicker(int formationIndex, boolean defensive) {
        try {
            NativeSquadRepository repo = new NativeSquadRepository(activeSave);
            int count = repo.getFormationPointCount(formationIndex, defensive);
            if (count == 0) {
                KxToast.make(this, uiLabel("Titik formasi tidak tersedia."), Toast.LENGTH_SHORT).show();
                return;
            }
            String[] labels = new String[count];
            for (int i = 0; i < count; i++) {
                JSONObject point = repo.getFormationPoint(formationIndex, defensive, i);
                labels[i] = "Pemain " + (i + 1) + "  •  X " + point.optInt("position_x")
                        + " / Y " + point.optInt("position_y");
            }
            new KxDialog(this)
                    .setTitle(defensive ? "Titik formasi defensif" : "Titik formasi ofensif")
                    .setItems(labels, (dialog, which) -> showFormationPointEditor(formationIndex, defensive, which))
                    .show();
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Gagal membaca titik formasi: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showFormationPointEditor(int formationIndex, boolean defensive, int pointIndex) {
        try {
            NativeSquadRepository repo = new NativeSquadRepository(activeSave);
            JSONObject point = repo.getFormationPoint(formationIndex, defensive, pointIndex);
            LinearLayout form = new LinearLayout(this);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(20), dp(8), dp(20), 0);
            form.addView(text("Koordinat X (0–100)", 12, MUTED, true));
            EditText xInput = new EditText(this);
            xInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            xInput.setSingleLine(true);
            xInput.setText(String.valueOf(point.optInt("position_x", 50)));
            form.addView(xInput);
            form.addView(text("Koordinat Y (0–100)", 12, MUTED, true), margin(0, 8, 0, 0));
            EditText yInput = new EditText(this);
            yInput.setInputType(InputType.TYPE_CLASS_NUMBER);
            yInput.setSingleLine(true);
            yInput.setText(String.valueOf(point.optInt("position_y", 50)));
            form.addView(yInput);
            new KxDialog(this)
                    .setTitle(uiLabel("Edit titik pemain ") + (pointIndex + 1))
                    .setView(form)
                    .setNegativeButton(getString(R.string.cancel), null)
                    .setPositiveButton(uiLabel("Simpan"), (dialog, which) -> {
                        try {
                            int x = Integer.parseInt(xInput.getText().toString().trim());
                            int y = Integer.parseInt(yInput.getText().toString().trim());
                            new NativeSquadRepository(activeSave).setFormationPosition(
                                    formationIndex, defensive, pointIndex, x, y);
                            KxToast.make(this, uiLabel("Koordinat formasi diperbarui."), Toast.LENGTH_SHORT).show();
                            showSquadScreen();
                        } catch (Exception error) {
                            KxToast.make(this, uiLabel("Gagal menyimpan titik: ") + safeMessage(error), Toast.LENGTH_LONG).show();
                        }
                    }).show();
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Titik formasi tidak dapat dibuka: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void showSquadSlotPicker(long gameplayerId, long serial) {
        final String[] labels = new String[23];
        for (int i = 0; i < 11; i++) labels[i] = "Starter " + (i + 1);
        for (int i = 11; i < 23; i++) labels[i] = "Cadangan " + (i - 10);
        new KxDialog(this)
                .setTitle(uiLabel("Pilih posisi skuad"))
                .setItems(labels, (dialog, which) -> {
                    try {
                        NativeSquadRepository repo = new NativeSquadRepository(activeSave);
                        repo.assignPlayerToSlot(gameplayerId, serial, which);
                        KxToast.make(this, uiLabel("Susunan skuad diperbarui."), Toast.LENGTH_SHORT).show();
                        showSquadScreen();
                    } catch (Exception error) {
                        KxToast.make(this, uiLabel("Gagal mengatur slot: ") + safeMessage(error), Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void showPlayerEditor(String card, String playerName, int currentOverall, int currentNumber) {
        try {
            NativePlayerEditorRepository editor = new NativePlayerEditorRepository(activeSave, PlayerEditorAccessPolicy.Mode.OFFLINE);
            JSONObject player = editor.getPlayer(card);
            if (player == null) throw new IllegalStateException("Data pemain tidak ditemukan.");
            JSONArray params = player.optJSONArray("parameters");
            if (params == null) throw new IllegalStateException("Atribut pemain tidak tersedia.");

            // Cosmetic edit state is read separately from gameplay parameters so the
            // editor never changes player stats when a visual option is selected.
            JSONObject savedAppearance = editor.getAppearance(card);
            JSONArray originalAccessories = editor.getAccessories(card);
            String rawKit = savedAppearance.optString("kit_id", savedAppearance.optString("kit", "home_red"));
            String rawBoots = savedAppearance.optString("boot_id", savedAppearance.optString("boots", "classic_black"));
            String rawHair = savedAppearance.optString("hair_id", savedAppearance.optString("hair", "default"));
            String rawTattoo = savedAppearance.optString("tattoo_id", savedAppearance.optString("tattoo", "none"));
            String rawSleeve = savedAppearance.optString("sleeve", "short");
            String rawSocks = savedAppearance.optString("socks_id", savedAppearance.optString("socks", "middle"));
            String rawMovement = savedAppearance.optString("movement_style", "natural");
            boolean hasTattoos = savedAppearance.optBoolean("has_tattoos", !"none".equals(rawTattoo) && !rawTattoo.isEmpty());

            String displayKit = ("home_red".equals(rawKit) || "away_white".equals(rawKit) || "goalkeeper".equals(rawKit))
                    ? rawKit : "home_red";
            String displayBoots = ("classic_black".equals(rawBoots) || "white".equals(rawBoots)
                    || "red".equals(rawBoots) || "blue".equals(rawBoots) || "gold".equals(rawBoots))
                    ? rawBoots : "classic_black";
            String displayHair = ("default".equals(rawHair) || "short".equals(rawHair) || "curly".equals(rawHair))
                    ? rawHair : "default";
            String displayTattoo = !hasTattoos ? "none"
                    : (("pattern_01".equals(rawTattoo) || "pattern_02".equals(rawTattoo)) ? rawTattoo : "pattern_01");
            String displaySleeve = ("short".equals(rawSleeve) || "long".equals(rawSleeve)) ? rawSleeve : "short";
            String displaySocks = ("middle".equals(rawSocks) || "long".equals(rawSocks)
                    || "short".equals(rawSocks) || "noguard".equals(rawSocks)) ? rawSocks : "middle";
            String displayMovement = ("natural".equals(rawMovement) || "power".equals(rawMovement)
                    || "agile".equals(rawMovement) || "classic".equals(rawMovement)) ? rawMovement : "natural";

            String rawAccessory = originalAccessories.length() > 0
                    ? originalAccessories.optString(0, "none") : "none";
            String displayAccessory = rawAccessory;
            if ("captain_band".equals(rawAccessory)) displayAccessory = "captain_armband";
            else if ("wrist_tape".equals(rawAccessory)) displayAccessory = "wristband";
            if (!("none".equals(displayAccessory) || "wristband".equals(displayAccessory)
                    || "gloves".equals(displayAccessory) || "captain_armband".equals(displayAccessory)
                    || "face_mask".equals(displayAccessory) || "headband".equals(displayAccessory)
                    || "ankle_tape".equals(displayAccessory))) displayAccessory = "none";

            KxUi appearanceUi = KxUi.current();
            if (appearanceUi == null) appearanceUi = new KxUi(this, KxUi.lastColors(this));
            final String initialAccessoryChoice = displayAccessory;
            final JSONArray savedAccessorySnapshot = new JSONArray(originalAccessories.toString());
            final String savedRawKit = rawKit;
            final String savedRawBoots = rawBoots;
            final String savedRawHair = rawHair;
            final String savedRawTattoo = rawTattoo;
            final String savedRawSleeve = rawSleeve;
            final String savedRawSocks = rawSocks;
            final String savedRawMovement = rawMovement;
            final String initialKitChoice = displayKit;
            final String initialBootChoice = displayBoots;
            final String initialHairChoice = displayHair;
            final String initialTattooChoice = displayTattoo;
            final String initialSleeveChoice = displaySleeve;
            final String initialSocksChoice = displaySocks;
            final String initialMovementChoice = displayMovement;

            // Load the source-verified PES18 catalogue independently of the legacy colour swatches.
            // A selected model is persisted as metadata only until its skin/renderer rig is approved.
            Pes18BootCatalogRepository loadedBootCatalog = null;
            try {
                loadedBootCatalog = Pes18BootCatalogRepository.load(getAssets());
            } catch (Exception catalogError) {
                // Keep the rest of the player editor usable when the optional catalogue is unavailable.
            }
            final Pes18BootCatalogRepository bootCatalog = loadedBootCatalog;
            final Pes18BootCatalogRepository.BootModel[] selectedBootModel =
                    new Pes18BootCatalogRepository.BootModel[1];
            if (bootCatalog != null) {
                try {
                    int savedBootModelId = editor.getBootSelection(card).optInt("boot_model_id", 0);
                    if (savedBootModelId > 0) selectedBootModel[0] = bootCatalog.findById(savedBootModelId);
                } catch (Exception ignored) { }
            }

            KxPlayerAppearancePreview appearancePreview = new KxPlayerAppearancePreview(
                    this, appearanceUi, card, playerName, currentNumber,
                    params.optInt(NativePlayerEditorRepository.PARAM_POSITION, 0) == 0,
                    card,
                    params.optInt(NativePlayerEditorRepository.PARAM_HEIGHT_CM, 180),
                    params.optInt(NativePlayerEditorRepository.PARAM_WEIGHT_KG, 75),
                    new int[]{ACCENT, TEXT},
                    new KxPlayerAppearancePreview.Listener() {
                        @Override public void onAppearanceChanged(String kitId, String bootsId,
                                String hairId, String tattooId, String sleeveId,
                                String accessoriesId, String socksId, String movementStyleId) {
                            // Selection state is read atomically when the user presses Save.
                        }
                    });
            appearancePreview.setInitialAppearance(displayKit, displayBoots, displayHair,
                    displayTattoo, displaySleeve, displayAccessory, displaySocks, displayMovement);

            LinearLayout form = new LinearLayout(this);
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(20), dp(8), dp(20), dp(4));
            ScrollView editorScroll = new ScrollView(this);
            editorScroll.setFillViewport(false);
            editorScroll.addView(form);

            form.addView(text("PENAMPILAN PEMAIN", 12, ACCENT, true), margin(0, 10, 0, 4));
            form.addView(appearancePreview, margin(0, 0, 0, 10));

            form.addView(text("MODEL SEPATU PES 2018", 12, ACCENT, true), margin(0, 8, 0, 4));
            Button bootCatalogButton = actionButton("Pilih model sepatu dari katalog PES18");
            TextView bootCatalogStatus = text("", 11, MUTED, false);
            refreshPes18BootSelectionSummary(selectedBootModel[0], bootCatalogButton,
                    bootCatalogStatus, bootCatalog != null);
            bootCatalogButton.setEnabled(bootCatalog != null);
            bootCatalogButton.setOnClickListener(v -> showPes18BootBrandDialog(
                    bootCatalog, selectedBootModel, bootCatalogButton, bootCatalogStatus));
            form.addView(bootCatalogButton, margin(0, 0, 0, 3));
            form.addView(bootCatalogStatus, margin(0, 0, 0, 10));

            // The 100117 source assembly is a local diagnostic preview, not a production player assignment.
            if (KxPes18Player100117Preview.matchesPlayer(player)) {
                Button modelPreviewButton = actionButton("Lihat preview model PES 2018");
                modelPreviewButton.setOnClickListener(v -> {
                    Intent previewIntent = new Intent(this, KxGlbViewerActivity.class);
                    previewIntent.putExtra(KxGlbViewerActivity.EXTRA_ASSET,
                            KxPes18Player100117Preview.UNIFORM_STACK_ASSET_PATH);
                    startActivity(previewIntent);
                });
                form.addView(modelPreviewButton, margin(0, 4, 0, 4));
                form.addView(text(KxPes18Player100117Preview.uniformStackStatusDescription(),
                        11, MUTED, false), margin(0, 0, 0, 6));

                Button bootsBodyPreviewButton = actionButton("Impor preview BODY + sepatu PES18");
                bootsBodyPreviewButton.setOnClickListener(v -> {
                    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    picker.addCategory(Intent.CATEGORY_OPENABLE);
                    picker.setType("*/*");
                    picker.putExtra(Intent.EXTRA_MIME_TYPES,
                            new String[]{"model/gltf-binary", "application/octet-stream"});
                    picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(picker, REQUEST_PES_BOOTS_BODY_PREVIEW);
                });
                form.addView(bootsBodyPreviewButton, margin(0, 0, 0, 4));
                form.addView(text(
                        "Pilih boots100117-body-boots-restpose-candidate.glb dari artifact CI. " +
                        "Preview ini hanya untuk pemeriksaan rest-pose; bukan animasi atau aset gameplay produksi.",
                        11, MUTED, false), margin(0, 0, 0, 10));
            }

            // This user-supplied hybrid is labelled player 3214. Keep it separate from 100117.
            if (KxPes18Player100117Preview.matchesHybridCandidatePlayer(player)) {
                Button hybridPreviewButton = actionButton("Impor preview FACE hybrid 3214");
                hybridPreviewButton.setOnClickListener(v -> {
                    Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    picker.addCategory(Intent.CATEGORY_OPENABLE);
                    picker.setType("*/*");
                    picker.putExtra(Intent.EXTRA_MIME_TYPES,
                            new String[]{"model/gltf-binary", "application/octet-stream"});
                    picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivityForResult(picker, REQUEST_PES_HYBRID_PREVIEW);
                });
                form.addView(hybridPreviewButton, margin(0, 4, 0, 4));
                form.addView(text(KxPes18Player100117Preview.hybridCandidateStatusDescription(),
                        11, MUTED, false), margin(0, 0, 0, 10));
            }

            EditText nameInput = editorTextField(form, "Nama pemain", PlayerNames.formatDisplayName(player.optString("name", playerName == null ? "" : playerName)));
            EditText overallInput = editorField(form, "Overall (0–150)", currentOverall);
            EditText numberInput = editorField(form, "Nomor punggung (0–99)", currentNumber);
            String[] positionIds = new String[13];
            for (int i = 0; i < positionIds.length; i++) positionIds[i] = "Posisi ID " + i;
            android.widget.Spinner positionInput = new android.widget.Spinner(this);
            positionInput.setAdapter(new android.widget.ArrayAdapter<String>(this,
                    android.R.layout.simple_spinner_dropdown_item, positionIds));
            positionInput.setSelection(Math.max(0, Math.min(12, params.optInt(NativePlayerEditorRepository.PARAM_POSITION, 0))));
            form.addView(text("Posisi pemain", 12, MUTED, true), margin(0, 8, 0, 2));
            form.addView(positionInput, matchWrap());
            EditText heightInput = editorField(form, "Tinggi badan (cm)", params.optInt(NativePlayerEditorRepository.PARAM_HEIGHT_CM, 180));
            EditText weightInput = editorField(form, "Berat badan (kg)", params.optInt(NativePlayerEditorRepository.PARAM_WEIGHT_KG, 75));
            EditText footInput = editorField(form, "Kaki dominan (0 = kiri, 1 = kanan)", params.optInt(NativePlayerEditorRepository.PARAM_DOMINANT_FOOT, 1));
            // Expose the existing source-backed editor attributes without guessing
            // semantic labels for parameter slots whose mapping is not documented.
            java.util.ArrayList<Integer> editableIndexes = new java.util.ArrayList<>();
            java.util.ArrayList<EditText> editableInputs = new java.util.ArrayList<>();
            form.addView(text("ATRIBUT PEMAIN (indeks data asli)", 12, ACCENT, true), margin(0, 12, 0, 4));
            for (int parameterIndex = NativePlayerEditorRepository.PARAM_ATTRIBUTE_FIRST;
                 parameterIndex <= NativePlayerEditorRepository.PARAM_ATTRIBUTE_LAST; parameterIndex++) {
                if (parameterIndex == NativePlayerEditorRepository.PARAM_FORM || parameterIndex >= params.length()) continue;
                editableIndexes.add(parameterIndex);
                editableInputs.add(editorField(form, "Atribut " + parameterIndex + " (0–120)", params.optInt(parameterIndex, 0)));
            }
            CheckBox lockedInput = new CheckBox(this);
            lockedInput.setText("Kunci pemain (is_lock)");
            lockedInput.setTextColor(TEXT);
            lockedInput.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
            lockedInput.setChecked("YES".equalsIgnoreCase(player.optString("is_lock", "NO")));
            form.addView(lockedInput, margin(0, 10, 0, 0));
            form.addView(text("Perubahan disimpan ke data save aktif. Ekspor save dari beranda untuk menulis file .Xsave.", 11, MUTED, false), margin(0, 10, 0, 0));

            new KxDialog(this)
                    .setTitle(playerName == null || playerName.trim().isEmpty() ? "Edit Pemain" : PlayerNames.formatDisplayName(playerName))
                    .setView(editorScroll)
                    .setNegativeButton(getString(R.string.cancel), null)
                    .setPositiveButton(uiLabel("Simpan"), (dialog, which) -> {
                        try {
                            int overall = parseEditorValue(overallInput, "Overall");
                            int number = parseEditorValue(numberInput, "Nomor punggung");
                            int position = positionInput.getSelectedItemPosition();
                            String playerNameValue = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
                            if (playerNameValue.isEmpty()) throw new IllegalArgumentException("Nama pemain wajib diisi.");
                            int height = parseEditorValue(heightInput, "Tinggi badan");
                            int weight = parseEditorValue(weightInput, "Berat badan");
                            int foot = parseEditorValue(footInput, "Kaki dominan");
                            int[] attributeIndexes = new int[editableIndexes.size()];
                            int[] attributeValues = new int[editableInputs.size()];
                            for (int i = 0; i < editableInputs.size(); i++) {
                                attributeIndexes[i] = editableIndexes.get(i);
                                attributeValues[i] = parseEditorValue(editableInputs.get(i), "Atribut " + attributeIndexes[i]);
                                if (attributeValues[i] < 0 || attributeValues[i] > 120)
                                    throw new IllegalArgumentException("Atribut harus 0–120.");
                            }
                            NativePlayerEditorRepository repo = new NativePlayerEditorRepository(activeSave, PlayerEditorAccessPolicy.Mode.OFFLINE);
                            repo.setName(card, playerNameValue);
                            repo.setOverall(card, overall);
                            repo.setUniformNumber(card, number);
                            repo.setPosition(card, position);
                            repo.setPhysicalProfile(card, height, weight, foot);
                            repo.setAttributes(card, attributeIndexes, attributeValues);
                            repo.setLocked(card, lockedInput.isChecked());

                            String selectedKit = appearancePreview.kitId();
                            String selectedBoots = appearancePreview.bootsId();
                            String selectedHair = appearancePreview.hairId();
                            String selectedTattoo = appearancePreview.tattooId();
                            String selectedSleeve = appearancePreview.sleeveId();
                            String selectedSocks = appearancePreview.socksId();
                            String selectedMovement = appearancePreview.movementStyleId();
                            // Preserve legacy/unknown IDs when the player did not change that selector.
                            repo.setAppearance(card,
                                    selectedKit.equals(initialKitChoice) ? savedRawKit : selectedKit,
                                    selectedBoots.equals(initialBootChoice) ? savedRawBoots : selectedBoots,
                                    selectedHair.equals(initialHairChoice) ? savedRawHair : selectedHair,
                                    !"none".equals(selectedTattoo),
                                    selectedTattoo.equals(initialTattooChoice) ? savedRawTattoo : selectedTattoo,
                                    selectedSleeve.equals(initialSleeveChoice) ? savedRawSleeve : selectedSleeve,
                                    selectedSocks.equals(initialSocksChoice) ? savedRawSocks : selectedSocks,
                                    selectedMovement.equals(initialMovementChoice) ? savedRawMovement : selectedMovement);
                            String selectedAccessory = appearancePreview.accessoriesId();
                            if (!selectedAccessory.equals(initialAccessoryChoice)) {
                                java.util.ArrayList<String> accessories = new java.util.ArrayList<>();
                                if (!"none".equals(selectedAccessory)) accessories.add(selectedAccessory);
                                repo.setAccessories(card, accessories);
                            } else {
                                // Preserve multi-slot and legacy accessory IDs when untouched.
                                repo.setAccessories(card, toStringList(savedAccessorySnapshot));
                            }
                            // Preserve the legacy colour ID and store the selected source PES18 model separately.
                            if (selectedBootModel[0] != null) {
                                repo.setBootSelection(card, selectedBootModel[0]);
                            }
                            KxToast.make(this, uiLabel("Profil pemain diperbarui di memori save. Ekspor save untuk menyimpan file."), Toast.LENGTH_LONG).show();
                            showPlayerList();
                        } catch (Exception error) {
                            KxToast.make(this, uiLabel("Perubahan gagal: ") + safeMessage(error), Toast.LENGTH_LONG).show();
                        }
                    }).show();
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Editor pemain tidak dapat dibuka: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void refreshPes18BootSelectionSummary(
            Pes18BootCatalogRepository.BootModel selection, Button button, TextView status,
            boolean catalogAvailable) {
        if (!catalogAvailable) {
            button.setText("Katalog sepatu PES18 tidak tersedia");
            status.setText("Pemeriksaan model sepatu tidak dapat dimuat pada perangkat ini.");
            return;
        }
        if (selection == null) {
            button.setText("Pilih model sepatu dari katalog PES18");
            status.setText("Belum ada model PES18 yang dipilih.");
            return;
        }
        button.setText("Ganti model sepatu PES18");
        status.setText(selection.brand + " • " + selection.series + " • "
                + selection.modelName + " • " + selection.colorway
                + "  (k" + String.format(java.util.Locale.US, "%04d", selection.bootId) + ")"
                + "\nModel disimpan sebagai metadata. Mesh 3D dan pemasangan gameplay menunggu validasi rig.");
    }

    private void showPes18BootBrandDialog(
            Pes18BootCatalogRepository catalog,
            Pes18BootCatalogRepository.BootModel[] selected,
            Button button, TextView status) {
        if (catalog == null) return;
        java.util.List<String> brands = catalog.getBrands();
        if (brands.isEmpty()) {
            KxToast.make(this, "Merek sepatu PES18 tidak ditemukan.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih merek sepatu")
                .setItems(brands.toArray(new String[0]), (dialog, which) ->
                        showPes18BootSeriesDialog(catalog, brands.get(which), selected, button, status))
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void showPes18BootSeriesDialog(
            Pes18BootCatalogRepository catalog, String brand,
            Pes18BootCatalogRepository.BootModel[] selected,
            Button button, TextView status) {
        java.util.List<String> series = catalog.getSeries(brand);
        if (series.isEmpty()) {
            KxToast.make(this, "Seri sepatu tidak tersedia untuk " + brand + ".", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih seri • " + brand)
                .setItems(series.toArray(new String[0]), (dialog, which) ->
                        showPes18BootModelDialog(catalog, brand, series.get(which), selected, button, status))
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void showPes18BootModelDialog(
            Pes18BootCatalogRepository catalog, String brand, String series,
            Pes18BootCatalogRepository.BootModel[] selected,
            Button button, TextView status) {
        java.util.List<Pes18BootCatalogRepository.BootModel> models = catalog.getModels(brand, series);
        java.util.LinkedHashSet<String> uniqueNames = new java.util.LinkedHashSet<>();
        for (Pes18BootCatalogRepository.BootModel model : models) uniqueNames.add(model.modelName);
        java.util.ArrayList<String> modelNames = new java.util.ArrayList<>(uniqueNames);
        if (modelNames.isEmpty()) {
            KxToast.make(this, "Model sepatu tidak tersedia.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih model • " + series)
                .setItems(modelNames.toArray(new String[0]), (dialog, which) ->
                        showPes18BootColorwayDialog(catalog, brand, series,
                                modelNames.get(which), selected, button, status))
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void showPes18BootColorwayDialog(
            Pes18BootCatalogRepository catalog, String brand, String series, String modelName,
            Pes18BootCatalogRepository.BootModel[] selected,
            Button button, TextView status) {
        java.util.List<String> colorways = catalog.getColorways(brand, series, modelName);
        if (colorways.isEmpty()) {
            KxToast.make(this, "Colorway sepatu tidak tersedia.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih colorway • " + modelName)
                .setItems(colorways.toArray(new String[0]), (dialog, which) -> {
                    String colorway = colorways.get(which);
                    Pes18BootCatalogRepository.BootModel match = null;
                    for (Pes18BootCatalogRepository.BootModel model : catalog.getModels(brand, series)) {
                        if (model.modelName.equalsIgnoreCase(modelName.trim())
                                && model.colorway.equalsIgnoreCase(colorway.trim())) {
                            match = model;
                            break;
                        }
                    }
                    if (match == null) {
                        KxToast.make(this, "Model sepatu tidak dapat dipetakan ke ID PES18.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    selected[0] = match;
                    refreshPes18BootSelectionSummary(match, button, status, true);
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private static java.util.List<String> toStringList(JSONArray values) {
        java.util.ArrayList<String> result = new java.util.ArrayList<>();
        if (values == null) return result;
        for (int i = 0; i < values.length(); i++) {
            String value = values.optString(i, "");
            if (!value.isEmpty()) result.add(value);
        }
        return result;
    }

    private EditText editorTextField(LinearLayout parent, String label, String value) {
        parent.addView(text(label, 12, MUTED, true), margin(0, 8, 0, 2));
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setText(value == null ? "" : value);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        parent.addView(input, matchWrap());
        return input;
    }

    private EditText editorField(LinearLayout parent, String label, int value) {
        parent.addView(text(label, 12, MUTED, true), margin(0, 8, 0, 2));
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(value));
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        parent.addView(input, matchWrap());
        return input;
    }

    private int parseEditorValue(EditText input, String label) {
        String raw = input.getText() == null ? "" : input.getText().toString().trim();
        if (raw.isEmpty()) throw new IllegalArgumentException(label + " wajib diisi.");
        return Integer.parseInt(raw);
    }

    // ------------------------------------------------------------------ Tema klub

    /** Klub aktif: summary.team dari save (sama seperti baseline), cadangan klub terakhir yang diingat. */
    private long currentTeamId() {
        if (activeSave != null) {
            try {
                JSONObject summary = activeSave.getSummary();
                if (summary != null && summary.has("team")) {
                    long id = summary.optLong("team", -1);
                    if (id >= 0) {
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putLong(PREF_LAST_TEAM, id).apply();
                        return id;
                    }
                }
            } catch (Exception ignored) { }
        }
        return getSharedPreferences(PREFS, MODE_PRIVATE).getLong(PREF_LAST_TEAM, -1);
    }

    private JSONObject themePicks() {
        try {
            return new JSONObject(getSharedPreferences(PREFS, MODE_PRIVATE).getString(PREF_THEME_PICKS, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private String pickedColor(long team) {
        // Warna klub pilihan hanya berlaku untuk VIP; non-VIP selalu otomatis (warna klub bawaan).
        if (!VipStatus.active(this)) return "";
        String v = themePicks().optString(String.valueOf(team), "");
        return ThemeManager.isHex(v) ? v.toLowerCase(java.util.Locale.ROOT) : "";
    }

    private void savePickedColor(long team, String hexOrEmpty) {
        try {
            JSONObject picks = themePicks();
            if (hexOrEmpty == null || hexOrEmpty.isEmpty()) picks.remove(String.valueOf(team));
            else picks.put(String.valueOf(team), hexOrEmpty);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(PREF_THEME_PICKS, picks.toString()).apply();
        } catch (Exception ignored) { }
    }

    /**
     * Android launcher memakai resource ikon statis. Activity-alias memberi ikon reguler dan VIP
     * yang terpisah, sementara MainActivity tetap menjadi satu-satunya layar aplikasi.
     */
    private void syncLauncherIcon() {
        boolean vip = VipStatus.active(this);
        android.content.pm.PackageManager pm = getPackageManager();
        android.content.ComponentName regular = new android.content.ComponentName(
                this, getPackageName() + ".LauncherDefault");
        android.content.ComponentName premium = new android.content.ComponentName(
                this, getPackageName() + ".LauncherVip");
        try {
            if (vip) {
                if (pm.getComponentEnabledSetting(premium) != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
                    pm.setComponentEnabledSetting(premium, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            android.content.pm.PackageManager.DONT_KILL_APP);
                if (pm.getComponentEnabledSetting(regular) != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                    pm.setComponentEnabledSetting(regular, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            android.content.pm.PackageManager.DONT_KILL_APP);
            } else {
                if (pm.getComponentEnabledSetting(regular) != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
                    pm.setComponentEnabledSetting(regular, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            android.content.pm.PackageManager.DONT_KILL_APP);
                if (pm.getComponentEnabledSetting(premium) != android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                    pm.setComponentEnabledSetting(premium, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            android.content.pm.PackageManager.DONT_KILL_APP);
            }
        } catch (RuntimeException unavailable) {
            android.util.Log.w("KeeyXLauncher", "Tidak dapat memperbarui ikon launcher.", unavailable);
        }
    }

    /** Hitung palet untuk klub aktif lalu pasang ke warna aplikasi dan bar sistem. */
    private void applyTheme() {
        long team = currentTeamId();
        // Free keeps the neutral KeeyX Black Titanium palette; club-color customization is VIP-only.
        ThemeManager.Palette p = team < 0 || !VipStatus.active(this) ? ThemeManager.defaultPalette()
                : ThemeManager.forClub(team, pickedColor(team));
        BG = p.bg;
        PANEL = p.card;
        TEXT = p.tx;
        MUTED = p.mut;
        ACCENT = p.ac;
        ACCENT2 = p.ac2;
        LINE = p.line;
        KxUi.brandColors = team < 0 || !VipStatus.active(this) ? null : ThemeManager.brandFor(team);
        // The outside-app floating dock follows the same resolved theme as the native screens.
        // Preserve explicit user-selected and album-derived colours.
        android.content.SharedPreferences dockPrefs =
                getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE);
        String dockColorMode = dockPrefs.getString("cmode", "app");
        if ("app".equals(dockColorMode)) {
            dockPrefs.edit().putInt("c1", ACCENT).putInt("c2", ACCENT2).apply();
        }
        // Simpan aksen aktif agar splash berikutnya memakai warna terakhir yang terlihat pengguna.
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt("kx_last_splash_accent", ACCENT)
                .putInt("kx_last_splash_accent2", ACCENT2)
                .apply();
        syncLauncherIcon();
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
    }

    /** Pengaturan native awal: tema, reset tampilan, info aplikasi. Bahasa, audio, dan PRO belum dipindahkan. */
    private void showSettingsScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(20), dp(18), dp(24));
        scroll.addView(page);
        page.addView(text(getString(R.string.settings_title), 12, ACCENT, true));
        Button back = actionButton(getString(R.string.back_home));
        back.setOnClickListener(v -> { showHome(); });
        page.addView(back, margin(0, 10, 0, 14));

        LinearLayout languageBox = panel();
        languageBox.addView(text(getString(R.string.language_title), 16, TEXT, true));
        languageBox.addView(text(getString(R.string.language_description), 12, MUTED, false), margin(0, 4, 0, 10));
        Button chooseLanguage = actionButton(getString(R.string.choose_language) + " • " + KeeyXLocale.displayName(KeeyXLocale.getTag(this)));
        chooseLanguage.setOnClickListener(v -> showLanguagePicker());
        languageBox.addView(chooseLanguage, matchWrap());
        page.addView(languageBox, margin(0, 0, 0, 12));

        LinearLayout themeBox = panel();
        themeBox.addView(text(getString(R.string.theme_title), 16, TEXT, true));
        themeBox.addView(text(getString(R.string.theme_description), 12, MUTED, false), margin(0, 4, 0, 10));
        Button openTheme = actionButton(getString(R.string.open_theme_picker));
        openTheme.setOnClickListener(v -> showThemeScreen());
        themeBox.addView(openTheme, matchWrap());
        Button resetTheme = actionButton(getString(R.string.reset_theme));
        resetTheme.setOnClickListener(v -> new KxDialog(this)
                .setTitle(getString(R.string.reset_theme_title))
                .setMessage(getString(R.string.reset_theme_message))
                .setPositiveButton(getString(R.string.reset), (d, w) -> {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(PREF_THEME_PICKS).apply();
                    applyTheme();
                    showSettingsScreen();
                    KxToast.make(this, getString(R.string.theme_reset_done), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show());
        LinearLayout.LayoutParams resetParams = matchWrap();
        resetParams.topMargin = dp(8);
        themeBox.addView(resetTheme, resetParams);
        page.addView(themeBox, margin(0, 0, 0, 12));

        LinearLayout gameAudioSettings = panel();
        gameAudioSettings.addView(text("PENGATURAN SUARA PERTANDINGAN", 16, TEXT, true));
        gameAudioSettings.addView(text("Atur keras atau pelannya suara komentar pertandingan secara terpisah dari musik.", 12, MUTED, false), margin(0, 4, 0, 8));
        SeekBar gameAudioVolume = new SeekBar(this);
        gameAudioVolume.setMax(100);
        gameAudioVolume.setProgress(MatchCommentary.getVolumePercent(this));
        gameAudioVolume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                if (fromUser) MatchCommentary.setVolumePercent(MainActivity.this, value);
            }
            public void onStartTrackingTouch(SeekBar bar) { }
            public void onStopTrackingTouch(SeekBar bar) { }
        });
        gameAudioSettings.addView(gameAudioVolume, matchWrap());
        page.addView(gameAudioSettings, margin(0, 0, 0, 12));

        // index.html places floating-button and audio-EQ controls in the main Settings panel.
        if (VipStatus.active(this)) {
            LinearLayout musicSettings = panel();
            musicSettings.addView(text("PENGATURAN MUSIK", 16, TEXT, true));
            musicSettings.addView(text("Atur tombol musik, ukuran dan bagian yang terlihat, model piringan, serta equalizer.", 12, MUTED, false), margin(0, 4, 0, 10));
            Button musicButtonSettings = actionButton("Tombol musik · Atur");
            musicButtonSettings.setOnClickListener(v -> {
                installFloatingMusicControl();
                if (musicOverlay != null) musicOverlay.showMusicButtonSettingsFromApp();
                else KxToast.make(this, "Kontrol tombol musik belum tersedia.", Toast.LENGTH_SHORT).show();
            });
            musicSettings.addView(musicButtonSettings, matchWrap());
            Button musicEqSettings = actionButton("Equalizer musik · Atur");
            musicEqSettings.setOnClickListener(v -> {
                installFloatingMusicControl();
                if (musicOverlay != null) musicOverlay.showEqualizerSettingsFromApp();
                else KxToast.make(this, "Equalizer musik belum tersedia.", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams musicEqParams = matchWrap();
            musicEqParams.topMargin = dp(8);
            musicSettings.addView(musicEqSettings, musicEqParams);
            page.addView(musicSettings, margin(0, 0, 0, 12));
        }

        LinearLayout assetsBox = panel();
        assetsBox.addView(text("ASET RELEASE v11", 16, TEXT, true));
        assetsBox.addView(text("22 aset resmi tersedia untuk diunduh satu per satu. Total seluruh paket sekitar 7,74 GB; unduhan tidak dimulai otomatis.", 12, MUTED, false), margin(0, 4, 0, 10));
        Button openAssets = actionButton("Kelola Aset Release v11");
        openAssets.setOnClickListener(v -> showReleaseAssetsScreen());
        assetsBox.addView(openAssets, matchWrap());
        page.addView(assetsBox, margin(0, 0, 0, 12));


        LinearLayout about = panel();
        about.addView(text(getString(R.string.about_title), 16, TEXT, true));
        String version = "tidak diketahui";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) { }
        about.addView(text(getString(R.string.app_version, version), 13, TEXT, false), margin(0, 6, 0, 4));
        about.addView(text(getString(R.string.about_migration_note), 12, MUTED, false));
        page.addView(about, margin(0, 0, 0, 12));
        setContentView(scroll);
    }


    /** Katalog aset Release v11; unduhan selalu dipilih pengguna dan dibatasi satu proses dari layar ini. */
    private void showReleaseAssetsScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(16), dp(16), dp(24));
        scroll.addView(page);
        page.addView(text("ASET RELEASE v11", 12, ACCENT, true));
        Button back = actionButton("Kembali ke Pengaturan");
        back.setOnClickListener(v -> showSettingsScreen());
        page.addView(back, margin(0, 8, 0, 12));
        page.addView(text("Ukuran seluruh 22 aset: 7.742.920.860 byte (sekitar 7,74 GB). Pilih hanya file yang diperlukan dan pastikan ruang kosong mencukupi. File disimpan di penyimpanan privat aplikasi, lalu SHA-256 diverifikasi. Arsip tidak diekstrak atau diterapkan otomatis karena kompatibilitas isinya belum disertifikasi.", 12, MUTED, false), margin(0, 0, 0, 14));

        java.util.List<ReleaseAssetManager.Asset> assets = ReleaseAssetManager.assets();
        java.util.ArrayList<Button> controls = new java.util.ArrayList<>();
        java.util.ArrayList<TextView> states = new java.util.ArrayList<>();
        final boolean[] busy = {false};
        for (ReleaseAssetManager.Asset asset : assets) {
            LinearLayout card = panel();
            card.addView(text(asset.name, 13, TEXT, true));
            card.addView(text(String.format(java.util.Locale.ROOT, "%.2f MB", asset.size / 1048576.0), 11, MUTED, false), margin(0, 3, 0, 4));
            TextView status = text("Belum diperiksa", 11, MUTED, false);
            card.addView(status, margin(0, 0, 0, 6));
            Button download = actionButton("Unduh & verifikasi");
            download.setOnClickListener(v -> {
                if (busy[0]) return;
                busy[0] = true;
                for (Button b : controls) { b.setEnabled(false); b.setAlpha(0.55f); }
                download.setEnabled(false);
                status.setText("Menyiapkan unduhan…");
                ReleaseAssetManager.download(MainActivity.this, asset, new ReleaseAssetManager.Listener() {
                    @Override public void onProgress(ReleaseAssetManager.Asset a, long done, long total) {
                        status.setText(String.format(java.util.Locale.ROOT, "Mengunduh %.1f%%", total <= 0 ? 0 : done * 100.0 / total));
                    }
                    @Override public void onComplete(ReleaseAssetManager.Asset a, File file) {
                        status.setText("Terverifikasi • " + file.length() + " byte");
                        busy[0] = false;
                        for (Button b : controls) { b.setEnabled(true); b.setAlpha(1f); }
                    }
                    @Override public void onError(ReleaseAssetManager.Asset a, String message) {
                        status.setText("Belum selesai: " + message);
                        busy[0] = false;
                        for (Button b : controls) { b.setEnabled(true); b.setAlpha(1f); }
                    }
                });
            });
            controls.add(download);
            states.add(status);
            card.addView(download, matchWrap());
            page.addView(card, margin(0, 0, 0, 9));
        }
        setContentView(scroll);
    }

    private void showLanguagePicker() {
        final String[] tags = KeeyXLocale.availableTags();
        final String[] labels = new String[tags.length];
        for (int i = 0; i < tags.length; i++) labels[i] = KeeyXLocale.displayName(tags[i]);

        ListView list = new ListView(this);
        list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_single_choice, labels));
        list.setItemChecked("en".equals(KeeyXLocale.getTag(this)) ? 1 : 0, true);
        list.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(112)));

        AlertDialog dialog = new KxDialog(this)
                .setTitle(getString(R.string.language_title))
                .setView(list)
                .setNegativeButton(getString(R.string.cancel), null)
                .create();
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= tags.length) return;
            KeeyXLocale.setTag(this, tags[position]);
            dialog.dismiss();
            KxToast.make(this, getString(R.string.language_saved), Toast.LENGTH_LONG).show();
            recreate();
        });
        dialog.show();
    }

    /** Pemilih warna tema (Pengaturan > Warna tema di baseline): Otomatis, warna klub, warna lain. */
    private void showThemeScreen() {
        final long team = currentTeamId();
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(20), dp(18), dp(24));
        scroll.addView(page);
        page.addView(text("TEMA", 12, ACCENT, true));
        Button back = actionButton(getString(R.string.back_home));
        back.setOnClickListener(v -> { showHome(); });
        page.addView(back, margin(0, 10, 0, 14));

        if (team < 0) {
            LinearLayout box = panel();
            box.addView(text("Warna tema", 17, TEXT, true));
            box.addView(text("Impor save terlebih dahulu. Warna tema mengikuti klub di dalam save dan disimpan per klub.", 12, MUTED, false), margin(0, 6, 0, 0));
            page.addView(box, margin(0, 0, 0, 12));
            setContentView(scroll);
            return;
        }

        String picked = pickedColor(team);
        LinearLayout box = panel();
        box.addView(text("Warna tema", 17, TEXT, true));
        box.addView(text("Mengubah warna seluruh tampilan: latar, kartu, dan garis. Disimpan untuk klub ini (ID " + team + ")."
                + (VipStatus.active(this) ? "" : " Ganti tema khusus VIP; tanpa VIP tampilan mengikuti warna klub otomatis."), 12, MUTED, false), margin(0, 6, 0, 10));
        box.addView(text(picked.isEmpty() ? "Sekarang: Otomatis (warna klub)" : "Sekarang: " + picked.toUpperCase(java.util.Locale.ROOT), 13, TEXT, true));
        page.addView(box, margin(0, 0, 0, 12));

        Button auto = actionButton("Otomatis — ikut warna logo klub");
        auto.setOnClickListener(v -> {
            // Kembali ke palet otomatis klub adalah opsi dasar dan selalu gratis.
            KxTheme.reset(this);
            savePickedColor(team, "");
            applyTheme();
            showThemeScreen();
        });
        page.addView(auto, margin(0, 0, 0, 12));

        java.util.List<String> clubColors = ThemeManager.clubSwatches(team);
        if (clubColors.isEmpty()) {
            page.addView(text("Klub ini belum punya tabel warna. Gunakan warna lain di bawah.", 12, MUTED, false), margin(2, 0, 0, 10));
        } else {
            page.addView(text("WARNA KLUB", 11, MUTED, true), margin(2, 0, 0, 8));
            page.addView(swatchRow(team, clubColors, picked), margin(0, 0, 0, 12));
        }
        page.addView(text("WARNA LAIN", 11, MUTED, true), margin(2, 0, 0, 8));
        page.addView(swatchRow(team, ThemeManager.otherSwatches(team), picked), margin(0, 0, 0, 12));
        setContentView(scroll);
    }

    private View swatchRow(long team, java.util.List<String> colors, String picked) {
        HorizontalScrollView holder = new HorizontalScrollView(this);
        holder.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (String c : colors) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(ThemeManager.hex(c));
            boolean on = c.equalsIgnoreCase(picked);
            d.setStroke(dp(on ? 3 : 1), on ? TEXT : LINE);
            dot.setBackground(d);
            dot.setContentDescription(c);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.setMargins(0, 0, dp(12), 0);
            dot.setOnClickListener(v -> {
                if (!VipStatus.require(this, NativeVipAccessPolicy.Feature.THEME_CUSTOMIZATION)) return;
                savePickedColor(team, c); applyTheme(); showThemeScreen();
            });
            row.addView(dot, lp);
        }
        holder.addView(row);
        return holder;
    }

    /** Pemilih file atau aplikasi tujuan yang tidak tersedia di HP ini tidak boleh membuat KeeyX tertutup. */
    @Override public void startActivityForResult(Intent intent, int requestCode, android.os.Bundle options) {
        try {
            super.startActivityForResult(intent, requestCode, options);
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            KxToast.make(this, Lang.t("Aplikasi untuk membuka ini tidak tersedia di HP"), Toast.LENGTH_LONG).show();
        }
    }

    /** Arsip Data Pack (.zip/.rar) dari HP. Semua jenis file ditampilkan; isi dicek saat impor. */
    private void pickDataPackFile(DataPackManager.Pack pack) {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("audio/*");
            startActivityForResult(i, pack == DataPackManager.Pack.DATA ? REQUEST_PACK_DATA : REQUEST_PACK_KOMENTATOR);
        } catch (RuntimeException e) {
            KxToast.make(this, Lang.t("Pemilih file tidak tersedia"), Toast.LENGTH_SHORT).show();
        }
    }

    private void openSavePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        // Ekstensi file bukan penanda MIME yang andal. Biarkan codec mengenali isi lewat
        // magic byte / format JSON, bukan menyaring berdasarkan label MIME penyedia.
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_OPEN_SAVE);
    }

    private void exportSavePicker() {
        if (activeSave == null) {
            KxToast.make(this, uiLabel("Buka file save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, "KeeyX-save.Xsave");
        startActivityForResult(intent, REQUEST_EXPORT_SAVE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (MusicPlaylistBackup.handleActivityResult(this, requestCode, resultCode, data)) return;
        if (resultCode != RESULT_OK || data == null) {
            return;
        }
        if (requestCode == REQUEST_MUSIC_FILES) {
            if (!VipStatus.active(this)) {
                KxToast.make(this, "Pemutar dan impor playlist musik khusus VIP.", Toast.LENGTH_SHORT).show();
                return;
            }
            KxMusicPanelActivity.importMusic(this, data);
            return;
        }
        if (requestCode == REQUEST_VOLUME_IMAGE) {
            try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inSampleSize = 1;
                android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeStream(in, null, o);
                if (b != null && VolumeService.saveLogo(this, b)) {
                    getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE).edit().putString("logo_src", "image").putBoolean("logo", true).apply();
                    KxToast.make(this, "Gambar dipasang di tombol volume.", Toast.LENGTH_SHORT).show();
                } else KxToast.make(this, "Gambar tidak bisa dibuka.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                KxToast.make(this, "Gambar tidak bisa dibuka: " + safeMessage(e), Toast.LENGTH_SHORT).show();
            }
            if (shell != null) shell.refresh();
            return;
        }
        if (requestCode == REQUEST_LEGACY_PLAYLIST) {
            if (!VipStatus.active(this)) {
                KxToast.make(this, "Impor playlist khusus VIP.", Toast.LENGTH_SHORT).show();
                return;
            }
            importLegacyPlaylist(data.getData());
            return;
        }
        if (requestCode == REQUEST_PES_HYBRID_PREVIEW
                || requestCode == REQUEST_PES_BOOTS_BODY_PREVIEW) {
            Uri glbUri = data.getData();
            if (glbUri == null) {
                KxToast.make(this, "File GLB tidak dipilih.", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent previewIntent = new Intent(this, KxGlbViewerActivity.class);
            previewIntent.putExtra(KxGlbViewerActivity.EXTRA_CONTENT_URI, glbUri.toString());
            previewIntent.putExtra(KxGlbViewerActivity.EXTRA_TITLE,
                    requestCode == REQUEST_PES_BOOTS_BODY_PREVIEW
                            ? "PES 2018 • BODY + BOOTS • rest-pose diagnostik"
                            : "PES 2018 • FACE hybrid 3214 • diagnostik");
            previewIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(previewIntent);
            return;
        }
        if (data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_SAVE_FOLDER) {
            try {
                getContentResolver().takePersistableUriPermission(uri, data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
                getSharedPreferences("kx_save_folder", MODE_PRIVATE).edit().putString("tree_uri", uri.toString()).apply();
                if (shell != null) shell.refresh();
                KxToast.make(this, "Folder save disimpan.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { KxToast.make(this, "Izin folder tidak dapat disimpan.", Toast.LENGTH_LONG).show(); }
            return;
        }
        if (requestCode == REQUEST_MOD_TREE) { if (screens != null) screens.onModTree(uri); return; }
        if (requestCode == REQUEST_MOD_ZIP) { if (screens != null) screens.onModZip(uri); return; }
        if (requestCode == REQUEST_PACK_DATA || requestCode == REQUEST_PACK_KOMENTATOR) {
            if (screens != null) screens.onDataPackFile(requestCode == REQUEST_PACK_DATA
                    ? DataPackManager.Pack.DATA : DataPackManager.Pack.KOMENTATOR, uri);
            return;
        }
        if (requestCode == REQUEST_OPEN_SAVE) importSave(uri);
        else if (requestCode == REQUEST_EXPORT_SAVE) exportSave(uri);
    }

    private void importLegacyPlaylist(Uri source) {
        java.io.File musicDir = new java.io.File(getFilesDir(), "music-import");
        java.util.ArrayList<String> imported = new java.util.ArrayList<>();
        java.util.ArrayList<String> importedNames = new java.util.ArrayList<>();
        try {
            if (!musicDir.exists() && !musicDir.mkdirs()) throw new IOException("Folder musik tidak dapat dibuat");
            JSONObject backup;
            try (InputStream in = getContentResolver().openInputStream(source)) {
                if (in == null) throw new IOException("Backup tidak dapat dibuka");
                byte[] bytes = readLegacyBackupBytes(in);
                backup = new JSONObject(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            }
            if (!"KeeyXLegacyPlaylist".equals(backup.optString("format")) || backup.optInt("version") != 1)
                throw new IOException("Format backup playlist tidak dikenali");
            JSONArray tracks = backup.optJSONArray("songs");
            if (tracks == null) throw new IOException("Daftar lagu tidak ditemukan");
            for (int i = 0; i < tracks.length(); i++) {
                JSONObject track = tracks.optJSONObject(i);
                if (track == null || track.optString("data").isEmpty()) continue;
                byte[] audio = android.util.Base64.decode(track.getString("data"), android.util.Base64.DEFAULT);
                if (audio.length == 0) continue;
                String ext = track.optString("ext", ".audio").replaceAll("[^A-Za-z0-9.]", "");
                if (!ext.startsWith(".")) ext = ".audio";
                java.io.File out = new java.io.File(musicDir, String.format(java.util.Locale.US, "%04d_%s%s", i + 1,
                    track.optString("id", "track").replaceAll("[^A-Za-z0-9_-]", "_"), ext));
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) { fos.write(audio); fos.getFD().sync(); }
                imported.add(Uri.fromFile(out).toString());
                String displayName = track.optString("name", "").trim();
                importedNames.add(displayName.isEmpty() ? out.getName() : displayName);
            }
            if (imported.isEmpty()) throw new IOException("Tidak ada audio offline yang dapat diimpor");
            Intent service = new Intent(this, MusicPlaybackService.class).setAction(MusicPlaybackService.ACTION_QUEUE)
                .putStringArrayListExtra(MusicPlaybackService.EXTRA_URIS, imported)
                .putStringArrayListExtra(MusicPlaybackService.EXTRA_NAMES, importedNames);
            MusicPlaybackService.startQueue(this, service);
            KxToast.make(this, uiLabel(imported.size() + " lagu berhasil diimpor dari backup."), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            KxToast.make(this, uiLabel("Gagal mengimpor backup: ") + safeMessage(e), Toast.LENGTH_LONG).show();
        }
    }

    private void importSave(Uri uri) {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("File tidak dapat dibuka.");
            byte[] bytes = readSaveBytes(input);
            if (SaveFileCodec.isEncrypted(bytes)) {
                throw new IOException("File .Xsave ini masih memakai enkripsi/password versi lama. Buka file lama di versi KeeyX yang masih mendukung password, lalu ekspor ulang tanpa password.");
            }
            final AlertDialog busy = busyDialog("Membuka save…");
            new Thread(() -> {
                try {
                    final SaveFileCodec.SaveDocument doc = SaveFileCodec.readXsave(new java.io.ByteArrayInputStream(bytes));
                    runOnUiThread(() -> { KxDialog.close(busy); loadSaveDocument(doc); });
                } catch (Exception error) {
                    runOnUiThread(() -> { KxDialog.close(busy); KxToast.make(this, uiLabel("Gagal membuka save: ") + safeMessage(error), Toast.LENGTH_LONG).show(); });
                }
            }, "keeyx-open").start();
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Gagal membuka save: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private byte[] readLegacyBackupBytes(InputStream input) throws java.io.IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[64 * 1024]; int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > 1024L * 1024L * 1024L) throw new IOException("Backup playlist melebihi batas 1 GB.");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private byte[] readSaveBytes(InputStream input) throws java.io.IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > 64 * 1024 * 1024 + 1024) {
                throw new java.io.IOException("Ukuran file save melebihi batas aman.");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private void loadSaveDocument(SaveFileCodec.SaveDocument loaded) {
        try {
            NativeSaveRepository repository = new NativeSaveRepository(loaded);
            // Nilai asli untuk Match Online: dicap sekali selama editor pemain belum pernah dipakai di save ini.
            try { NativeCareerRepository.of(loaded).stampOnlineBases(); } catch (Exception ignored) { }
            SaveFileCodec.SaveDocument previous = activeSave;
            if (previous != loaded && !invalidateAutosaveForDocumentSwitch()) {
                throw new IOException("Pergantian karier dibatalkan: cadangan sesi sebelumnya belum dapat diamankan.");
            }
            // A different explicitly loaded document supersedes a staged Cloud restore.
            // The staged copy is retained only while the matching restored document is active.
            if (pendingCloudRestoreDocument != loaded && CloudRestoreJournal.isPresent(this)
                    && CloudRestoreJournal.clear(getApplicationContext())) {
                pendingCloudRestoreDocument = null;
                pendingCloudRestoreAccount = null;
                pendingCloudRestoreRevision = -1L;
            }
            if (previous != null) previous.setDirtyListener(null);
            activeSave = loaded;
            loaded.setDirtyListener(() -> autosaveHandler.post(this::scheduleAutosaveAfterChange));
            if (loaded.hasUnexportedChanges()) scheduleAutosaveAfterChange();
            try {
                SeasonData sd = SeasonData.of(NativeCareerRepository.of(loaded));
                ClubCrests.activeClub = sd.myTeam();
                ClubCrests.activeName = sd.clubName(sd.myTeam());
            } catch (Exception ignored) { }
            int players = repository.getPlayerCount();
            int rows = repository.getTotalRows();
            int schema = repository.getSchemaVersion();
            applyTheme();
            showHome();
            KxToast.make(this, uiLabel("Save berhasil diimpor.") + " • " + players + " pemain • schema " + schema
                    + " • " + rows + " baris", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Gagal membuka save: ") + safeMessage(error), Toast.LENGTH_LONG).show();
        }
    }

    private void exportSave(Uri uri) {
        final SaveFileCodec.SaveDocument doc = activeSave;
        if (doc == null) {
            KxToast.make(this, uiLabel("Impor save terlebih dahulu."), Toast.LENGTH_SHORT).show();
            return;
        }
        final int snapshotChange = doc.changeCount();
        final String jsonSnapshot;
        try {
            // Ambil snapshot di thread UI yang memiliki dokumen; worker tidak menyentuh JSONObject aktif.
            jsonSnapshot = doc.autosaveJsonSnapshot();
        } catch (Exception error) {
            KxToast.make(this, uiLabel("Gagal menyiapkan ekspor: ") + safeMessage(error), Toast.LENGTH_LONG).show();
            return;
        }
        final AlertDialog busy = busyDialog("Menyimpan…");
        new Thread(() -> {
            try {
                final SaveFileCodec.SaveDocument exportSnapshot;
                try (InputStream snapshotInput = new java.io.ByteArrayInputStream(
                        jsonSnapshot.getBytes(StandardCharsets.UTF_8))) {
                    exportSnapshot = SaveFileCodec.read(snapshotInput);
                }
                NativeBackendConfig backendConfig = NativeBackendConfig.fromBuildConfig();
                if (!backendConfig.hasApiEndpoint() || !KxAccount.hasLogin(MainActivity.this))
                    throw new IOException("Ekspor .Xsave resmi memerlukan login dan koneksi internet.");
                NativeCloudSaveApiClient signingClient = new NativeCloudSaveApiClient(backendConfig.apiBaseUrl,
                        () -> KxAccount.prepareCloudAccessToken(MainActivity.this));
                String exportGuard = SaveGuard.exportProblem(exportSnapshot.getData());
                if (exportGuard != null) throw new IOException("Save tidak dapat diekspor: " + exportGuard);
                byte[] unsignedSnapshot = SaveFileCodec.toUnsignedGzipBytes(exportSnapshot);
                byte[] signedXsave = signingClient.signXsave(unsignedSnapshot);
                try (OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
                    if (output == null) throw new IllegalStateException("Lokasi ekspor tidak dapat dibuka.");
                    output.write(signedXsave);
                    output.flush();
                }
                runOnUiThread(() -> {
                    KxDialog.close(busy);
                    boolean unchanged = activeSave == doc && doc.changeCount() == snapshotChange;
                    if (unchanged) {
                        doc.markExported();
                        clearAutosave();
                    } else if (activeSave == doc && doc.hasUnexportedChanges()) {
                        // Jangan hapus snapshot lokal yang mungkin lebih baru dari file yang baru diekspor.
                        autosaveHandler.removeCallbacks(autosaveDebounce);
                        autosaveHandler.postDelayed(autosaveDebounce, 300L);
                    }
                    if (shell != null) shell.refreshStatus();
                    KxToast.make(this, uiLabel(unchanged
                            ? "Save berhasil diekspor dan ditandatangani resmi KeeyX."
                            : "Snapshot berhasil diekspor; perubahan terbaru tetap dicadangkan otomatis."),
                            Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    KxDialog.close(busy);
                    KxToast.make(this, uiLabel("Gagal ekspor save: ") + safeMessage(error), Toast.LENGTH_LONG).show();
                });
            }
        }, "keeyx-export").start();
    }

    /** Dialog tunggu sederhana (tidak bisa dibatalkan) untuk kerja berat di thread latar. */
    private AlertDialog busyDialog(String message) {
        android.widget.ProgressBar bar = new android.widget.ProgressBar(this);
        bar.setIndeterminate(true);
        bar.setPadding(0, 32, 0, 32);
        return new KxDialog(this).setTitle(uiLabel(message)).setView(bar).setCancelable(false).show();
    }

    private void refreshSaveSummary() {
        if (shell != null) shell.refreshStatus();
    }

    private String safeMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.trim().isEmpty()) return getString(R.string.error_invalid_data);
        String m = message.toLowerCase(java.util.Locale.ROOT);
        if (m.contains("savedocument") || m.contains("save tidak lengkap") || m.contains("tabel save tidak ditemukan")) return getString(R.string.error_save_missing);
        if (m.contains("kategori kosong")) return getString(R.string.error_category_missing);
        if (m.contains("pemain tidak ditemukan") || m.contains("pemain tidak tersedia")) return getString(R.string.error_player_missing);
        if (m.contains("squad kosong") || m.contains("tabel squads kosong")) return getString(R.string.error_squad_missing);
        if (m.contains("parameter") || m.contains("indeks") || m.contains("atribut")) return getString(R.string.error_parameter_invalid);
        if (m.contains("nama pemain wajib")) return getString(R.string.error_player_name_required);
        if (m.contains("nama pemain maksimal")) return getString(R.string.error_player_name_too_long);
        if (m.contains("data keuangan tidak ditemukan")) return getString(R.string.error_finance_missing);
        if (m.contains("kontrak") || m.contains("gaji mingguan") || m.contains("durasi harus")) return getString(R.string.error_contract_invalid);
        if (m.contains("tidak ditemukan") || m.contains("tidak lengkap") || m.contains("tidak valid") || m.contains("kosong")) return getString(R.string.error_invalid_data);
        return message;
    }

    /** Translates fixed native UI labels; dynamic/player/save data is intentionally untouched. */
    /** Looks up fixed UI copy from Android resources; dynamic save/player data is never translated. */
    private String uiLabel(String value) {
        if (value == null) return null;
        switch (value) {
            case "SAVE MANAGER": return getString(R.string.ui_pengelola_save);
            case "Kelola file permainan": return getString(R.string.ui_kelola_file_permainan);
            case "Buka / Impor Save": return getString(R.string.ui_buka_impor_save);
            case "Ekspor Save (.Xsave)": return getString(R.string.ui_ekspor_save_xsave);
            case "Lihat Daftar Pemain Native": return getString(R.string.ui_lihat_daftar_pemain_native);
            case "Klub, Liga, Jadwal & Klasemen Native": return getString(R.string.ui_klub_liga_jadwal_klasemen_native);
            case "Kelola Skuad & Formasi Native": return getString(R.string.ui_kelola_skuad_formasi_native);
            case "Keuangan & Riwayat Native": return getString(R.string.ui_keuangan_riwayat_native);
            case "Pasar Transfer Native": return getString(R.string.ui_pasar_transfer_native);
            case "Kontrak Pemain Native": return getString(R.string.ui_kontrak_pemain_native);
            case "Tema & Warna Klub Native": return getString(R.string.ui_tema_warna_klub_native);
            case "Musik & Audio Native": return getString(R.string.ui_musik_audio_native);
            case "DAFTAR PEMAIN": return getString(R.string.ui_daftar_pemain);
            case "SKUAD & FORMASI": return getString(R.string.ui_skuad_formasi);
            case "Pilih posisi skuad": return getString(R.string.ui_pilih_posisi_skuad);
            case "Edit Pemain": return getString(R.string.ui_edit_pemain);
            case "Atur slot": return getString(R.string.ui_atur_slot);
            case "Cadangkan": return getString(R.string.ui_cadangkan);
            case "Kapten": return getString(R.string.ui_kapten);
            case "Edit ofensif": return getString(R.string.ui_edit_ofensif);
            case "Edit defensif": return getString(R.string.ui_edit_defensif);
            case "Impor save terlebih dahulu.": return getString(R.string.ui_impor_save_terlebih_dahulu);
            case "Data keuangan tidak dapat dibaca: ": return getString(R.string.ui_data_keuangan_tidak_dapat_dibaca);
            case "Pasar transfer tidak dapat dibaca: ": return getString(R.string.ui_pasar_transfer_tidak_dapat_dibaca);
            case "Data kontrak tidak dapat dibaca: ": return getString(R.string.ui_data_kontrak_tidak_dapat_dibaca);
            case "Data klub/liga tidak dapat dibaca: ": return getString(R.string.ui_data_klub_liga_tidak_dapat_dibaca);
            case "Gagal membaca pemain: ": return getString(R.string.ui_gagal_membaca_pemain);
            case "Pemain dipindahkan ke cadangan.": return getString(R.string.ui_pemain_dipindahkan_ke_cadangan);
            case "Kapten diperbarui.": return getString(R.string.ui_kapten_diperbarui);
            case "Gagal membaca skuad: ": return getString(R.string.ui_gagal_membaca_skuad);
            case "Titik formasi tidak tersedia.": return getString(R.string.ui_titik_formasi_tidak_tersedia);
            case "Titik formasi defensif": return getString(R.string.ui_titik_formasi_defensif);
            case "Titik formasi ofensif": return getString(R.string.ui_titik_formasi_ofensif);
            case "Simpan": return getString(R.string.ui_simpan);
            case "Koordinat formasi diperbarui.": return getString(R.string.ui_koordinat_formasi_diperbarui);
            case "Gagal menyimpan titik: ": return getString(R.string.ui_gagal_menyimpan_titik);
            case "Susunan skuad diperbarui.": return getString(R.string.ui_susunan_skuad_diperbarui);
            case "Edit pemain": return getString(R.string.ui_edit_pemain_2);
            case "Profil pemain diperbarui di memori save. Ekspor save untuk menyimpan file.": return getString(R.string.ui_profil_pemain_diperbarui_di_memori_save_ek);
            case "Perubahan gagal: ": return getString(R.string.ui_perubahan_gagal);
            case "Buka file save terlebih dahulu.": return getString(R.string.ui_buka_file_save_terlebih_dahulu);
            case "Tidak ada file audio dipilih.": return getString(R.string.ui_tidak_ada_file_audio_dipilih);
            case " file audio dimuat.": return getString(R.string.ui_file_audio_dimuat);
            case "Gagal memuat audio: ": return getString(R.string.ui_gagal_memuat_audio);
            case "Save berhasil dibuka": return getString(R.string.ui_save_berhasil_dibuka);
            case "Belum ada save yang dibuka.": return getString(R.string.ui_belum_ada_save_yang_dibuka);
            case "Impor file .Xsave untuk membaca data save.": return getString(R.string.ui_impor_file_xsave_untuk_membaca_data_save);
            case "Save berhasil diimpor.": return getString(R.string.ui_save_berhasil_diimpor);
            case "Gagal membuka save: ": return getString(R.string.ui_gagal_membuka_save);
            case "Save berhasil diekspor.": return getString(R.string.ui_save_berhasil_diekspor);
            case "Gagal ekspor save: ": return getString(R.string.ui_gagal_ekspor_save);
            case "KEUANGAN": return getString(R.string.ui_dashboard_finance);
            case "PASAR TRANSFER": return getString(R.string.ui_transfer_market);
            case "FREE AGENT": return getString(R.string.ui_free_agent);
            case "RIWAYAT TRANSFER": return getString(R.string.ui_transfer_history);
            case "KONTRAK PEMAIN": return getString(R.string.ui_player_contract);
            case "KLUB & LIGA": return getString(R.string.ui_club_league);
            case "TEMA": return getString(R.string.ui_theme);
            case "Budget tersimpan": return getString(R.string.ui_saved_budget);
            case "Budget awal": return getString(R.string.ui_initial_budget);
            case "Pendapatan mingguan": return getString(R.string.ui_weekly_income);
            case "Alokasi gaji": return getString(R.string.ui_wage_allocation);
            case "Biaya operasional": return getString(R.string.ui_operating_cost);
            case "Jumlah transaksi": return getString(R.string.ui_transaction_count);
            case "RIWAYAT TERBARU": return getString(R.string.ui_recent_history);
            case "Musim": return getString(R.string.ui_season);
            case "Jendela transfer": return getString(R.string.ui_transfer_window);
            case "Batas jendela": return getString(R.string.ui_window_deadline);
            case "Preset formasi ": return getString(R.string.ui_roster_preset);
            case "Posisi pemain": return getString(R.string.ui_player_position);
            case "Warna tema": return getString(R.string.ui_theme_color);
            case "Otomatis — ikut warna logo klub": return getString(R.string.ui_auto_club_color);
            case "WARNA KLUB": return getString(R.string.ui_club_colors);
            case "WARNA LAIN": return getString(R.string.ui_other_colors);
            case "Mode baca saja: proposal transfer belum mengubah kepemilikan, kontrak, payroll, budget, atau riwayat save.": return getString(R.string.ui_read_only_transfer);
            case "Tampilan baca saja. Negosiasi/perpanjangan belum mengubah data kontrak atau payroll save.": return getString(R.string.ui_read_only_contract);
            case "Data hanya dibaca dari save. Belum ada transaksi yang diubah oleh layar ini.": return getString(R.string.ui_read_only_finance);
            case "Klasemen ini merupakan hasil perhitungan dari hasil pertandingan yang tersimpan; bukan prediksi atau klasemen live.": return getString(R.string.ui_read_only_standings);
            case "Edit titik pemain ": return getString(R.string.ui_player_edit_point);

            default: return value;
        }
    }

    private Button actionButton(String label) {
        Button button = new Button(this);
        button.setText(uiLabel(label));
        button.setAllCaps(false);
        button.setTextColor(ThemeManager.onColor(ACCENT));
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ACCENT);
        bg.setCornerRadius(dp(12));
        button.setBackground(bg);
        button.setPadding(dp(12), dp(8), dp(12), dp(8));
        return button;
    }

    /** Tombol ringkas untuk baris berisi 2-3 tombol berdampingan: satu baris, tidak menumpuk/patah. */
    private Button compactButton(String label) {
        Button b = actionButton(label);
        b.setTextSize(12);
        b.setSingleLine(true);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(6), dp(4), dp(6), dp(4));
        return b;
    }

    private LinearLayout panel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(15), dp(16), dp(15));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(PANEL);
        bg.setStroke(dp(1), LINE);
        bg.setCornerRadius(dp(14));
        box.setBackground(bg);
        return box;
    }
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(uiLabel(value));
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private LinearLayout.LayoutParams margin(int l, int top, int r, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(l), dp(top), dp(r), dp(bottom));
        return p;
    }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(-1, -2);
    }
    private int dp(float value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
}
