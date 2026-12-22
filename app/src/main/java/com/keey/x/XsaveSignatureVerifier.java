package com.keey.x;

import org.bouncycastle.crypto.signers.Ed25519Signer;
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** Verifies the server Ed25519 signature on password-free .Xsave schema 2 envelopes. */
public final class XsaveSignatureVerifier {
    private static final byte[] DOMAIN = "KeeyX.Xsave.Ed25519.v2\0".getBytes(StandardCharsets.UTF_8);
    private static final int MAX_PLAIN_BYTES = 64 * 1024 * 1024;

    private XsaveSignatureVerifier() { }

    public static boolean verifyPacked(byte[] packed) {
        return verifyPacked(packed, BuildConfig.KEEYX_XSAVE_PUBLIC_KEY_BASE64, BuildConfig.KEEYX_XSAVE_KEY_ID);
    }

    static boolean verifyPacked(byte[] packed, String publicKeyBase64, String expectedKeyId) {
        try {
            if (packed == null || packed.length < 3 || packed.length > 70 * 1024 * 1024
                    || (packed[0] & 255) != 0x1f || (packed[1] & 255) != 0x8b) return false;
            if (publicKeyBase64 == null || publicKeyBase64.trim().isEmpty()
                    || expectedKeyId == null || expectedKeyId.trim().isEmpty()) return false;
            byte[] publicKey = android.util.Base64.decode(publicKeyBase64, android.util.Base64.DEFAULT);
            if (publicKey.length != 32) return false;

            byte[] plain = gunzipBounded(packed);
            JSONObject root = new JSONObject(new String(plain, StandardCharsets.UTF_8));
            if (!"keeyx-career-save".equals(root.optString("format"))
                    || root.optInt("schema", -1) != 2) return false;
            JSONObject integrity = root.optJSONObject("integrity");
            if (integrity == null || !"Ed25519".equals(integrity.optString("algorithm"))
                    || !expectedKeyId.equals(integrity.optString("keyId"))) return false;
            String signatureText = integrity.optString("signature", "");
            if (signatureText.length() > 256) return false;
            byte[] signature = android.util.Base64.decode(signatureText, android.util.Base64.DEFAULT);
            if (signature.length != 64
                    || !android.util.Base64.encodeToString(signature, android.util.Base64.NO_WRAP).equals(signatureText)) return false;

            JSONObject unsigned = new JSONObject();
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!"integrity".equals(key)) unsigned.put(key, root.get(key));
            }
            byte[] canonical = canonicalJson(unsigned).getBytes(StandardCharsets.UTF_8);
            byte[] message = new byte[DOMAIN.length + canonical.length];
            System.arraycopy(DOMAIN, 0, message, 0, DOMAIN.length);
            System.arraycopy(canonical, 0, message, DOMAIN.length, canonical.length);

            Ed25519Signer verifier = new Ed25519Signer();
            verifier.init(false, new Ed25519PublicKeyParameters(publicKey, 0));
            verifier.update(message, 0, message.length);
            return verifier.verifySignature(signature);
        } catch (Exception invalid) {
            return false;
        }
    }

    private static byte[] gunzipBounded(byte[] packed) throws IOException {
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(packed));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = gzip.read(buffer)) != -1) {
                if (out.size() + count > MAX_PLAIN_BYTES) throw new IOException("Xsave too large");
                out.write(buffer, 0, count);
            }
            return out.toByteArray();
        }
    }

    static String canonicalJson(Object value) throws Exception {
        if (value == JSONObject.NULL || value == null) return "null";
        if (value instanceof String) return quote((String) value);
        if (value instanceof Boolean) return value.toString();
        if (value instanceof Number) return canonicalNumber((Number) value);
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            StringBuilder out = new StringBuilder("[");
            for (int i = 0; i < array.length(); i++) {
                if (i > 0) out.append(',');
                out.append(canonicalJson(array.get(i)));
            }
            return out.append(']').toString();
        }
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            List<String> keys = new ArrayList<>();
            Iterator<String> it = object.keys();
            while (it.hasNext()) keys.add(it.next());
            Collections.sort(keys);
            StringBuilder out = new StringBuilder("{");
            for (int i = 0; i < keys.size(); i++) {
                if (i > 0) out.append(',');
                String key = keys.get(i);
                out.append(quote(key)).append(':').append(canonicalJson(object.get(key)));
            }
            return out.append('}').toString();
        }
        throw new IllegalArgumentException("Unsupported JSON value");
    }

    private static String canonicalNumber(Number number) {
        if (number instanceof Byte || number instanceof Short || number instanceof Integer || number instanceof Long) {
            return number.toString();
        }
        double d = number.doubleValue();
        if (!Double.isFinite(d)) throw new IllegalArgumentException("Non-finite JSON number");
        if (d == 0d) return "0";
        BigDecimal value = new BigDecimal(Double.toString(d)).stripTrailingZeros();
        BigDecimal abs = value.abs();
        if (abs.compareTo(new BigDecimal("0.000001")) >= 0
                && abs.compareTo(new BigDecimal("1e21")) < 0) return value.toPlainString();
        String scientific = value.toString().replace("E", "e");
        int e = scientific.indexOf('e');
        if (e < 0) return scientific;
        String exponent = scientific.substring(e + 1);
        if (!exponent.startsWith("-") && !exponent.startsWith("+")) exponent = "+" + exponent;
        return scientific.substring(0, e) + "e" + exponent;
    }

    private static String quote(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (ch < 0x20) {
                        String hex = Integer.toHexString(ch);
                        out.append("\\u");
                        for (int pad = hex.length(); pad < 4; pad++) out.append('0');
                        out.append(hex);
                    } else out.append(ch);
            }
        }
        return out.append('"').toString();
    }
}
