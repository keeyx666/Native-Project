package com.keey.x;

import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;

/** Verifies both legacy and tier-aware server-issued VIP signatures. */
public final class NativeVipRsaSignatureVerifier implements NativeVipEntitlement.SignatureVerifier, NativeVipEntitlement.TierSignatureVerifier {
    private final PublicKey publicKey;
    public NativeVipRsaSignatureVerifier(String publicKeyBase64) {
        if(publicKeyBase64==null||publicKeyBase64.trim().isEmpty())throw new IllegalArgumentException("Kunci publik VIP belum dikonfigurasi");
        try {
            publicKey=KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64)));
            if(!(publicKey instanceof RSAPublicKey)||((RSAPublicKey)publicKey).getModulus().bitLength()<2048)throw new IllegalArgumentException("Kunci publik RSA minimal 2048-bit");
        } catch(Exception e){throw new IllegalArgumentException("Kunci publik VIP tidak valid",e);}
    }
    @Override public boolean verify(String accountId,boolean active,long expiry,String signatureBase64){
        return verifyPayload(canonicalPayload(accountId,active,expiry),signatureBase64);
    }
    @Override public boolean verify(String accountId,boolean active,String tier,long expiry,String signatureBase64){
        if(tier==null||(!"free".equals(tier)&&!"silver".equals(tier)&&!"gold".equals(tier)&&!"ultimate".equals(tier)))return false;
        return verifyPayload(canonicalTierPayload(accountId,active,tier,expiry),signatureBase64);
    }
    private boolean verifyPayload(byte[] payload,String signatureBase64){
        if(payload==null||signatureBase64==null||signatureBase64.trim().isEmpty())return false;
        try{Signature v=Signature.getInstance("SHA256withRSA");v.initVerify(publicKey);v.update(payload);return v.verify(Base64.getDecoder().decode(signatureBase64));}
        catch(Exception e){return false;}
    }
    static byte[] canonicalPayload(String accountId,boolean active,long expiry){
        if(accountId==null||accountId.trim().isEmpty()||expiry<=0)return null;
        return ("keeyx-vip-v1\n"+accountId+"\n"+(active?"true":"false")+"\n"+expiry).getBytes(StandardCharsets.UTF_8);
    }
    static byte[] canonicalTierPayload(String accountId,boolean active,String tier,long expiry){
        if(accountId==null||accountId.trim().isEmpty()||tier==null||expiry<=0)return null;
        return ("keeyx-vip-v2\n"+accountId+"\n"+(active?"true":"false")+"\n"+tier+"\n"+expiry).getBytes(StandardCharsets.UTF_8);
    }
}
