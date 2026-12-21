package com.keey.x;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.BatteryManager;
import android.os.Build;

/** Perangkat keluaran suara saat ini (speaker HP, headset kabel, speaker/headset Bluetooth) beserta baterainya. */
public final class KxAudioOut {
    public static final class Info {
        /** "speaker", "headset", "bt_speaker", "bt_headset", atau "bt_tws". */
        public String type = "speaker";
        public String name = "";
        /** 0-100, atau -1 bila tidak diketahui. */
        public int battery = -1;
        /** true bila angka baterai milik HP (bukan perangkat Bluetooth). */
        public boolean phoneBattery;
    }

    private KxAudioOut() { }

    public static boolean btPermissionMissing(Context c) {
        return Build.VERSION.SDK_INT >= 31 && c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED;
    }

    public static Info current(Context c) {
        Info in = new Info();
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            AudioDeviceInfo bt = null, wired = null;
            if (am != null) {
                for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                    int t = d.getType();
                    if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                            || (Build.VERSION.SDK_INT >= 31 && t == AudioDeviceInfo.TYPE_BLE_HEADSET)
                            || (Build.VERSION.SDK_INT >= 31 && t == AudioDeviceInfo.TYPE_BLE_SPEAKER)) { if (bt == null) bt = d; }
                    else if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                            || t == AudioDeviceInfo.TYPE_USB_HEADSET || t == AudioDeviceInfo.TYPE_USB_DEVICE) { if (wired == null) wired = d; }
                }
            }
            if (bt != null) {
                int btType = bt.getType();
                CharSequence n = bt.getProductName();
                in.name = n == null ? "Bluetooth Audio" : n.toString();
                // A2DP is used by both speakers and headphones. Classify from the
                // product name first; only BLE_SPEAKER is unambiguously a speaker.
                boolean bleSpeaker = Build.VERSION.SDK_INT >= 31 && btType == AudioDeviceInfo.TYPE_BLE_SPEAKER;
                boolean headsetName = isHeadsetName(in.name);
                boolean twsName = isTwsName(in.name);
                boolean btSpeaker = bleSpeaker || (btType == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        && !headsetName && !twsName);
                in.type = btSpeaker ? "bt_speaker" : twsName ? "bt_tws" : "bt_headset";
                // Speaker salon/aktif yang dikenali sebagai perangkat bertenaga listrik
                // tidak menampilkan baterai; Android tidak menyediakan status charging
                // universal untuk baterai perangkat Bluetooth pihak ketiga.
                in.battery = btSpeaker && isMainsPoweredSpeakerName(in.name)
                        ? -1 : btBattery(c, bt);
            } else if (wired != null) {
                in.type = "headset";
                CharSequence n = wired.getProductName();
                in.name = n == null ? "Headset" : n.toString();
            } else {
                in.name = Lang.t("Speaker HP");
            }
        } catch (Throwable ignored) { }
        // Jangan pernah mengganti baterai perangkat audio dengan baterai HP.
        // Speaker kabel/salon tidak punya indikator baterai; Bluetooth hanya tampil
        // bila perangkat benar-benar menyediakan level baterai yang valid.
        if (!"bt_speaker".equals(in.type) && !"bt_headset".equals(in.type) && !"bt_tws".equals(in.type)) in.battery = -1;
        return in;
    }

    /** Best-effort hint for fixed, mains-powered speaker products. */
    private static boolean isMainsPoweredSpeakerName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.ROOT)
                .replace('-', ' ').replace('_', ' ');
        return n.contains("speaker salon") || n.contains("salon speaker")
                || n.contains("speaker aktif") || n.contains("active speaker")
                || n.contains("powered speaker") || n.contains("soundbar");
    }

    /** A2DP transport alone cannot distinguish Bluetooth headphones from speakers. */
    private static boolean isHeadsetName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.ROOT)
                .replace('-', ' ').replace('_', ' ');
        return n.contains("headset") || n.contains("headphone") || n.contains("earphone")
                || n.contains("earbud") || n.contains("airpods") || n.contains("buds")
                || n.contains("freebuds") || n.contains("soundcore liberty")
                || n.contains("jabra elite") || n.contains("wf 1000");
    }

    /** Best-effort name hint only: Android does not expose a universal TWS device category. */
    private static boolean isTwsName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.ROOT)
                .replace('-', ' ').replace('_', ' ');
        return n.contains("tws") || n.contains("earbud") || n.contains("airpods")
                || n.contains("galaxy buds") || n.contains("redmi buds")
                || n.contains("pixel buds") || n.contains("freebuds")
                || n.contains("earbuds") || n.contains("soundcore liberty")
                || n.contains("jabra elite") || n.contains("wf 1000");
    }

    private static int btBattery(Context c, AudioDeviceInfo d) {
        try {
            if (Build.VERSION.SDK_INT < 28 || btPermissionMissing(c)) return -1;
            String addr = d.getAddress();
            BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
            if (ad == null || addr == null || addr.length() == 0) return -1;
            BluetoothDevice dev = ad.getRemoteDevice(addr);
            Object v = BluetoothDevice.class.getMethod("getBatteryLevel").invoke(dev);
            int lv = v instanceof Integer ? (Integer) v : -1;
            return lv >= 0 && lv <= 100 ? lv : -1;
        } catch (Throwable e) { return -1; }
    }

    private static int phoneBattery(Context c) {
        try {
            Intent i = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return -1;
            int l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), s = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            return l < 0 ? -1 : Math.round(l * 100f / Math.max(1, s));
        } catch (Throwable e) { return -1; }
    }
}
