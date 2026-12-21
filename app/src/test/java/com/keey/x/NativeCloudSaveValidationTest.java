package com.keey.x;

import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

import org.junit.Test;

public class NativeCloudSaveValidationTest {
    private byte[] gzip(String json) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(json.getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }

    @Test public void rejectsLegacySaveEvenWhenGzippedForCloud() throws Exception {
        String legacy = "{\"format\":\"73ml-save\",\"schema\":1}";
        try {
            NativeCloudSaveApiClient.validateXsave(gzip(legacy));
            fail("Legacy payload must not be accepted as a cloud .Xsave");
        } catch (Exception expected) {
            // strict readXsave rejects legacy data even when its bytes are valid gzip
        }
    }

    @Test public void rejectsGzipJsonWithoutKeeyXEnvelope() throws Exception {
        try {
            NativeCloudSaveApiClient.validateXsave(gzip("{\"format\":\"other\",\"schema\":1}"));
            fail("Non-KeeyX envelope must be rejected");
        } catch (Exception expected) {
            // strict envelope validation is required
        }
    }

    @Test public void rejectsNonGzipBytes() throws Exception {
        try {
            NativeCloudSaveApiClient.validateXsave("73ml-save".getBytes(StandardCharsets.UTF_8));
            fail("Non-gzip payload must be rejected");
        } catch (Exception expected) {
            // strict gzip validation is required
        }
    }
}
