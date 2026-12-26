package com.keey.x;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class Pes18ReleaseAssetCatalogTest {
    @Test public void allEntriesResolveToUniqueDownloadRecords() {
        assertEquals(40,Pes18ReleaseAssetCatalog.all().size());
        Set<String> names=new HashSet<>();
        for(Pes18ReleaseAssetCatalog.Item item:Pes18ReleaseAssetCatalog.all()){
            assertTrue(names.add(item.assetName));
            assertNotNull(Pes18ReleaseAssetCatalog.releaseAsset(item));
            assertFalse(item.runtimeReady);
        }
    }
    @Test public void stadiumAndScoreboardSourcesAreCatalogued() {
        assertEquals(3,Pes18ReleaseAssetCatalog.inCategory(Pes18ReleaseAssetCatalog.Category.STADIUM_AND_PITCH).size());
        assertNotNull(Pes18ReleaseAssetCatalog.find("GRAFICOS.cpk"));
        assertNotNull(Pes18ReleaseAssetCatalog.find("GRAMADOS.zip"));
        assertNotNull(Pes18ReleaseAssetCatalog.find("PATCH.TURF_PITCH_RUMPUT.zip"));
        assertNotNull(Pes18ReleaseAssetCatalog.find("SCOREBOARD.PES2018.PORT.zip"));
    }
    @Test public void gameplayAndAudioSourcesAreCatalogued() {
        assertEquals(2,Pes18ReleaseAssetCatalog.inCategory(Pes18ReleaseAssetCatalog.Category.GAMEPLAY_PATCH_SOURCE).size());
        assertNotNull(Pes18ReleaseAssetCatalog.find("pes18_elitevippatch_upd2627_callname.1.zip"));
        assertNotNull(Pes18ReleaseAssetCatalog.find("KeeyX-NonVIP-Soundtrack-Pack.zip"));
        assertNotNull(Pes18ReleaseAssetCatalog.find("dt36_x36.cpk"));
        assertNull(Pes18ReleaseAssetCatalog.find("New.Body.Global.Model.v11.zip"));
        assertNull(Pes18ReleaseAssetCatalog.find("KeeyX-save-updated-nopass.Xsave"));
    }
}
