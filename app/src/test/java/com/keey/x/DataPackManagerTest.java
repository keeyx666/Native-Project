package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.Arrays;

import org.junit.Test;

public class DataPackManagerTest {
    @Test public void obfuscationMatchesGradleAndRoundTrips() {
        // Nilai yang sama dihasilkan kxObf di app/build.gradle (XOR "com.keey.x/kx-pack" lalu Base64).
        assertEquals("MQ4FTxgMBEgcSw6oxA==", DataPackManager.obf("Rahasia123!ü"));
        assertEquals("Rahasia123!ü", DataPackManager.deobf("MQ4FTxgMBEgcSw6oxA=="));
        assertEquals("", DataPackManager.deobf(""));
        assertEquals("", DataPackManager.deobf("%%%bukan-base64"));
    }

    @Test public void urlEncodingRoundTrips() {
        String u = "https://huggingface.co/datasets/x/y/resolve/main/keeyx-data.zip";
        assertEquals(u, DataPackManager.dec(DataPackManager.enc(u)));
        assertEquals("", DataPackManager.enc(""));
        assertEquals("", DataPackManager.dec(null));
    }

    @Test public void cleanRejectsTraversalAndNormalisesSeparators() throws IOException {
        assertEquals("a/b.ogg", DataPackManager.clean("a\\b.ogg"));
        assertEquals("x/y.ogg", DataPackManager.clean("//x/y.ogg"));
        try {
            DataPackManager.clean("narracao_origem/../../Android/data/evil");
            fail("path traversal harus ditolak");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test public void prefixOnlyStrippedWhenEverythingIsInsideTargetFolder() {
        DataPackManager.Pack k = DataPackManager.Pack.KOMENTATOR;
        assertEquals("narracao_origem/", DataPackManager.detectPrefixNames(
                Arrays.asList("narracao_origem/a.ogg", "narracao_origem/sub/b.ogg"), k));
        assertEquals("", DataPackManager.detectPrefixNames(Arrays.asList("narracao_origem/a.ogg", "lain/b.ogg"), k));
        assertEquals("", DataPackManager.detectPrefixNames(Arrays.asList("narracao_origem/a.ogg"), DataPackManager.Pack.DATA));
    }
}
