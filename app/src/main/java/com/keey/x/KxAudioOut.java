package com.keey.x;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothClass;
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
        /** Persentase baterai HP yang terpisah dari baterai perangkat audio. */
        public int phoneBatteryLevel = -1;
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
                boolean bleSpeaker = Build.VERSION.SDK_INT >= 31 && btType == AudioDeviceInfo.TYPE_BLE_SPEAKER;
                boolean bleHeadset = Build.VERSION.SDK_INT >= 31 && btType == AudioDeviceInfo.TYPE_BLE_HEADSET;
                // A2DP is used by both speakers and headphones, so never label every
                // A2DP route as a speaker. Prefer the product name where the route API
                // does not publish a distinct device class.
                String fallback = bleSpeaker ? "Speaker Bluetooth"
                        : bleHeadset ? "Headset Bluetooth" : "Audio Bluetooth";
                try {
                    CharSequence n = bt.getProductName();
                    in.name = n == null ? fallback : n.toString();
                } catch (SecurityException denied) { in.name = fallback; }
                int deviceClass = bluetoothDeviceClass(c, bt);
                boolean tws = isTwsName(in.name);
                boolean classSpeaker = deviceClass == BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER
                        || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO
                        || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO
                        || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO
                        || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER;
                boolean classHeadset = deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES
                        || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
                        || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE;
                boolean speaker = bleSpeaker || classSpeaker || (!bleHeadset && !classHeadset && isSpeakerName(in.name));
                in.type = tws ? "bt_tws" : speaker ? "bt_speaker" : "bt_headset";
                in.battery = btBattery(c, bt);
            } else if (wired != null) {
                in.type = "headset";
                CharSequence n = wired.getProductName();
                in.name = n == null ? "Headset" : n.toString();
            } else {
                in.name = Lang.t("Speaker HP");
            }
        } catch (Throwable ignored) { }
        // Phone battery is independent; never present it as the Bluetooth device's level.
        in.phoneBatteryLevel = phoneBattery(c);
        if (!"bt_speaker".equals(in.type) && !"bt_headset".equals(in.type) && !"bt_tws".equals(in.type)) in.battery = -1;
        return in;
    }

    /** A2DP is generic; use conservative product-name hints instead of mislabelling headphones as speakers. */
    private static boolean isSpeakerName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.ROOT)
                .replace('-', ' ').replace('_', ' ');
        return n.contains("speaker") || n.contains("soundbar") || n.contains("boombox")
                || n.contains("partybox") || n.contains("sound tower")
                || n.contains("jbl flip") || n.contains("jbl charge") || n.contains("jbl go")
                || n.contains("sony srs") || n.contains("marshall emberton")
                || n.contains("ue boom") || n.contains("ultimate ears")
                || n.contains("soundcore motion") || n.contains("stormbox");
    }

    /** Best-effort name hint only: Android does not expose a universal TWS device category. */
    private static boolean isTwsName(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(java.util.Locale.ROOT)
                .replace('-', ' ').replace('_', ' ');
        return n.contains("tws") || n.contains("earbud") || n.contains("earbuds")
                || n.contains("airpods") || n.contains("buds") || n.contains("freebuds")
                || n.contains("soundcore liberty") || n.contains("jabra elite")
                || n.contains("wf 1000");
    }

    private static int bluetoothDeviceClass(Context c, AudioDeviceInfo d) {
        try {
            if (Build.VERSION.SDK_INT >= 31 && btPermissionMissing(c)) return -1;
            String address = d.getAddress();
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || address == null || address.isEmpty()) return -1;
            BluetoothDevice device = adapter.getRemoteDevice(address);
            BluetoothClass bluetoothClass = device.getBluetoothClass();
            return bluetoothClass == null ? -1 : bluetoothClass.getDeviceClass();
        } catch (Throwable ignored) { return -1; }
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
