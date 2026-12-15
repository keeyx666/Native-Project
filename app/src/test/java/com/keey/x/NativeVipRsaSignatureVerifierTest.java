package com.keey.x;

import static org.junit.Assert.*;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import org.junit.Test;

public class NativeVipRsaSignatureVerifierTest {
    @Test public void verifiesAuthenticServerSignatureAndRejectsTampering() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        String publicKey = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        NativeVipRsaSignatureVerifier verifier = new NativeVipRsaSignatureVerifier(publicKey);

        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update(NativeVipRsaSignatureVerifier.canonicalPayload("acct-1", true, 2_000L));
        String signature = Base64.getEncoder().encodeToString(signer.sign());

        assertTrue(verifier.verify("acct-1", true, 2_000L, signature));
        assertFalse(verifier.verify("acct-2", true, 2_000L, signature));
        assertFalse(verifier.verify("acct-1", false, 2_000L, signature));
        assertFalse(verifier.verify("acct-1", true, 2_001L, signature));
    }

    @Test public void rejectsMalformedPublicKey() {
        try {
            new NativeVipRsaSignatureVerifier("not-a-key");
            fail("Expected invalid key");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Kunci publik"));
        }
    }
}
