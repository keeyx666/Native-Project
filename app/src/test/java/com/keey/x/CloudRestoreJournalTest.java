package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class CloudRestoreJournalTest {
    @Test public void restoreJournalIsBoundToItsOriginalAccount() {
        CloudRestoreJournal.Pending pending =
                new CloudRestoreJournal.Pending("account-A", 7L, "{\"format\":\"keeyx-career-save\"}");
        assertTrue(CloudRestoreJournal.belongsToAccount(pending, "account-A"));
        assertFalse(CloudRestoreJournal.belongsToAccount(pending, "account-B"));
        assertFalse(CloudRestoreJournal.belongsToAccount(pending, null));
        assertFalse(CloudRestoreJournal.belongsToAccount(null, "account-A"));
    }
}
