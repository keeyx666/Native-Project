package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class PesdbReleaseCatalogTest {
    @Test public void comparesSemanticVersionNumbers(){
        assertTrue(PesdbReleaseCatalog.compareVersions("1.10.0","1.9.9")>0);
        assertTrue(PesdbReleaseCatalog.compareVersions("2.0.0","1.99.99")>0);
        assertEquals(0,PesdbReleaseCatalog.compareVersions("0.1.0","0.1.0"));
    }

    @Test public void acceptsOnlyTheExactReleaseAssetForItsTag(){
        String tag="pesdb-data-v1.2.3";
        String valid="https://github.com/keeyx666/Native-Project/releases/download/"+tag
                +"/KeeyX-PESDB-Release-Data-Pack.zip";
        assertTrue(PesdbReleaseCatalog.validAssetUrl(valid,tag));
        assertFalse(PesdbReleaseCatalog.validAssetUrl(valid,"pesdb-data-v1.2.4"));
        assertFalse(PesdbReleaseCatalog.validAssetUrl(valid.replace("keeyx666/Native-Project","attacker/repo"),tag));
        assertFalse(PesdbReleaseCatalog.validAssetUrl(valid.replace(".zip","-other.zip"),tag));
        assertFalse(PesdbReleaseCatalog.validAssetUrl(valid.replace("https://","http://"),tag));
        assertFalse(PesdbReleaseCatalog.validAssetUrl(valid+"?redirect=evil",tag));
        assertFalse(PesdbReleaseCatalog.validAssetUrl(valid.replace("github.com","github.com.evil.test"),tag));
    }
}
