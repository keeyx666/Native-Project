package com.keey.x;

import org.junit.Test; import static org.junit.Assert.*;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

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
    @Test public void temporaryRefreshFailurePreservesEncryptedSession() {
        Store s=new Store(); final boolean[] vip={false};
        NativeAccountTokenLifecycle.Backend backend=new Backend(true) {
            @Override public NativeAccountTokenLifecycle.TokenGrant refresh(String token) throws Exception {
                throw new IOException("offline");
            }
        };
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,backend,()->vip[0]=true,()->95);
        assertFalse(l.refreshIfNeeded(10));
        assertEquals("acct-1",s.account); assertEquals("old-access",s.access);
        assertEquals("old-refresh",s.refresh); assertFalse(vip[0]);
    }
    @Test public void serverRejectedRefreshInvalidatesSession() {
        Store s=new Store(); final boolean[] vip={false};
        NativeAccountTokenLifecycle.Backend backend=new Backend(true) {
            @Override public NativeAccountTokenLifecycle.TokenGrant refresh(String token)
                    throws NativeAccountTokenLifecycle.InvalidSessionException {
                throw new NativeAccountTokenLifecycle.InvalidSessionException("revoked");
            }
        };
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,backend,()->vip[0]=true,()->95);
        assertFalse(l.refreshIfNeeded(10));
        assertNull(s.account); assertNull(s.access); assertNull(s.refresh); assertTrue(vip[0]);
    }
    @Test public void concurrentRuntimeInstancesRotateSharedTokenOnlyOnce() throws Exception {
        Store s=new Store(); AtomicInteger calls=new AtomicInteger();
        NativeAccountTokenLifecycle.Backend backend=new Backend(true) {
            @Override public NativeAccountTokenLifecycle.TokenGrant refresh(String token) throws Exception {
                calls.incrementAndGet();
                Thread.sleep(40L);
                return new NativeAccountTokenLifecycle.TokenGrant("acct-1","rotated-access","rotated-refresh",500);
            }
        };
        NativeAccountTokenLifecycle one=new NativeAccountTokenLifecycle(s,backend,()->{},()->95);
        NativeAccountTokenLifecycle two=new NativeAccountTokenLifecycle(s,backend,()->{},()->95);
        ExecutorService pool=Executors.newFixedThreadPool(2);
        CountDownLatch ready=new CountDownLatch(2), start=new CountDownLatch(1);
        try {
            Future<Boolean> a=pool.submit(() -> { ready.countDown(); start.await(); return one.refreshIfNeeded(10); });
            Future<Boolean> b=pool.submit(() -> { ready.countDown(); start.await(); return two.refreshIfNeeded(10); });
            ready.await(); start.countDown();
            assertTrue(a.get()); assertTrue(b.get());
            assertEquals(1,calls.get());
            assertEquals("rotated-access",s.access);
        } finally { pool.shutdownNow(); }
    }
    @Test public void temporaryRefreshFailurePreservesEncryptedSession(){Store s=new Store();final boolean[] vip={false};
        NativeAccountTokenLifecycle.Backend backend=new Backend(true){@Override public NativeAccountTokenLifecycle.TokenGrant refresh(String token)throws Exception{throw new java.io.IOException("offline");}};
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,backend,()->vip[0]=true,()->95);
        assertFalse(l.refreshIfNeeded(10));assertEquals("acct-1",s.account);assertEquals("old-refresh",s.refresh);assertFalse(vip[0]);}
    @Test public void serverRejectedRefreshInvalidatesSession(){Store s=new Store();final boolean[] vip={false};
        NativeAccountTokenLifecycle.Backend backend=new Backend(true){@Override public NativeAccountTokenLifecycle.TokenGrant refresh(String token)throws NativeAccountTokenLifecycle.InvalidSessionException{throw new NativeAccountTokenLifecycle.InvalidSessionException("revoked");}};
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,backend,()->vip[0]=true,()->95);
        assertFalse(l.refreshIfNeeded(10));assertNull(s.account);assertTrue(vip[0]);}
    @Test public void logoutAlwaysClearsEvenIfServerFails(){Store s=new Store();final boolean[] vip={false};
        NativeAccountTokenLifecycle l=new NativeAccountTokenLifecycle(s,new Backend(false),()->vip[0]=true,()->95);
        assertFalse(l.logoutFromServer());assertNull(s.refresh);assertTrue(vip[0]);}
    static class Backend implements NativeAccountTokenLifecycle.Backend { final boolean ok; Backend(boolean o){ok=o;}
        public NativeAccountTokenLifecycle.TokenGrant refresh(String r) throws Exception {return ok?new NativeAccountTokenLifecycle.TokenGrant("acct-1","new-access","new-refresh",500):new NativeAccountTokenLifecycle.TokenGrant("other","bad","bad",500);}
        public boolean revoke(String a,String r){return ok;}}
}
