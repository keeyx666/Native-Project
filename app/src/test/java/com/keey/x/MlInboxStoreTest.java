package com.keey.x;

import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.Collections;
import org.json.JSONObject;
import org.junit.Test;

public class MlInboxStoreTest {
    @Test public void persistsAndResolvesAlertsWithoutLosingHistory() throws Exception {
        MlInbox.Item item=new MlInbox.Item(MlInbox.WARN,"Kontrak hampir habis","Pemain A.","Kontrak","Buka Kontrak");
        JSONObject first=MlInboxStore.sync(null,Collections.singletonList(item),100L);
        assertEquals(1,MlInboxStore.unreadCount(first));
        String id=MlInboxStore.records(first).get(0).id;
        JSONObject resolved=MlInboxStore.sync(first,Collections.emptyList(),200L);
        assertEquals(0,MlInboxStore.unreadCount(resolved));
        assertFalse(MlInboxStore.records(resolved).get(0).active);
        JSONObject reopened=MlInboxStore.sync(resolved,Collections.singletonList(item),300L);
        assertEquals(id,MlInboxStore.records(reopened).get(0).id);
        assertEquals(1,MlInboxStore.unreadCount(reopened));
    }

    @Test public void readStateAndHistoryLimitAreEnforced() throws Exception {
        MlInbox.Item item=new MlInbox.Item(MlInbox.INFO,"Tawaran","Menunggu.","Transfer","Buka");
        JSONObject root=MlInboxStore.sync(null,Collections.singletonList(item),10L);
        String id=MlInboxStore.records(root).get(0).id;
        root=MlInboxStore.markRead(root,id);
        assertEquals(0,MlInboxStore.unreadCount(root));
        for(int i=0;i<120;i++) {
            MlInbox.Item next=new MlInbox.Item(MlInbox.INFO,"Pesan "+i,"Detail "+i,"Berita","Buka");
            root=MlInboxStore.sync(root,Collections.singletonList(next),20L+i);
        }
        assertTrue(MlInboxStore.records(root).size()<=MlInboxStore.MAX_RECORDS);
    }
}
