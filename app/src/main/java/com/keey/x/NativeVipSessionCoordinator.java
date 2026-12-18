package com.keey.x;

/** Binds VIP refresh to the currently authenticated account. */
public final class NativeVipSessionCoordinator {
    public interface SessionSource { String currentAccountId(); String currentAccessToken(); }
    public interface EntitlementFetcher { NativeVipEntitlement.EntitlementResponse fetch(String accessToken); }
    private final SessionSource session;
    private final EntitlementFetcher fetcher;
    private final NativeVipEntitlement.Clock clock;
    private final NativeVipEntitlement.SignatureVerifier legacyVerifier;
    private final NativeVipEntitlement.TierSignatureVerifier tierVerifier;
    private NativeVipEntitlement entitlement;
    private String boundAccountId;

    public NativeVipSessionCoordinator(SessionSource s,EntitlementFetcher f,NativeVipEntitlement.Clock c,NativeVipEntitlement.SignatureVerifier v){this(s,f,c,v,null);}
    public NativeVipSessionCoordinator(SessionSource s,EntitlementFetcher f,NativeVipEntitlement.Clock c,NativeVipEntitlement.TierSignatureVerifier v){this(s,f,c,null,v);}
    private NativeVipSessionCoordinator(SessionSource s,EntitlementFetcher f,NativeVipEntitlement.Clock c,NativeVipEntitlement.SignatureVerifier oldV,NativeVipEntitlement.TierSignatureVerifier newV){
        if(s==null||f==null||c==null||(oldV==null&&newV==null))throw new IllegalArgumentException("Komponen sesi VIP tidak lengkap");
        session=s;fetcher=f;clock=c;legacyVerifier=oldV;tierVerifier=newV;
    }
    public synchronized boolean refresh(){
        String accountId=session.currentAccountId(),token=session.currentAccessToken();clearInternal();
        if(blank(accountId)||blank(token))return false;
        NativeVipEntitlement candidate=tierVerifier!=null?new NativeVipEntitlement(accountId,clock,tierVerifier):new NativeVipEntitlement(accountId,clock,legacyVerifier);
        NativeVipEntitlement.EntitlementResponse response;
        try{response=fetcher.fetch(token);}catch(RuntimeException failure){return false;}
        if(!candidate.acceptServerResponse(response)||!accountId.equals(session.currentAccountId()))return false;
        entitlement=candidate;boundAccountId=accountId;return true;
    }
    public synchronized boolean hasActiveVip(){
        if(entitlement==null||blank(boundAccountId))return false;
        if(!boundAccountId.equals(session.currentAccountId())||!entitlement.hasActiveVip()){clearInternal();return false;}
        return true;
    }
    public synchronized String getVipTier(){return hasActiveVip()?entitlement.getVerifiedTier():null;}
    public synchronized void clear(){clearInternal();}
    private void clearInternal(){if(entitlement!=null)entitlement.clear();entitlement=null;boundAccountId=null;}
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
}
