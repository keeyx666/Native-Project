package com.keey.x;

import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/** Verifies server-issued VIP entitlements with an embedded RSA public key. */
public final class NativeVipRsaSignatureVerifier implements NativeVipEntitlement.SignatureVerifier {
    private final PublicKey publicKey;

    /** @param publicKeyBase64 X.509 SubjectPublicKeyInfo DER, Base64 encoded. */
    public NativeVipRsaSignatureVerifier(String publicKeyBase64) {
        if (publicKeyBase64 == null || publicKeyBase64.trim().isEmpty()) {
            throw new IllegalArgumentException("Kunci publik VIP belum dikonfigurasi");
        }
        try {
            byte[] encoded = Base64.getDecoder().decode(publicKeyBase64);
            this.publicKey = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(encoded));
            if (!(this.publicKey instanceof RSAPublicKey)
                    || ((RSAPublicKey) this.publicKey).getModulus().bitLength() < 2048) {
                throw new IllegalArgumentException("Kunci publik RSA minimal 2048-bit");
            }
        } catch (Exception invalidKey) {
            throw new IllegalArgumentException("Kunci publik VIP tidak valid", invalidKey);
        }
    }

    @Override public boolean verify(String accountId, boolean active, long expiresAtEpochSeconds,
                                    String signatureBase64) {
        if (accountId == null || accountId.trim().isEmpty() || signatureBase64 == null
                || signatureBase64.trim().isEmpty() || expiresAtEpochSeconds <= 0L) return false;
        try {
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(publicKey);
            verifier.update(canonicalPayload(accountId, active, expiresAtEpochSeconds));
            return verifier.verify(Base64.getDecoder().decode(signatureBase64));
        } catch (Exception invalidSignature) {
            return false;
        }
    }

    /** Must exactly match the backend's signing contract. */
    static byte[] canonicalPayload(String accountId, boolean active, long expiry) {
        String payload = "keeyx-vip-v1\n" + accountId + "\n" + (active ? "true" : "false")
                + "\n" + expiry;
        return payload.getBytes(StandardCharsets.UTF_8);
    }
}
