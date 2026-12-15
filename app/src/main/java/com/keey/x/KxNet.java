package com.keey.x;

import android.content.Context;
import android.net.wifi.WifiManager;

/** Bantuan jaringan lokal. Beberapa HP membuang paket broadcast Wi-Fi tanpa MulticastLock. */
final class KxNet {
    private KxNet() { }

    static Object multicastLock(Context c) {
        try {
            WifiManager w = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (w == null) return null;
            WifiManager.MulticastLock l = w.createMulticastLock("keeyx-local");
            l.setReferenceCounted(false);
            l.acquire();
            return l;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static void release(Object lock) {
        try { if (lock instanceof WifiManager.MulticastLock) ((WifiManager.MulticastLock) lock).release(); } catch (RuntimeException ignored) { }
    }
}
