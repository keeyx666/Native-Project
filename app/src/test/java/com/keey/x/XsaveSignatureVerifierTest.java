package com.keey.x;

import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters;
import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.zip.GZIPOutputStream;

import static org.junit.Assert.*;

public class XsaveSignatureVerifierTest {
    private static final String KEY_ID = "keeyx-ed25519-v1";

    @Test public void rejectsUnsafeIntegerTokensBeforeOrgJsonCanInterpretThem() throws Exception {
        XsaveSignatureVerifier.validateIntegerTokens(readFixture("numeric-safe.json"));
        XsaveSignatureVerifier.validateIntegerTokens("{\"safe\":9007199254740991,\"decimal\":1e20,\"text\":\"9007199254740993\"}");
        try {
            XsaveSignatureVerifier.validateIntegerTokens(readFixture("numeric-unsafe.json"));
            fail("Expected unsafe integer rejection");
        } catch (IllegalArgumentException expected) {
            assertEquals("xsave_json_integer_unsafe", expected.getMessage());
        }
        try {
            XsaveSignatureVerifier.validateIntegerTokens("{\"unsafe\":-9007199254740992}");
            fail("Expected negative unsafe integer rejection");
        } catch (IllegalArgumentException expected) {
            assertEquals("xsave_json_integer_unsafe", expected.getMessage());
        }
    }

    @Test public void canonicalJsonUsesSortedKeysAndStableNumberText() throws Exception {
        JSONObject value = new JSONObject("{\"z\":1.0,\"a\":{\"y\":2,\"b\":3},\"list\":[2,1]}");
        assertEquals("{\"a\":{\"b\":3,\"y\":2},\"list\":[2,1],\"z\":1}",
                XsaveSignatureVerifier.canonicalJson(value));
    }

    @Test public void canonicalJsonEscapesUnpairedSurrogatesLikeEcmaScript() throws Exception {
        JSONObject value = new JSONObject()
                .put("unpaired", new String(new char[]{(char) 0xD800}))
                .put("pair", "😀");
        String expected = "{\"pair\":\"😀\",\"unpaired\":\"" + "\\" + "u" + "d800\"}";
        assertEquals(expected, XsaveSignatureVerifier.canonicalJson(value));
    }

    @Test public void canonicalNumberBoundariesMatchEcmaScriptJsonSerialization() throws Exception {
        JSONObject values = new JSONObject()
                .put("negativeZero", -0.0d)
                .put("smallestDecimal", 0.000001d)
                .put("smallExponent", 0.0000001d)
                .put("largeDecimal", 1.0e20d)
                .put("largeExponent", 1.0e21d);
        assertEquals("{\"largeDecimal\":100000000000000000000,\"largeExponent\":1e+21,"
                + "\"negativeZero\":0,\"smallExponent\":1e-7,\"smallestDecimal\":0.000001}",
                XsaveSignatureVerifier.canonicalJson(values));
    }

    @Test public void canonicalJsonMatchesSharedExponentAndBoundaryNumberVectors() throws Exception {
        JSONObject value = new JSONObject("{\"huge\":1e21,\"small\":1e-7,\"safeMax\":9007199254740991,\"negativeZero\":-0.0,\"big\":1e20,\"tiny\":1e-6}");
        assertEquals("{\"big\":100000000000000000000,\"huge\":1e+21,\"negativeZero\":0,\"safeMax\":9007199254740991,\"small\":1e-7,\"tiny\":0.000001}",
                XsaveSignatureVerifier.canonicalJson(value));
    }

    @Test public void verifiesTheSameSignedFixtureAsNodeAndRejectsMutation() throws Exception {
        String fixture = readFixture("signed-cross-runtime.json");
        String publicKey = readFixture("signed-cross-runtime-public-key.txt").trim();
        assertTrue(XsaveSignatureVerifier.verifyPacked(gzip(fixture), publicKey, KEY_ID));

        JSONObject altered = new JSONObject(fixture);
        altered.getJSONObject("career").put("manager", "Tampered Manager");
        assertFalse(XsaveSignatureVerifier.verifyPacked(gzip(altered.toString()), publicKey, KEY_ID));
    }

    @Test public void validSignedEnvelopePassesAndAnyContentChangeFails() throws Exception {
        Ed25519PrivateKeyParameters privateKey = new Ed25519PrivateKeyParameters(new SecureRandom());
        byte[] publicKey = privateKey.generatePublicKey().getEncoded();
        JSONObject unsigned = new JSONObject()
                .put("format", "keeyx-career-save")
                .put("schema", 2)
                .put("career", new JSONObject()
                        .put("manager", "Manager")
                        .put("sourceSave", new JSONObject()
                                .put("format", "73ml-save")
                                .put("schema", 6)
                                .put("tables", new JSONObject()
                                        .put("squads", new JSONObject()
                                                .put("cols", new org.json.JSONArray().put("id").put("name"))
                                                .put("rows", new org.json.JSONArray().put(
                                                        new org.json.JSONArray().put(1).put("KeeyX FC")))))));

        byte[] canonical = XsaveSignatureVerifier.canonicalJson(unsigned).getBytes(StandardCharsets.UTF_8);
        byte[] domain = "KeeyX.Xsave.Ed25519.v2\0".getBytes(StandardCharsets.UTF_8);
        byte[] message = new byte[domain.length + canonical.length];
        System.arraycopy(domain, 0, message, 0, domain.length);
        System.arraycopy(canonical, 0, message, domain.length, canonical.length);
        Ed25519Signer signer = new Ed25519Signer();
        signer.init(true, privateKey);
        signer.update(message, 0, message.length);
        String signature = java.util.Base64.getEncoder().encodeToString(signer.generateSignature());

        JSONObject signed = new JSONObject(unsigned.toString()).put("integrity", new JSONObject()
                .put("algorithm", "Ed25519").put("keyId", KEY_ID).put("signature", signature));
        byte[] packed = gzip(signed.toString());
        String keyBase64 = java.util.Base64.getEncoder().encodeToString(publicKey);
        assertTrue(XsaveSignatureVerifier.verifyPacked(packed, keyBase64, KEY_ID));

        JSONObject altered = new JSONObject(signed.toString());
        altered.getJSONObject("career").put("manager", "Altered");
        assertFalse(XsaveSignatureVerifier.verifyPacked(gzip(altered.toString()), keyBase64, KEY_ID));
    }

    @Test public void rejectsUnknownKeyAndUnsignedSchemaOne() throws Exception {
        assertFalse(XsaveSignatureVerifier.verifyPacked(gzip("{\"format\":\"keeyx-career-save\",\"schema\":1}"),
                java.util.Base64.getEncoder().encodeToString(new byte[32]), KEY_ID));
    }

    private static String readFixture(String name) throws Exception {
        try (java.io.InputStream input = XsaveSignatureVerifierTest.class.getResourceAsStream("/xsave/" + name)) {
            assertNotNull("Missing shared Xsave fixture: " + name, input);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static byte[] gzip(String value) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
            gzip.write(value.getBytes(StandardCharsets.UTF_8));
        }
        return out.toByteArray();
    }
}
