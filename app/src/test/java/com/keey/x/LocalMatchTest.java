package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

public class LocalMatchTest {
    static JSONObject team(String club, int ca) throws Exception {
        JSONArray xi = new JSONArray(), bench = new JSONArray();
        String[] g = {"GK","DF","DF","DF","DF","MF","MF","MF","FW","FW","FW"};
        for (int i = 0; i < 11; i++) xi.put(new JSONObject().put("k", "c" + i).put("g", g[i]).put("ca", ca).put("n", club + " " + i));
        for (int i = 20; i < 32; i++) bench.put(new JSONObject().put("k", "c" + i).put("g", "MF").put("ca", ca).put("n", "Cadangan " + i));
        return new JSONObject().put("v", LocalMatch.VERSION).put("model", MatchEngine.MODEL).put("club", club).put("clubId", 1).put("xi", xi).put("bench", bench);
    }

    @Test public void twoPhonesAgree() throws Exception {
        final LocalMatch.Outcome[] got = new LocalMatch.Outcome[2];
        final String[] err = new String[1];
        final CountDownLatch done = new CountDownLatch(2);
        LocalMatch.Listener[] ls = new LocalMatch.Listener[2];
        for (int i = 0; i < 2; i++) {
            final int k = i;
            ls[i] = new LocalMatch.Listener() {
                public void status(String m) { }
                public void done(LocalMatch.Outcome o) { got[k] = o; done.countDown(); }
                public void failed(String m) { err[0] = m; done.countDown(); }
            };
        }
        LocalMatch host = new LocalMatch(), guest = new LocalMatch();
        host.host(team("Tuan", 170), ls[0]);
        Thread.sleep(400);
        guest.join("127.0.0.1", team("Tamu", 140), ls[1]);
        assertTrue(done.await(15, TimeUnit.SECONDS));
        assertNull(err[0], err[0]);
        assertTrue(got[0].verified && got[1].verified);
        assertTrue(got[0].iAmHome);
        assertFalse(got[1].iAmHome);
        assertEquals(got[0].result.home, got[1].result.home);
        assertEquals(got[0].result.away, got[1].result.away);
        assertEquals("Tuan", got[1].home.optString("club"));
        host.cancel(); guest.cancel();
    }

    static JSONObject withTactics(JSONObject team, String f, String st, boolean subs) throws Exception {
        JSONArray sa = new JSONArray();
        if (subs) {
            sa.put(new JSONObject().put("m", 60).put("out", "c6").put("in", new JSONObject().put("k", "c20").put("g", "FW").put("ca", 999).put("n", "Cadangan Palsu")));
            sa.put(new JSONObject().put("m", 70).put("out", "c99").put("in", new JSONObject().put("k", "c21").put("g", "MF").put("ca", 140).put("n", "Salah")));
        }
        return team.put("t", new JSONObject().put("f", f).put("s", st).put("c", 60).put("fit", 1.03).put("subs", sa));
    }

    @Test public void tacticsAndSubsAreSyncedAndSanitised() throws Exception {
        final LocalMatch.Outcome[] got = new LocalMatch.Outcome[2];
        final CountDownLatch done = new CountDownLatch(2);
        LocalMatch.Listener[] ls = new LocalMatch.Listener[2];
        for (int i = 0; i < 2; i++) {
            final int k = i;
            ls[i] = new LocalMatch.Listener() {
                public void status(String m) { }
                public void done(LocalMatch.Outcome o) { got[k] = o; done.countDown(); }
                public void failed(String m) { done.countDown(); }
            };
        }
        LocalMatch host = new LocalMatch(), guest = new LocalMatch();
        host.host(withTactics(team("Tuan", 170), "4-3-3", "Menyerang", true), ls[0]);
        Thread.sleep(400);
        guest.join("127.0.0.1", withTactics(team("Tamu", 140), "5-3-2", "Bertahan", false), ls[1]);
        assertTrue(done.await(15, TimeUnit.SECONDS));
        assertTrue(got[0].verified && got[1].verified);
        assertEquals(got[0].result.home, got[1].result.home);
        assertEquals("Menyerang", got[1].homeT.style);
        assertEquals(0.0, got[1].homeT.coach, 0.0); // bonus manajer Offline tidak diterima di Tanding Lokal
        assertEquals(170.0, got[1].homeT.subs.get(0).in.ca, 0.0); // CA diambil dari bangku, bukan paket taktik
        assertEquals("MF", got[1].homeT.subs.get(0).in.group); // posisi diambil dari bangku
        assertEquals("5-3-2", got[0].awayT.formation);
        assertEquals(1, got[0].homeT.subs.size()); // pergantian dengan pemain keluar tak dikenal dibuang
        assertEquals("Cadangan 20", got[1].name("h:c20"));
        host.cancel(); guest.cancel();
    }

    @Test public void malformedOrDuplicateRosterPayloadIsRejected() throws Exception {
        JSONObject duplicate = team("Curang", 150);
        duplicate.getJSONArray("xi").put(new JSONObject().put("k", "c0").put("g", "FW").put("ca", 150).put("n", "Duplikat"));
        try {
            LocalMatch.validateTeamPayload(duplicate);
            fail("ID pemain duplikat harus ditolak");
        } catch (IllegalArgumentException expected) { }

        JSONObject invalid = team("Curang", 150);
        invalid.getJSONArray("bench").getJSONObject(0).put("ca", 9999);
        try {
            LocalMatch.validateTeamPayload(invalid);
            fail("CA di luar batas harus ditolak");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void rosterValidationRequiresAtLeastSevenStarters() throws Exception {
        JSONObject invalid = team("Kurang", 150);
        invalid.put("xi", new JSONArray().put(invalid.getJSONArray("xi").getJSONObject(0)));
        try {
            LocalMatch.validateTeamPayload(invalid);
            fail("Skuad kurang dari tujuh pemain harus ditolak");
        } catch (IllegalArgumentException expected) { }
    }

    @Test public void tacticsChangeExpectedGoals() throws Exception {
        JSONObject y = team("B", 150).put("nonce", 9L);
        MatchEngine.Result neutral = LocalMatch.resolve(team("A", 150).put("nonce", 5L), y, true).result;
        MatchEngine.Result atk = LocalMatch.resolve(withTactics(team("A", 150), "3-5-2", "Menyerang", false).put("nonce", 5L), y, true).result;
        assertTrue(atk.homeXg > neutral.homeXg);
    }
}
