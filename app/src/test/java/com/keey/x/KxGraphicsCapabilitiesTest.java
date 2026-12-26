package com.keey.x;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class KxGraphicsCapabilitiesTest {
    @Test public void decodesOpenGlesFeatureVersion() {
        assertEquals("3.2", KxGraphicsCapabilities.formatOpenGlesVersion((3 << 16) | 2));
        assertEquals("Tidak diketahui", KxGraphicsCapabilities.formatOpenGlesVersion(0));
        assertEquals("Tidak diketahui", KxGraphicsCapabilities.formatOpenGlesVersion(-1));
    }

    @Test public void decodesPackedVulkanVersion() {
        int version = (1 << 22) | (1 << 12) | 3;
        assertEquals("1.1.3", KxGraphicsCapabilities.formatVulkanVersion(version));
        assertEquals("Tidak terdeteksi", KxGraphicsCapabilities.formatVulkanVersion(0));
        assertEquals("Tidak terdeteksi", KxGraphicsCapabilities.formatVulkanVersion(-1));
    }

    @Test public void formatsAndroidThermalStatesWithoutChangingDevicePolicy() {
        assertEquals("Normal", KxGraphicsCapabilities.formatThermalStatus(0));
        assertEquals("Ringan", KxGraphicsCapabilities.formatThermalStatus(1));
        assertEquals("Sedang", KxGraphicsCapabilities.formatThermalStatus(2));
        assertEquals("Berat", KxGraphicsCapabilities.formatThermalStatus(3));
        assertEquals("Kritis", KxGraphicsCapabilities.formatThermalStatus(4));
        assertEquals("Darurat", KxGraphicsCapabilities.formatThermalStatus(5));
        assertEquals("Shutdown", KxGraphicsCapabilities.formatThermalStatus(6));
        assertEquals("Tidak tersedia", KxGraphicsCapabilities.formatThermalStatus(-1));
    }
}
