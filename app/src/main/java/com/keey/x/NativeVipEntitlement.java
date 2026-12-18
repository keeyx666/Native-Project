package com.keey.x;

/** Fail-closed server-verified VIP entitlement. */
public final class NativeVipEntitlement implements NativeVipAccessPolicy.EntitlementSource {
    public interface Clock { long nowEpochSeconds(); }
    public interface SignatureVerifier {
        boolean verify(String accountId, boolean active, long expiresAtEpochSeconds, String signatureBase64);
    }
    public interface TierSignatureVerifier {
        boolean verify(String accountId, boolean active, String tier, long expiresAtEpochSeconds, String signatureBase64);
    }
    public static final class EntitlementResponse {
        public final String accountId, tier, signatureBase64, tierSignatureBase64;
        public final boolean active;
        public final long expiresAtEpochSeconds;
        public EntitlementResponse(String accountId, boolean active, long expiry, String signature) {
            this(accountId, active, null, expiry, signature, null);
        }
        public EntitlementResponse(String accountId, boolean active, String tier, long expiry, String legacySignature, String tierSignature) {
            this.accountId=accountId; this.active=active; this.tier=tier;
            this.expiresAtEpochSeconds=expiry; this.signatureBase64=legacySignature; this.tierSignatureBase64=tierSignature;
        }
    }
    private final String signedInAccountId;
    private final Clock clock;
    private final SignatureVerifier legacyVerifier;
    private final TierSignatureVerifier tierVerifier;
    private volatile boolean activeVerified;
    private volatile long verifiedExpiry;
    private volatile String verifiedTier;

    public NativeVipEntitlement(String accountId, Clock clock, SignatureVerifier verifier) {
        this(accountId,clock,verifier,null);
    }
    public NativeVipEntitlement(String accountId, Clock clock, TierSignatureVerifier verifier) {
        this(accountId,clock,null,verifier);
    }
    private NativeVipEntitlement(String accountId, Clock clock, SignatureVerifier legacy, TierSignatureVerifier tier) {
        if(isBlank(accountId)||clock==null||(legacy==null&&tier==null)) throw new IllegalArgumentException("Konfigurasi verifikasi VIP tidak lengkap");
        signedInAccountId=accountId; this.clock=clock; legacyVerifier=legacy; tierVerifier=tier;
    }
    public synchronized boolean acceptServerResponse(EntitlementResponse response) {
        clear();
        if(response==null||!signedInAccountId.equals(response.accountId)||response.expiresAtEpochSeconds<=clock.nowEpochSeconds()) return false;
        boolean valid=false;
        try {
            if(tierVerifier!=null) {
                if(isBlank(response.tierSignatureBase64)) return false;
                String tier=response.active?response.tier:"free";
                if(response.active&&!isValidTier(tier)) return false;
                valid=tierVerifier.verify(response.accountId,response.active,tier,response.expiresAtEpochSeconds,response.tierSignatureBase64);
            } else {
                if(isBlank(response.signatureBase64)) return false;
                valid=legacyVerifier.verify(response.accountId,response.active,response.expiresAtEpochSeconds,response.signatureBase64);
            }
        } catch(RuntimeException ignored) { return false; }
        if(!valid||!response.active) return false;
        activeVerified=true; verifiedExpiry=response.expiresAtEpochSeconds;
        verifiedTier=response.tier;
        return true;
    }
    @Override public boolean hasActiveVip() {
        if(!activeVerified) return false;
        if(clock.nowEpochSeconds()>=verifiedExpiry){clear();return false;}
        return true;
    }
    public String getVerifiedTier(){return hasActiveVip()?verifiedTier:null;}
    public synchronized void clear(){activeVerified=false;verifiedExpiry=0L;verifiedTier=null;}
    private static boolean isValidTier(String t){return "silver".equals(t)||"gold".equals(t)||"ultimate".equals(t);}
    private static boolean isBlank(String s){return s==null||s.trim().isEmpty();}
}
