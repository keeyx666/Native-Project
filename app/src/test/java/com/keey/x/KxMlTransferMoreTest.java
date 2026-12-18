package com.keey.x;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;

public class KxMlTransferMoreTest {
    @Test public void bidStatesAndReasonsAreLabelledInIndonesian() {
        assertEquals("Diterima", KxMlTransferMore.stateLabel("accepted"));
        assertEquals("Ditolak", KxMlTransferMore.stateLabel("rejected"));
        assertEquals("Gagal", KxMlTransferMore.stateLabel("failed"));
        assertEquals("Batal", KxMlTransferMore.stateLabel("collapsed"));
        assertEquals("Menunggu", KxMlTransferMore.stateLabel(""));
        assertEquals("tidak dijual", KxMlTransferMore.reasonLabel("nfs"));
        assertEquals("skuad penuh", KxMlTransferMore.reasonLabel("roster-full"));
        assertEquals("pemain memilih klub lain", KxMlTransferMore.reasonLabel("competition-lost"));
        assertEquals("", KxMlTransferMore.reasonLabel(null));
    }

    @Test public void coreRoleIsShownAsStarter() {
        assertEquals("Inti", GameLabels.roleLabel(KxMlTransferMore.roleKey("core")));
        assertEquals("Rotasi", GameLabels.roleLabel(KxMlTransferMore.roleKey("rotation")));
    }

    @Test public void positionGroupsMatchMarketFilters() {
        assertEquals("GK", KxMlTransferMore.posGroup("GK"));
        assertEquals("Belakang", KxMlTransferMore.posGroup("LB"));
        assertEquals("Tengah", KxMlTransferMore.posGroup("AMF"));
        assertEquals("Depan", KxMlTransferMore.posGroup("CF"));
    }

    @Test public void potentialAddsHalfOfPaMinusCaCappedAt99() throws Exception {
        JSONObject o = new JSONObject().put("overall", 90).put("ca", 190).put("pa", 200);
        assertEquals(95, KxMlTransferMore.potentialOvr(o));
        assertEquals(99, KxMlTransferMore.potentialOvr(new JSONObject().put("overall", 98).put("ca", 150).put("pa", 200)));
        assertEquals(80, KxMlTransferMore.potentialOvr(new JSONObject().put("overall", 80)));
    }
}
