package com.keey.x;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothClass;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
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
                // Fallback when there is no MediaPlayer route (for example while paused).
                // AudioManager's route flags identify active classic BT/wired paths; do not
                // choose an arbitrary connected device from GET_DEVICES_OUTPUTS.
                boolean canReadBluetoothRoute = Build.VERSION.SDK_INT < 31 || !btPermissionMissing(c);
                boolean a2dp = canReadBluetoothRoute && am.isBluetoothA2dpOn();
                boolean sco = canReadBluetoothRoute && am.isBluetoothScoOn();
                boolean cable = am.isWiredHeadsetOn();
                for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                    int t = d.getType();
                    if (bt == null && ((a2dp && t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
                            || (sco && t == AudioDeviceInfo.TYPE_BLUETOOTH_SCO))) bt = d;
                    else if (wired == null && cable && isWiredDeviceType(t)) wired = d;
                }
            }
            if (bt != null) {
                String reportedName = deviceName(c, bt);
                in.type = classifyBluetooth(c, bt, reportedName);
                in.name = isGenericDeviceName(reportedName)
                        ? bluetoothFallbackName(in.type) : reportedName;
                in.battery = btBattery(c, bt);
            } else if (wired != null) {
                in.type = "headset";
                in.name = deviceName(c, wired);
                if (in.name.isEmpty()) {
                    in.name = wired.getType() == AudioDeviceInfo.TYPE_USB_HEADSET
                            || wired.getType() == AudioDeviceInfo.TYPE_USB_DEVICE
                            ? "Headset USB" : "Headset kabel";
                }
            } else if (in.name == null || in.name.isEmpty()) {
                in.name = Lang.t("Speaker HP");
            }
        } catch (Throwable ignored) { }
        // Only peripheral-reported Bluetooth battery is exposed. Phone battery is never mixed in.
        if (!AudioOutputDevicePolicy.isBluetoothType(in.type)) in.battery = -1;
        return in;
    }

    static boolean isBluetoothSpeakerOutput(Context c, AudioDeviceInfo device) {
        if (device == null || !isBluetoothDeviceType(device.getType())) return false;
        return AudioOutputDevicePolicy.isBluetoothSpeakerType(
                classifyBluetooth(c, device, deviceName(c, device)));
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

    /**
     * Prefer Android's active-route product label. If it is generic or unavailable,
     * resolve the active Bluetooth address to its paired device name (when permission
     * is granted); never display an address/MAC as the device name.
     */
    private static String deviceName(Context c, AudioDeviceInfo device) {
        String product = "";
        try {
            CharSequence name = device.getProductName();
            product = name == null ? "" : name.toString().trim();
        } catch (RuntimeException ignored) { }
        if (!product.isEmpty() && !isGenericDeviceName(product)) return product;

        try {
            if (Build.VERSION.SDK_INT >= 31 && btPermissionMissing(c)) return product;
            String address = device.getAddress();
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null && address != null && !address.isEmpty()) {
                BluetoothDevice paired = adapter.getRemoteDevice(address);
                String pairedName = paired.getName();
                if (pairedName != null && !pairedName.trim().isEmpty()) return pairedName.trim();
            }
        } catch (Throwable ignored) { }
        return product;
    }

    private static boolean isGenericDeviceName(String name) {
        String value = name == null ? "" : name.trim().toLowerCase(java.util.Locale.ROOT);
        return value.isEmpty() || "bluetooth".equals(value) || "bluetooth audio".equals(value)
                || "bluetooth a2dp".equals(value) || "a2dp".equals(value)
                || "bluetooth le audio".equals(value) || "le audio".equals(value)
                || "ble audio".equals(value) || "bt audio".equals(value)
                || "audio device".equals(value) || "headset".equals(value) || "speaker".equals(value);
    }

    private static String bluetoothFallbackName(String type) {
        if ("bt_salon".equals(type)) return "Bluetooth speaker salon";
        if ("bt_speaker".equals(type)) return "Bluetooth speaker";
        if ("bt_tws".equals(type)) return "Bluetooth TWS";
        if ("bt_headset".equals(type)) return "Bluetooth headset";
        return "Bluetooth audio";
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

}
