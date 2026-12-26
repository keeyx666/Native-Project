package com.keey.x;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;

import java.util.Locale;

/**
 * Read-only Android graphics/device capability profile for diagnostics and safe quality decisions.
 * Does not initialize a graphics context, load external native libraries, or change Filament's backend.
 */
public final class KxGraphicsCapabilities {
    private static final String FEATURE_VULKAN_LEVEL = "android.hardware.vulkan.level";
    private static final String FEATURE_VULKAN_VERSION = "android.hardware.vulkan.version";

    private KxGraphicsCapabilities() { }

    public static String describe(Context context) {
        Context app = context.getApplicationContext();
        PackageManager pm = app.getPackageManager();
        int glVersion = openGlesVersion(app);
        int vkVersion = featureVersion(pm, FEATURE_VULKAN_VERSION);
        int vkLevel = featureVersion(pm, FEATURE_VULKAN_LEVEL);
        long totalRam = totalRamBytes(app);
        int cores = Math.max(1, Runtime.getRuntime().availableProcessors());
        float refresh = KxPerf.displayRefreshRate(app);
        String[] abis = Build.SUPPORTED_ABIS == null ? new String[0] : Build.SUPPORTED_ABIS;
        String abi = abis.length == 0 ? "Tidak diketahui" : abis[0];
        StringBuilder out = new StringBuilder();
        out.append("Perangkat: ").append(KxPerf.deviceName());
        out.append("\nAndroid: ").append(Build.VERSION.RELEASE == null ? "?" : Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(')');
        out.append("\nRAM: ").append(totalRam > 0
                ? String.format(Locale.ROOT, "%.1f GB", totalRam / 1073741824.0)
                : "Tidak diketahui");
        out.append(" · CPU: ").append(cores).append(" inti");
        out.append("\nOpenGL ES: ").append(formatOpenGlesVersion(glVersion));
        out.append("\nVulkan: ").append(vkVersion > 0 ? formatVulkanVersion(vkVersion) : "Tidak terdeteksi");
        if (vkLevel >= 0) out.append(" · hardware level ").append(vkLevel);
        out.append("\nLayar: ").append(String.format(Locale.ROOT, "%.0f Hz", refresh));
        out.append(" · ABI: ").append(abi);
        out.append("\nSuhu perangkat: ").append(thermalStatus(app));
        out.append("\nKualitas KeeyX: ").append(KxPerf.tierName(KxPerf.tier(app)));
        return out.toString();
    }

    private static int openGlesVersion(Context context) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) return -1;
            android.content.pm.ConfigurationInfo config = manager.getDeviceConfigurationInfo();
            return config == null ? -1 : config.reqGlEsVersion;
        } catch (RuntimeException ignored) {
            return -1;
        }
    }

    static int featureVersion(PackageManager pm, String featureName) {
        if (pm == null || featureName == null) return -1;
        try {
            FeatureInfo[] features = pm.getSystemAvailableFeatures();
            if (features == null) return -1;
            for (FeatureInfo feature : features) {
                if (feature != null && featureName.equals(feature.name)) return feature.version;
            }
        } catch (RuntimeException ignored) { }
        return -1;
    }

    static String formatOpenGlesVersion(int encoded) {
        if (encoded <= 0) return "Tidak diketahui";
        int major = (encoded >>> 16) & 0xffff;
        int minor = encoded & 0xffff;
        return major + "." + minor;
    }

    /** Android reports Vulkan FEATURE_VULKAN_HARDWARE_VERSION as a packed VkVersion. */
    static String formatVulkanVersion(int encoded) {
        if (encoded <= 0) return "Tidak terdeteksi";
        int major = (encoded >>> 22) & 0x7f;
        int minor = (encoded >>> 12) & 0x3ff;
        int patch = encoded & 0xfff;
        if (major <= 0) return "Tersedia (versi tidak diketahui)";
        return major + "." + minor + "." + patch;
    }

    static String formatThermalStatus(int status) {
        switch (status) {
            case 0: return "Normal";
            case 1: return "Ringan";
            case 2: return "Sedang";
            case 3: return "Berat";
            case 4: return "Kritis";
            case 5: return "Darurat";
            case 6: return "Shutdown";
            default: return "Tidak tersedia";
        }
    }

    private static String thermalStatus(Context context) {
        if (Build.VERSION.SDK_INT < 29) return "Tidak didukung Android ini";
        try {
            PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return power == null ? "Tidak tersedia" : formatThermalStatus(power.getCurrentThermalStatus());
        } catch (RuntimeException ignored) {
            return "Tidak tersedia";
        }
    }

    private static long totalRamBytes(Context context) {
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) return -1L;
            ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            return Math.max(0L, info.totalMem);
        } catch (RuntimeException ignored) {
            return -1L;
        }
    }
}
