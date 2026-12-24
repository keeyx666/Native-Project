package com.keey.x;

/** Coordinates short-lived access-token refresh and server-side logout. Call on a background executor. */
public final class NativeAccountTokenLifecycle {
    public interface TokenStore {
        String accountId();
        String accessToken();
        String refreshToken();
        long accessExpiresAt();
        boolean replaceTokens(String accountId, String accessToken, String refreshToken, long expiresAt);
        void clear();
    }
    public interface Backend {
        TokenGrant refresh(String refreshToken) throws Exception;
        boolean revoke(String accessToken, String refreshToken) throws Exception;
        default boolean revokeAll(String accessToken) throws Exception { return false; }
    }
    public interface VipInvalidator { void clear(); }
    public interface Clock { long nowEpochSeconds(); }
    /** Backend-confirmed invalid/revoked refresh credential; unlike network errors this clears auth. */
    public static final class InvalidSessionException extends Exception {
        public InvalidSessionException(String message) { super(message); }
    }
    public static final class TokenGrant {
        public final String accountId, accessToken, refreshToken;
        public final long expiresAt;
        public TokenGrant(String accountId, String accessToken, String refreshToken, long expiresAt) {
            this.accountId=accountId; this.accessToken=accessToken; this.refreshToken=refreshToken; this.expiresAt=expiresAt;
        }
    }
    // Shared across runtime instances because VIP and cloud sync can both refresh the same rotating token.
    private static final Object SESSION_OPERATION_LOCK = new Object();
    private final TokenStore store; private final Backend backend; private final VipInvalidator vip; private final Clock clock;
    public NativeAccountTokenLifecycle(TokenStore store, Backend backend, VipInvalidator vip, Clock clock) {
        if(store==null||backend==null||vip==null||clock==null) throw new IllegalArgumentException("Komponen token belum lengkap");
        this.store=store; this.backend=backend; this.vip=vip; this.clock=clock;
    }
    /** Refreshes only when expiry is within the requested safety window; failure clears local auth and VIP. */
    public boolean refreshIfNeeded(long safetyWindowSeconds) {
        synchronized (SESSION_OPERATION_LOCK) {
            if(safetyWindowSeconds<0 || safetyWindowSeconds>3600) throw new IllegalArgumentException("Jendela refresh tidak valid");
            String account=store.accountId(), access=store.accessToken(), refresh=store.refreshToken();
            if(blank(account)||blank(refresh)){ invalidate(); return false; }
            if(!blank(access) && store.accessExpiresAt()>clock.nowEpochSeconds()+safetyWindowSeconds) return true;
            try {
                TokenGrant grant=backend.refresh(refresh);
                if(!valid(grant)||!account.equals(grant.accountId)||grant.expiresAt<=clock.nowEpochSeconds()
                        || !store.replaceTokens(account,grant.accessToken,grant.refreshToken,grant.expiresAt)) {
                    invalidate(); return false;
                }
                return true;
            } catch(InvalidSessionException rejected) { invalidate(); return false; }
              catch(Exception temporaryFailure) {
                  // Network/server interruptions must not erase the user's local refresh token.
                  return false;
              }
        }
    }
    /** Attempts server revocation, then always clears local tokens and cached VIP. */
    public boolean logoutFromServer() {
        synchronized (SESSION_OPERATION_LOCK) {
            String access=store.accessToken(), refresh=store.refreshToken(); boolean revoked=false;
            try { if(!blank(access)||!blank(refresh)) revoked=backend.revoke(access,refresh); }
            catch(Exception ignored) { revoked=false; }
            invalidate(); return revoked;
        }
    }

    /** Revokes every active session for this account, then always clears this device locally. */
    public boolean logoutAllFromServer() {
        synchronized (SESSION_OPERATION_LOCK) {
            boolean revoked = false;
            try {
                if (refreshIfNeeded(60L)) {
                    String access = store.accessToken();
                    if (!blank(access)) revoked = backend.revokeAll(access);
                }
            } catch (Exception ignored) {
                revoked = false;
            }
            invalidate();
            return revoked;
        }
    }
    private void invalidate(){ store.clear(); vip.clear(); }
    private static boolean valid(TokenGrant g){ return g!=null&&!blank(g.accountId)&&!blank(g.accessToken)&&!blank(g.refreshToken)
            &&g.accountId.length()<=256&&g.accessToken.length()<=8192&&g.refreshToken.length()<=8192
            &&!lineBreak(g.accountId)&&!lineBreak(g.accessToken)&&!lineBreak(g.refreshToken)&&g.expiresAt>0; }
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
    private static boolean lineBreak(String s){return s.indexOf('\r')>=0||s.indexOf('\n')>=0;}
}
