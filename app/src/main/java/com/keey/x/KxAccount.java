package com.keey.x;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Login akun KeeyX melalui Email OTP dan VIP dari server.
 *
 * - Email: masukkan email → server mengirim kode 6 digit → masukkan kode → sesi tersimpan terenkripsi.
 * - VIP dari server (pembayaran otomatis) dipasang ke VipStatus lewat NativeAccountVipRuntime.
 * Tanpa KEEYX_API_BASE_URL semua tombol menjelaskan bahwa server belum dikonfigurasi.
 */
public final class KxAccount {
    private static final ExecutorService BG = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "keeyx-account");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static NativeAccountVipRuntime runtime;
    private static NativeAccountSessionStore store;
    // Dedicated refresh lifecycle for authenticated APIs such as Cloud Save, independent of VIP setup.
    private static NativeAccountTokenLifecycle cloudTokenLifecycle;

    public interface LogoutCallback { void onComplete(boolean serverConfirmed); }

    private KxAccount() { }

    private static long nowSec() { return System.currentTimeMillis() / 1000L; }

    public static NativeAccountSessionStore store(Activity a) {
        if (store == null) store = new NativeAccountSessionStore(a.getApplicationContext(), KxAccount::nowSec);
        return store;
    }

    /** Dipanggil saat aplikasi dibuka: pasang VIP server dan perbarui statusnya bila sudah login. */
    public static void init(Activity a) {
        NativeBackendConfig cfg = NativeBackendConfig.fromBuildConfig();
        if (cfg.isAuthConfigured() && cloudTokenLifecycle == null) {
            try {
                NativeAccountSessionStore s = store(a);
                cloudTokenLifecycle = new NativeAccountTokenLifecycle(s,
                        new NativeAccountTokenApiClient(cfg.refreshEndpoint(), cfg.logoutEndpoint(), cfg.logoutAllEndpoint()),
                        () -> { if (runtime != null) runtime.invalidateVip(); }, KxAccount::nowSec);
            } catch (RuntimeException ignored) { cloudTokenLifecycle = null; }
        }
        if (!cfg.isVipConfigured() || runtime != null) { refresh(a, null); return; }
        try {
            NativeAccountSessionStore s = store(a);
            runtime = new NativeAccountVipRuntime(s,
                    new NativeAccountTokenApiClient(cfg.refreshEndpoint(), cfg.logoutEndpoint(), cfg.logoutAllEndpoint()),
                    () -> { }, KxAccount::nowSec, KxAccount::nowSec,
                    cfg.vipEntitlementEndpoint(), cfg.vipPublicKeyBase64,
                    new NativeVipApiClient(cfg.vipEntitlementEndpoint()), BG);
            VipStatus.setServerRuntime(runtime);
        } catch (RuntimeException e) {
            runtime = null;
        }
        refresh(a, null);
    }

    /** Perbarui VIP dari server (di latar). done dipanggil di thread UI. */
    public static void refresh(Activity a, Runnable done) {
        if (runtime == null || !store(a).hasValidSession()) { if (done != null) MAIN.post(done); return; }
        runtime.refreshVip(active -> { if (done != null) MAIN.post(done); });
    }

    public static boolean signedIn(Activity a) { return store(a).hasValidSession(); }

    /**
     * Ada sesi akun tersimpan (ID akun + refresh token). Dipakai gerbang login: token akses hanya hidup
     * beberapa menit, jadi pengguna yang sudah pernah masuk tidak diminta login ulang tiap membuka app.
     */
    public static boolean hasLogin(Activity a) {
        NativeAccountSessionStore s = store(a);
        String id = s.currentAccountId(), rt = s.currentRefreshToken();
        return id != null && !id.trim().isEmpty() && rt != null && !rt.trim().isEmpty();
    }

    public static String accountId(Activity a) { return store(a).currentAccountId(); }

    /** Obtain a fresh access token for a cloud request. Must be called from a background thread. */
    public static String prepareCloudAccessToken(Activity a) {
        NativeBackendConfig cfg = NativeBackendConfig.fromBuildConfig();
        if (!cfg.isAuthConfigured()) return null;
        NativeAccountSessionStore s = store(a);
        if (cloudTokenLifecycle == null) {
            synchronized (KxAccount.class) {
                if (cloudTokenLifecycle == null) {
                    try {
                        cloudTokenLifecycle = new NativeAccountTokenLifecycle(s,
                                new NativeAccountTokenApiClient(cfg.refreshEndpoint(), cfg.logoutEndpoint(), cfg.logoutAllEndpoint()),
                                () -> { if (runtime != null) runtime.invalidateVip(); }, KxAccount::nowSec);
                    } catch (RuntimeException ignored) { return null; }
                }
            }
        }
        if (!cloudTokenLifecycle.refreshIfNeeded(60)) return null;
        return s.currentAccessToken();
    }

    private static boolean configured(Activity a) {
        if (NativeBackendConfig.fromBuildConfig().isAuthConfigured()) return true;
        new KxDialog(a).setTitle("Server KeeyX belum aktif")
                .setMessage("Login butuh server KeeyX. Pasang server (backend/deploy/DEPLOY_VPS.md), isi KEEYX_API_BASE_URL di GitHub Variables, lalu build ulang.")
                .setPositiveButton("Mengerti", null).show();
        return false;
    }

    private static void toast(Activity a, String m) { KxToast.make(a, m, Toast.LENGTH_LONG).show(); }

    private static void onLoggedIn(Activity a, NativeAccountAuthCoordinator.SessionGrant g, Runnable done) {
        if (g == null || !store(a).storeVerifiedSession(g.accountId, g.accessToken, g.refreshToken, g.expiresAtEpochSeconds)) {
            toast(a, "Login gagal disimpan. Coba lagi.");
            return;
        }
        if (runtime != null) runtime.onAccountChanged();
        toast(a, "Login berhasil.");
        AccountLanguageSync.sync(a, false);
        refresh(a, done);
    }

    // ------------------------------------------------------------------ Email OTP

    public static void emailLogin(final Activity a, final Runnable done) {
        if (!configured(a)) return;
        final EditText in = new EditText(a);
        KxUi ui = KxUi.current();
        if (ui != null) ui.styleInput(in);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        in.setHint("email@kamu.com");
        new KxDialog(a).setTitle("Login dengan Email").setView(pad(a, in))
                .setNegativeButton("Batal", null)
                .setPositiveButton("Kirim kode", (d, w) -> {
                    final String email = in.getText().toString().trim();
                    final NativeBackendConfig cfg = NativeBackendConfig.fromBuildConfig();
                    BG.execute(() -> {
                        NativeEmailOtpApiClient.Challenge ch = null;
                        String requestError = null;
                        try { ch = new NativeEmailOtpApiClient(cfg.otpRequestEndpoint(), cfg.otpVerifyEndpoint()).requestCodeOrThrow(email); }
                        catch (NativeEmailOtpApiClient.OtpHttpException failure) { requestError = failure.userMessage(); }
                        catch (Exception failure) {
                            requestError = failure.getMessage() == null
                                    ? "Tidak dapat menghubungi server OTP. Periksa koneksi internet lalu coba lagi."
                                    : failure.getMessage();
                        }
                        final NativeEmailOtpApiClient.Challenge c = ch;
                        final String safeError = requestError;
                        MAIN.post(() -> {
                            if (c == null) toast(a, safeError == null ? "Kode tidak terkirim. Periksa alamat email dan koneksi internet." : safeError);
                            else askCode(a, email, c.challengeId, done);
                        });
                    });
                }).show();
    }

    private static void askCode(final Activity a, String email, final String challengeId, final Runnable done) {
        final EditText in = new EditText(a);
        KxUi ui = KxUi.current();
        if (ui != null) ui.styleInput(in);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(8)});
        in.setHint("6 digit");

        LinearLayout form = padOtp(a, in);
        final android.widget.TextView feedback = new android.widget.TextView(a);
        feedback.setTextSize(12);
        feedback.setTextColor(ui == null ? 0xFFFFA7A7 : ui.MUTED);
        feedback.setVisibility(android.view.View.GONE);
        int feedbackPad = Math.round(8 * a.getResources().getDisplayMetrics().density);
        feedback.setPadding(0, feedbackPad, 0, feedbackPad);
        form.addView(feedback, new LinearLayout.LayoutParams(-1, -2));

        final NativeBackendConfig cfg = NativeBackendConfig.fromBuildConfig();
        final android.app.AlertDialog dialog = new KxDialog(a).setTitle("Masukkan kode")
                .setMessage("Kode dikirim ke " + email + ". Gunakan email paling baru. Tempel 6 digit OTP dari Gmail. Kode berlaku beberapa menit.")
                .setView(form)
                .setNegativeButton("Batal", null)
                // Replaced after show(): the platform's default neutral-button listener dismisses
                // the dialog even when the resend request fails.
                .setNeutralButton("Kirim ulang kode", null)
                .setPositiveButton("Masuk", null)
                .show();

        final android.widget.Button submit = dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        final android.widget.Button resend = dialog.getButton(android.content.DialogInterface.BUTTON_NEUTRAL);
        if (submit == null || !dialog.isShowing()) {
            KxDialog.close(dialog);
            return;
        }
        final boolean[] verifying = {false};
        final boolean[] resending = {false};

        if (resend != null) {
            resend.setOnClickListener(v -> {
                if (resending[0] || verifying[0] || !KxDialog.alive(a) || !dialog.isShowing()) return;
                resending[0] = true;
                resend.setEnabled(false);
                submit.setEnabled(false);
                feedback.setText("Mengirim ulang kode ke email…");
                feedback.setTextColor(ui == null ? 0xFFB7C8DC : ui.MUTED);
                feedback.setVisibility(android.view.View.VISIBLE);
                BG.execute(() -> {
                    NativeEmailOtpApiClient.Challenge renewed = null;
                    String requestError = null;
                    try {
                        renewed = new NativeEmailOtpApiClient(cfg.otpRequestEndpoint(), cfg.otpVerifyEndpoint())
                                .requestCodeOrThrow(email);
                    } catch (NativeEmailOtpApiClient.OtpHttpException failure) {
                        requestError = failure.userMessage();
                    } catch (Exception failure) {
                        requestError = "Tidak dapat mengirim ulang kode. Periksa koneksi internet lalu coba lagi.";
                    }
                    final NativeEmailOtpApiClient.Challenge next = renewed;
                    final String safeError = requestError;
                    MAIN.post(() -> {
                        if (!KxDialog.alive(a) || !dialog.isShowing()) return;
                        resending[0] = false;
                        if (next == null) {
                            feedback.setText(safeError == null ? "Kode baru belum terkirim. Coba lagi." : safeError);
                            feedback.setTextColor(ui == null ? 0xFFFFA7A7 : 0xFFFF8F9D);
                            feedback.setVisibility(android.view.View.VISIBLE);
                            resend.setEnabled(true);
                            submit.setEnabled(true);
                        } else {
                            KxDialog.close(dialog);
                            askCode(a, email, next.challengeId, done);
                        }
                    });
                });
            });
        }

        submit.setOnClickListener(v -> {
            if (verifying[0] || resending[0] || !KxDialog.alive(a) || !dialog.isShowing()) return;
            final String code = in.getText().toString().trim();
            if (!code.matches("[0-9]{6,8}")) {
                feedback.setText("Masukkan 6–8 digit kode dari email KeeyX.");
                feedback.setVisibility(android.view.View.VISIBLE);
                return;
            }
            verifying[0] = true;
            submit.setEnabled(false);
            feedback.setText("Memeriksa kode dengan server KeeyX…");
            feedback.setTextColor(ui == null ? 0xFFB7C8DC : ui.MUTED);
            feedback.setVisibility(android.view.View.VISIBLE);
            BG.execute(() -> {
                NativeAccountAuthCoordinator.SessionGrant grant = null;
                String verifyError = null;
                try {
                    grant = new NativeEmailOtpApiClient(cfg.otpRequestEndpoint(), cfg.otpVerifyEndpoint())
                            .verifyCodeOrThrow(challengeId, code);
                } catch (NativeEmailOtpApiClient.OtpHttpException failure) {
                    verifyError = failure.userMessage();
                } catch (Exception failure) {
                    verifyError = failure.getMessage() == null
                            ? "Tidak dapat memverifikasi kode. Periksa internet lalu coba lagi."
                            : failure.getMessage();
                }
                final NativeAccountAuthCoordinator.SessionGrant verified = grant;
                final String safeError = verifyError;
                MAIN.post(() -> {
                    if (!KxDialog.alive(a) || !dialog.isShowing()) return;
                    verifying[0] = false;
                    if (verified != null) {
                        KxDialog.close(dialog);
                        onLoggedIn(a, verified, done);
                    } else {
                        feedback.setText(safeError == null ? "Verifikasi gagal. Periksa kode atau kirim ulang OTP." : safeError);
                        feedback.setTextColor(ui == null ? 0xFFFFA7A7 : 0xFFFF8F9D);
                        feedback.setVisibility(android.view.View.VISIBLE);
                        submit.setEnabled(true);
                    }
                });
            });
        });
    }

    /** Tempel hanya setelah pengguna menekan tombol; clipboard tidak dibaca di latar belakang. */
    private static void pasteOtp(Activity a, EditText input) {
        try {
            ClipboardManager clipboard = (ClipboardManager) a.getSystemService(Activity.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) {
                toast(a, "Clipboard kosong. Salin kode OTP dari Gmail terlebih dahulu.");
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                toast(a, "Clipboard kosong. Salin kode OTP dari Gmail terlebih dahulu.");
                return;
            }
            CharSequence copied = clip.getItemAt(0).coerceToText(a);
            java.util.regex.Matcher match = java.util.regex.Pattern
                    .compile("(?<![0-9])([0-9]{6,8})(?![0-9])")
                    .matcher(copied == null ? "" : copied);
            if (!match.find()) {
                toast(a, "Tidak ditemukan kode 6–8 digit di clipboard.");
                return;
            }
            input.setText(match.group(1));
            input.setSelection(input.length());
            toast(a, "Kode OTP ditempel. Periksa lalu tekan Masuk.");
        } catch (RuntimeException e) {
            toast(a, "Tidak bisa membaca clipboard. Tempel kode secara manual.");
        }
    }

    private static LinearLayout padOtp(Activity a, EditText input) {
        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(20 * a.getResources().getDisplayMetrics().density);
        content.setPadding(p, p / 3, p, 0);
        content.addView(input, new LinearLayout.LayoutParams(-1, -2));

        KxUi ui = KxUi.current();
        android.widget.Button paste = ui != null ? ui.button("Tempel OTP", false) : new android.widget.Button(a);
        if (ui == null) paste.setText("Tempel OTP");
        paste.setOnClickListener(v -> pasteOtp(a, input));

        LinearLayout actions = new LinearLayout(a);
        actions.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(-2, -2);
        buttonLp.topMargin = Math.round(10 * a.getResources().getDisplayMetrics().density);
        actions.addView(paste, buttonLp);
        content.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        return content;
    }

    // ------------------------------------------------------------------ Google

    public static void googleLogin(final Activity a, final Runnable done) {
        if (!configured(a)) return;
        final String clientId = BuildConfig.KEEYX_GOOGLE_WEB_CLIENT_ID == null ? "" : BuildConfig.KEEYX_GOOGLE_WEB_CLIENT_ID.trim();
        if (clientId.isEmpty()) {
            new KxDialog(a).setTitle("Login Google belum diatur")
                    .setMessage("Isi KEEYX_GOOGLE_WEB_CLIENT_ID (Client ID OAuth tipe Web, sama dengan GOOGLE_WEB_CLIENT_ID di server) di GitHub Variables, lalu build ulang. Sementara itu pakai Login dengan Email.")
                    .setPositiveButton("Mengerti", null).show();
            return;
        }
        try {
            com.google.android.libraries.identity.googleid.GetGoogleIdOption option =
                    new com.google.android.libraries.identity.googleid.GetGoogleIdOption.Builder()
                            .setFilterByAuthorizedAccounts(false)
                            .setServerClientId(clientId)
                            .setAutoSelectEnabled(false)
                            .build();
            androidx.credentials.GetCredentialRequest req = new androidx.credentials.GetCredentialRequest.Builder()
                    .addCredentialOption(option).build();
            androidx.credentials.CredentialManager cm = androidx.credentials.CredentialManager.create(a);
            cm.getCredentialAsync(a, req, new android.os.CancellationSignal(), BG,
                    new androidx.credentials.CredentialManagerCallback<androidx.credentials.GetCredentialResponse,
                            androidx.credentials.exceptions.GetCredentialException>() {
                        @Override public void onResult(androidx.credentials.GetCredentialResponse r) {
                            String token = null;
                            try {
                                androidx.credentials.Credential c = r.getCredential();
                                if (c instanceof androidx.credentials.CustomCredential && com.google.android.libraries.identity.googleid
                                        .GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) {
                                    token = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
                                            .createFrom(c.getData()).getIdToken();
                                }
                            } catch (Exception ignored) { }
                            if (token == null) { MAIN.post(() -> toast(a, "Akun Google tidak bisa dipakai.")); return; }
                            NativeAccountAuthCoordinator.SessionGrant g = null;
                            try { g = new NativeAccountAuthApiClient(NativeBackendConfig.fromBuildConfig().authSessionEndpoint()).exchange("google", token); }
                            catch (Exception ignored) { }
                            final NativeAccountAuthCoordinator.SessionGrant grant = g;
                            MAIN.post(() -> {
                                if (grant == null) toast(a, "Server menolak login Google. Coba lagi atau pakai Email.");
                                else onLoggedIn(a, grant, done);
                            });
                        }
                        @Override public void onError(androidx.credentials.exceptions.GetCredentialException e) {
                            final boolean cancelled = e instanceof androidx.credentials.exceptions.GetCredentialCancellationException;
                            MAIN.post(() -> { if (!cancelled) toast(a, "Tidak ada akun Google yang bisa dipakai di HP ini."); });
                        }
                    });
        } catch (Throwable t) {
            toast(a, "Login Google belum tersedia di HP ini. Pakai Login dengan Email.");
        }
    }

    // ------------------------------------------------------------------ keluar

    public static void logout(final Activity a, final Runnable done) {
        if (runtime != null) {
            runtime.logout(revoked -> MAIN.post(() -> { store(a).clear(); if (done != null) done.run(); }));
        } else if (cloudTokenLifecycle != null) {
            BG.execute(() -> {
                cloudTokenLifecycle.logoutFromServer();
                MAIN.post(() -> { store(a).clear(); if (done != null) done.run(); });
            });
        } else {
            store(a).clear();
            if (done != null) done.run();
        }
    }

    /** Revoke active sessions on every device and clear this device on every outcome. */
    public static void logoutAll(final Activity a, final LogoutCallback done) {
        if (runtime != null) {
            runtime.logoutAll(revoked -> MAIN.post(() -> {
                store(a).clear();
                if (done != null) done.onComplete(revoked);
            }));
        } else if (cloudTokenLifecycle != null) {
            BG.execute(() -> {
                boolean revoked = cloudTokenLifecycle.logoutAllFromServer();
                MAIN.post(() -> {
                    store(a).clear();
                    if (done != null) done.onComplete(revoked);
                });
            });
        } else {
            store(a).clear();
            if (done != null) done.onComplete(false);
        }
    }

    private static LinearLayout pad(Activity a, EditText in) {
        LinearLayout f = new LinearLayout(a);
        f.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(20 * a.getResources().getDisplayMetrics().density);
        f.setPadding(p, p / 3, p, 0);
        f.addView(in, new LinearLayout.LayoutParams(-1, -2));
        return f;
    }
}
