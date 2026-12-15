package com.keey.x;

/** Bridge for a real Google Identity SDK integration. No token is fabricated or cached here. */
public final class NativeGoogleIdentityTokenProvider implements NativeAccountAuthCoordinator.IdentityTokenProvider {
    public interface GoogleSdkTokenSource {
        /** Return a fresh ID token obtained from the signed-in Google account via Google Identity. */
        String requestFreshIdToken() throws Exception;
    }
    private final GoogleSdkTokenSource source;
    public NativeGoogleIdentityTokenProvider(GoogleSdkTokenSource source) {
        if(source==null) throw new IllegalArgumentException("Google Identity SDK source belum dipasang");
        this.source=source;
    }
    @Override public String acquireIdToken() throws Exception {
        String token=source.requestFreshIdToken();
        if(token==null||token.trim().isEmpty()||token.length()>16384||token.indexOf('\r')>=0||token.indexOf('\n')>=0)
            throw new IllegalStateException("Google ID token tidak valid");
        return token;
    }
}
