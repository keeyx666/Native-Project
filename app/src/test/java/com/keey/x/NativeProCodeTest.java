package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class NativeProCodeTest {
    private static KeyPair pair() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    private static String sign(KeyPair kp, String msg) throws Exception {
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(kp.getPrivate());
        s.update(msg.getBytes(StandardCharsets.UTF_8));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(s.sign());
    }

    private static String many(char c, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(c);
        return b.toString();
    }

    @Test public void deviceIdMatchesLegacyFormula() {
        // sha256("keeyx-pro|abc123def4567890")[0..10] dalam hex, dikelompokkan 4-4.
        assertEquals("246C-9039-FFA8-9168-0D66", NativeProCode.deviceIdFromAndroidId("abc123def4567890"));
    }

    @Test public void legacyPublicKeyIsValid() {
        assertNotNull(NativeProCode.parseKey(NativeProCode.LEGACY_PUBLIC_KEY));
        assertNotNull(NativeProCode.parseKey(NativeProCode.CURRENT_PUBLIC_KEY));
        assertEquals(2, NativeProCode.keysFrom("").size());
    }

    @Test public void deviceBoundPermanentCode() throws Exception {
        KeyPair kp = pair();
        List<PublicKey> keys = Collections.singletonList(kp.getPublic());
        String dev = "246C-9039-FFA8-9168-0D66";
        String code = sign(kp, "KEEYX-PRO|" + dev);
        assertEquals(NativeProCode.PERMANENT, NativeProCode.expiryMillis(code, dev, keys));
        assertEquals(NativeProCode.PERMANENT, NativeProCode.expiryMillis("  " + code.substring(0, 20) + "\n" + code.substring(20), dev, keys));
        assertEquals(0, NativeProCode.expiryMillis(code, "0000-0000-0000-0000-0000", keys));
        assertEquals(0, NativeProCode.expiryMillis(code, dev, Collections.singletonList(pair().getPublic())));
    }

    @Test public void expiringAndUniversalCodes() throws Exception {
        KeyPair kp = pair();
        List<PublicKey> keys = Collections.singletonList(kp.getPublic());
        long exp = 2_000_000_000L;
        String timed = exp + "." + sign(kp, "KEEYX-PRO|ABCD-ABCD-ABCD-ABCD-ABCD|" + exp);
        assertEquals(exp * 1000L, NativeProCode.expiryMillis(timed, "ABCD-ABCD-ABCD-ABCD-ABCD", keys));
        // Mengubah tanggal habis membuat tanda tangan tidak cocok.
        assertEquals(0, NativeProCode.expiryMillis((exp + 86400) + timed.substring(timed.indexOf('.')), "ABCD-ABCD-ABCD-ABCD-ABCD", keys));
        String uni = sign(kp, "KEEYX-PRO|*");
        assertEquals(NativeProCode.PERMANENT, NativeProCode.expiryMillis(uni, "1111-2222-3333-4444-5555", keys));
    }

    @Test public void garbageIsRejected() throws Exception {
        List<PublicKey> keys = Collections.singletonList(pair().getPublic());
        assertEquals(0, NativeProCode.expiryMillis("", "X", keys));
        assertEquals(0, NativeProCode.expiryMillis("abc", "X", keys));
        assertEquals(0, NativeProCode.expiryMillis("-5." + many('A', 80), "X", keys));
        assertEquals(0, NativeProCode.expiryMillis(many('A', 90), "X", keys));
        assertTrue(NativeProCode.keysFrom("bukan-kunci, ,").size() == 2);
    }
}
