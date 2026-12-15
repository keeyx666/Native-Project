package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeGuardedVipEntitlementFetcherTest {
    static final class Store implements NativeAccountTokenLifecycle.TokenStore, NativeAuthenticatedRequestGuard.SessionView {
        String account="acct-1", access="current-token", refresh="refresh-1"; long expiry=900;
        public String accountId(){return account;} public String accessToken(){return access;}
        public String refreshToken(){return refresh;} public long accessExpiresAt(){return expiry;}
        public long expiresAtEpochSeconds(){return expiry;}
        public boolean replaceTokens(String a,String x,String r,long e){account=a;access=x;refresh=r;expiry=e;return true;}
        public void clear(){account=access=refresh=null;expiry=0;}
    }
    @Test public void usesGuardSessionTokenAndIgnoresCallerToken() {
        Store store=new Store(); NativeAccountTokenLifecycle.Clock clock=()->100;
        NativeAccountTokenLifecycle life=new NativeAccountTokenLifecycle(store,new NativeAccountTokenLifecycle.Backend(){
            public NativeAccountTokenLifecycle.TokenGrant refresh(String r){return null;}
            public boolean revoke(String a,String r){return true;}
        },()->{},clock);
        NativeAuthenticatedRequestGuard guard=new NativeAuthenticatedRequestGuard(life,store,clock);
        final String[] seen={null};
        NativeGuardedVipEntitlementFetcher fetcher=new NativeGuardedVipEntitlementFetcher(
                "https://api.example.test/v1/me/entitlement",guard,token->{seen[0]=token;return null;});
        fetcher.fetch("attacker-supplied-token");
        assertEquals("current-token",seen[0]);
    }
    @Test public void doesNotCallEndpointWithoutSession() {
        Store store=new Store(); store.clear(); NativeAccountTokenLifecycle.Clock clock=()->100;
        NativeAccountTokenLifecycle life=new NativeAccountTokenLifecycle(store,new NativeAccountTokenLifecycle.Backend(){
            public NativeAccountTokenLifecycle.TokenGrant refresh(String r){return null;}
            public boolean revoke(String a,String r){return true;}
        },()->{},clock);
        NativeAuthenticatedRequestGuard guard=new NativeAuthenticatedRequestGuard(life,store,clock);
        final boolean[] called={false};
        NativeGuardedVipEntitlementFetcher fetcher=new NativeGuardedVipEntitlementFetcher(
                "https://api.example.test/v1/me/entitlement",guard,token->{called[0]=true;return null;});
        assertNull(fetcher.fetch("any")); assertFalse(called[0]);
    }
}
