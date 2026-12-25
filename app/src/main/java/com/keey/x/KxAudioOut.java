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

import java.util.concurrent.ConcurrentHashMap;

/** Perangkat keluaran suara saat ini (speaker HP, headset kabel, speaker/headset Bluetooth) beserta baterainya. */
public final class KxAudioOut {
    public static final class Info {
        /** "speaker", "headset", "bt", "bt_speaker", "bt_salon", "bt_headset", atau "bt_tws". */
        public String type = "speaker";
        public String name = "";
        /** 0-100, atau -1 bila tidak diketahui. */
        public int battery = -1;
        /** Persentase baterai HP yang terpisah dari baterai perangkat audio. */
        public int phoneBatteryLevel = -1;
    }

    private static final ConcurrentHashMap<String, Integer> BATTERY_CACHE = new ConcurrentHashMap<>();

    private KxAudioOut() { }

    public static boolean btPermissionMissing(Context c) {
        return Build.VERSION.SDK_INT >= 31 && c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED;
    }

    /** Current audio route, preferring the MediaPlayer's actual routed output while it is playing. */
    public static Info current(Context c) {
        Info in = new Info();
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            AudioDeviceInfo bt = null, wired = null;
            AudioDeviceInfo routed = MusicPlaybackService.routedOutputDevice();
            if (routed != null) {
                int t = routed.getType();
                if (isBluetoothDeviceType(t)) bt = routed;
                else if (isWiredDeviceType(t)) wired = routed;
                else in.name = Lang.t("Speaker HP");
            } else if (am != null) {
                // Paused/no MediaPlayer route: fall back to connected outputs, without
                // pretending the first device is an active route while playback is running.
                for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                    int t = d.getType();
                    if (bt == null && isBluetoothDeviceType(t)) bt = d;
                    else if (wired == null && isWiredDeviceType(t)) wired = d;
                }
            }
            if (bt != null) {
                in.name = deviceName(bt);
                in.type = classifyBluetooth(c, bt, in.name);
                in.battery = btBattery(c, bt);
            } else if (wired != null) {
                in.type = "headset";
                in.name = deviceName(wired);
                if (in.name.isEmpty()) in.name = "Headset";
            } else if (in.name == null || in.name.isEmpty()) {
                in.name = Lang.t("Speaker HP");
            }
        } catch (Throwable ignored) { }
        // Phone battery is independent; never present it as the Bluetooth device's level.
        in.phoneBatteryLevel = phoneBattery(c);
        if (!AudioOutputDevicePolicy.isBluetoothType(in.type)) in.battery = -1;
        return in;
    }

    static boolean isBluetoothSpeakerOutput(Context c, AudioDeviceInfo device) {
        if (device == null || !isBluetoothDeviceType(device.getType())) return false;
        return AudioOutputDevicePolicy.isBluetoothSpeakerType(
                classifyBluetooth(c, device, deviceName(device)));
    }

    private static String classifyBluetooth(Context c, AudioDeviceInfo device, String name) {
        int type = device.getType();
        boolean bleSpeaker = Build.VERSION.SDK_INT >= 31 && type == AudioDeviceInfo.TYPE_BLE_SPEAKER;
        boolean bleHeadset = Build.VERSION.SDK_INT >= 31 && type == AudioDeviceInfo.TYPE_BLE_HEADSET;
        int deviceClass = bluetoothDeviceClass(c, device);
        boolean classSpeaker = deviceClass == BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER;
        boolean classHeadset = deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET
                || deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE;
        return AudioOutputDevicePolicy.classifyBluetooth(name, bleSpeaker, bleHeadset,
                classSpeaker, classHeadset, type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO);
    }

    private static boolean isBluetoothDeviceType(int type) {
        return type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                || (Build.VERSION.SDK_INT >= 31 && (type == AudioDeviceInfo.TYPE_BLE_HEADSET
                || type == AudioDeviceInfo.TYPE_BLE_SPEAKER));
    }

    private static boolean isWiredDeviceType(int type) {
        return type == AudioDeviceInfo.TYPE_WIRED_HEADSET || type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                || type == AudioDeviceInfo.TYPE_USB_HEADSET || type == AudioDeviceInfo.TYPE_USB_DEVICE;
    }

    private static String deviceName(AudioDeviceInfo device) {
        try {
            CharSequence name = device.getProductName();
            return name == null ? "" : name.toString().trim();
        } catch (RuntimeException denied) { return ""; }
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
        String address = "";
        try {
            if (Build.VERSION.SDK_INT >= 31 && btPermissionMissing(c)) return -1;
            address = d.getAddress();
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null && address != null && !address.isEmpty() && Build.VERSION.SDK_INT >= 28) {
                BluetoothDevice device = adapter.getRemoteDevice(address);
                // Android keeps this system API hidden from the public SDK; use it only
                // when the device build exposes it, then fall back to system battery broadcasts.
                Object value = BluetoothDevice.class.getMethod("getBatteryLevel").invoke(device);
                int level = value instanceof Integer ? (Integer) value : -1;
                if (level >= 0 && level <= 100) {
                    BATTERY_CACHE.put(address, level);
                    return level;
                }
            }
        } catch (Throwable ignored) { }
        Integer cached = address.isEmpty() ? null : BATTERY_CACHE.get(address);
        return cached == null ? -1 : cached;
    }

    /** Receives Android's device-reported battery value; no percentage is synthesized. */
    static void rememberBattery(BluetoothDevice device, int level) {
        if (device == null) return;
        try {
            String address = device.getAddress();
            if (address == null || address.isEmpty()) return;
            if (level >= 0 && level <= 100) BATTERY_CACHE.put(address, level);
            else BATTERY_CACHE.remove(address);
        } catch (SecurityException ignored) { }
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
