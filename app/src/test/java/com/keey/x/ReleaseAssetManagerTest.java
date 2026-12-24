package com.keey.x;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;

public class ReleaseAssetManagerTest {
    @Test public void releaseCatalogMatchesCurrentPublishedAssets() {
        assertEquals(35, ReleaseAssetManager.assets().size());
        assertEquals(35, ReleaseAssetManager.TOTAL_ASSETS);
        Set<Integer> ids = new HashSet<>();
        Set<String> names = new HashSet<>();
        long total = 0L;
        for (ReleaseAssetManager.Asset asset : ReleaseAssetManager.assets()) {
            assertTrue(ids.add(asset.id));
            assertTrue(names.add(asset.name));
            assertTrue(asset.size > 0L);
            assertTrue(asset.sha256.matches("[0-9a-f]{64}"));
            assertTrue(asset.downloadUrl().startsWith(
                    "https://github.com/keeyx666/Native-Project/releases/download/leeyx-body-v11/"));
            total += asset.size;
        }
        assertEquals(ReleaseAssetManager.TOTAL_BYTES, total);
    }

    @Test public void currentCatalogIncludesNewReleaseAssetsAndExcludesRemovedOnes() {
        assertNotNull(ReleaseAssetManager.findByName("0.zip"));
        assertEquals(ReleaseAssetManager.Category.ARCHIVE_REFERENCE, ReleaseAssetManager.findByName("0.zip").category);
        assertFalse(ReleaseAssetManager.findByName("0.zip").canAnalyzeAsModZip());
        assertTrue(ReleaseAssetManager.findByName("0.zip").isReferenceOnly());
        assertNotNull(ReleaseAssetManager.findByName("bahasa_indo.zip"));
        assertNotNull(ReleaseAssetManager.findByName("KeeyX-NonVIP-Soundtrack-Pack.zip"));
        assertNotNull(ReleaseAssetManager.findByName("content.rar.part7"));
        assertNotNull(ReleaseAssetManager.findByName("PES_2018_P_com.pes2018.port_V_v1.0-22.12.1905.apk"));
        assertNull(ReleaseAssetManager.findByName("dt41_bra_all.cpk"));
        assertNull(ReleaseAssetManager.findByName("dt43_bra_x36.cpk"));
        assertNull(ReleaseAssetManager.findByName("New.Body.Global.Model.v11.zip"));
    }

    @Test public void assetActionsAreLimitedToSupportedFormats() {
        assertTrue(ReleaseAssetManager.findByName("MINI.PATCH.PES18.V1.zip").canAnalyzeAsModZip());
        assertTrue(ReleaseAssetManager.findByName("dt32_x36.cpk").canInstallGameFile());
        assertTrue(ReleaseAssetManager.findByName("nxeart").canInstallGameFile());
        assertFalse(ReleaseAssetManager.findByName("MINI.PATCH.PES18.V1.zip").canInstallGameFile());
        assertTrue(ReleaseAssetManager.findByName("KeeyX-save-updated-nopass.Xsave").canImportKeeyXSave());
        assertFalse(ReleaseAssetManager.findByName("73ML-S7-20261205-0145-v4-cadangan-sebelum-kompres-120235-cadangan-sebelum-kompres-133120.imlsave").canImportKeeyXSave());
        assertTrue(ReleaseAssetManager.findByName("PES_2018_P_com.pes2018.port_V_v1.0-22.12.1905.apk").isReferenceOnly());
        assertEquals(ReleaseAssetManager.Category.SPLIT_ARCHIVE,
                ReleaseAssetManager.findByName("content.rar.part1").category);
    }

    @Test public void knownAssetsCanBeLookedUp() {
        assertNotNull(ReleaseAssetManager.findByName("dt36_x36.cpk"));
        assertNotNull(ReleaseAssetManager.find(16));
        assertNull(ReleaseAssetManager.find(999));
        assertNull(ReleaseAssetManager.findByName("not-a-release-file"));
    }
}
