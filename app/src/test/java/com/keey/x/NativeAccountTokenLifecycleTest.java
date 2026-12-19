package com.keey.x;

import org.junit.Test; import static org.junit.Assert.*;

public class NativeAccountTokenLifecycleTest {
    static class Store implements NativeAccountTokenLifecycle.TokenStore {
        String account="acct-1",access="old-access",refresh="old-refresh"; long expiry=100;
        public String accountId(){return account;} public String accessToken(){return access;} public String refreshToken(){return refresh;}
        public long accessExpiresAt(){return expiry;} public boolean replaceTokens(String a,String x,String r,long e){account=a;access=x;refresh=r;expiry=e;return true;}
        public void clear(){account=access=refresh=null;expiry=0;}
    }
    @Test public void rotatesTokensWhenNearExpiry(){Store s=new Store(); final boolean[] vip={false};
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,new Backend(true),()->vip[0]=true,()->95);
        assertTrue(l.refreshIfNeeded(10));assertEquals("new-access",s.access);assertEquals("new-refresh",s.refresh);assertFalse(vip[0]);}
    @Test public void refreshesWhenAccessTokenAlreadyExpiredButRefreshTokenRemains(){Store s=new Store();s.expiry=90;s.access=null;final boolean[] vip={false};
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,new Backend(true),()->vip[0]=true,()->95);
        assertTrue(l.refreshIfNeeded(10));assertEquals("new-access",s.access);assertEquals("new-refresh",s.refresh);assertFalse(vip[0]);}
    @Test public void rejectsDifferentAccountAndClearsSession(){Store s=new Store();final boolean[] vip={false};
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,new Backend(false),()->vip[0]=true,()->95);
        assertFalse(l.refreshIfNeeded(10));assertNull(s.access);assertTrue(vip[0]);}
    @Test public void logoutAlwaysClearsEvenIfServerFails(){Store s=new Store();final boolean[] vip={false};
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,new Backend(false),()->vip[0]=true,()->95);
        assertFalse(l.logoutFromServer());assertNull(s.refresh);assertTrue(vip[0]);}
    static class Backend implements NativeAccountTokenLifecycle.Backend { final boolean ok; Backend(boolean o){ok=o;}
        public NativeAccountTokenLifecycle.TokenGrant refresh(String r){return ok?new NativeAccountTokenLifecycle.TokenGrant("acct-1","new-access","new-refresh",500):new NativeAccountTokenLifecycle.TokenGrant("other","bad","bad",500);}
        public boolean revoke(String a,String r){return ok;}}
}
