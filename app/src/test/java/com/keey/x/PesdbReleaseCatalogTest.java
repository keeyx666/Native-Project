package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class PesdbReleaseCatalogTest {
    @Test public void comparesSemanticVersionNumbers(){
        assertTrue(PesdbReleaseCatalog.compareVersions("1.10.0","1.9.9")>0);
        assertTrue(PesdbReleaseCatalog.compareVersions("2.0.0","1.99.99")>0);
        assertEquals(0,PesdbReleaseCatalog.compareVersions("0.1.0","0.1.0"));
    }
}
