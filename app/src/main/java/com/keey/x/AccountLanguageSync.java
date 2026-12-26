package com.keey.x;

import android.app.Activity;
import android.content.SharedPreferences;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Serialize writes across activity recreation. Only an explicit edit replaces a server choice. */
final class AccountLanguageSync {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static long revision; // UI thread only

    private AccountLanguageSync() {}

    static void sync(Activity activity, boolean edited) {
        long request = ++revision;
        NativeAccountSessionStore store = KxAccount.store(activity);
        String account = store.currentAccountId();
        if (account == null || account.isEmpty()) return;
        SharedPreferences pending = activity.getSharedPreferences("language_pending", Activity.MODE_PRIVATE);
        String choice = KeeyXLocale.selected(activity);
        if (edited) pending.edit().putString(account, choice).apply();
        boolean replace = pending.contains(account);
        String outgoing = pending.getString(account, choice);
        IO.execute(() -> {
            NativeCloudSaveCoordinator.SessionSnapshot session = store.capture();
            if (session == null || !account.equals(session.accountId)) return;
            try {
                NativeOnlineApiClient api = new NativeOnlineApiClient(NativeBackendConfig.fromBuildConfig().apiBaseUrl);
                String saved = api.syncLanguage(session.credential, outgoing, replace);
                if (!KeeyXLocale.validServerChoice(saved) || (replace && !outgoing.equals(saved))) return;
                activity.runOnUiThread(() -> {
                    if (revision != request || !store.isCurrent(session)
                            || !choice.equals(KeeyXLocale.selected(activity))) return;
                    if (replace) pending.edit().remove(account).apply();
                    // Never interrupt a running match. The next activity wrap applies a remote change.
                    if (!saved.equals(choice)) KeeyXLocale.setTag(activity, saved);
                });
            } catch (Exception unavailable) {
                // Offline or older server. Retry pending choices on next startup/login.
            }
        });
    }
}
