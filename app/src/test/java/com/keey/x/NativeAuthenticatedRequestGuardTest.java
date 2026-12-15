package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeAuthenticatedRequestGuardTest {
    static final class Store implements NativeAccountTokenLifecycle.TokenStore, NativeAuthenticatedRequestGuard.SessionView {
        String account = "acct-1", access = "access-1", refresh = "refresh-1";
        long expiry = 500;
        public String accountId(){return account;} public String accessToken(){return access;}
        public String refreshToken(){return refresh;} public long accessExpiresAt(){return expiry;}
        public long expiresAtEpochSeconds(){return expiry;}
        public boolean replaceTokens(String a,String x,String r,long e){account=a;access=x;refresh=r;expiry=e;return true;}
        public void clear(){account=access=refresh=null;expiry=0;}
    }
    static final class Backend implements NativeAccountTokenLifecycle.Backend {
        public NativeAccountTokenLifecycle.TokenGrant refresh(String r){return new NativeAccountTokenLifecycle.TokenGrant("acct-1","fresh-access","fresh-refresh",900);}
        public boolean revoke(String a,String r){return true;}
    }
    @Test public void preparesBearerOnlyForHttpsAndValidSession(){
        Store s=new Store(); NativeAccountTokenLifecycle.Clock clock=()->100;
        NativeAccountTokenLifecycle life=new NativeAccountTokenLifecycle(s,new Backend(),()->{},clock);
        NativeAuthenticatedRequestGuard guard=new NativeAuthenticatedRequestGuard(life,s,clock);
        NativeAuthenticatedRequestGuard.RequestCredential c=guard.prepare("https://api.example.test/v1/me");
        assertNotNull(c); assertEquals("acct-1",c.accountId); assertEquals("Bearer access-1",c.authorizationHeader);
        assertNull(guard.prepare("http://api.example.test/v1/me"));
        assertNull(guard.prepare("https://user:pass@api.example.test/v1/me"));
    }
    @Test public void rejectsMissingSession(){
        Store s=new Store(); s.clear(); NativeAccountTokenLifecycle.Clock clock=()->100;
        NativeAccountTokenLifecycle life=new NativeAccountTokenLifecycle(s,new Backend(),()->{},clock);
        NativeAuthenticatedRequestGuard guard=new NativeAuthenticatedRequestGuard(life,s,clock);
        assertNull(guard.prepare("https://api.example.test/v1/me"));
    }
    @Test public void refreshesNearExpiryBeforeReturningCredential(){
        Store s=new Store(); s.expiry=120; NativeAccountTokenLifecycle.Clock clock=()->100;
        NativeAccountTokenLifecycle life=new NativeAccountTokenLifecycle(s,new Backend(),()->{},clock);
        NativeAuthenticatedRequestGuard guard=new NativeAuthenticatedRequestGuard(life,s,clock,60);
        NativeAuthenticatedRequestGuard.RequestCredential c=guard.prepare("https://api.example.test/v1/me");
        assertNotNull(c); assertEquals("fresh-access",s.access); assertEquals(900,c.expiresAtEpochSeconds);
    }
}
