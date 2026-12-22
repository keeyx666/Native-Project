package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class CloudUploadRecoveryPolicyTest {
    private static final String HASH = "a".repeat(64);
    @Test public void recognizesServerCommitAfterClientLostResponse() {
        assertEquals(CloudUploadRecoveryPolicy.Decision.COMMITTED,
                CloudUploadRecoveryPolicy.evaluate(4, HASH, 5, HASH));
    }
    @Test public void recognizesUploadThatNeverCommitted() {
        assertEquals(CloudUploadRecoveryPolicy.Decision.NOT_COMMITTED,
                CloudUploadRecoveryPolicy.evaluate(4, HASH, 4, "b".repeat(64)));
    }
    @Test public void refusesToGuessWhenAnotherRevisionWon() {
        assertEquals(CloudUploadRecoveryPolicy.Decision.CONFLICT,
                CloudUploadRecoveryPolicy.evaluate(4, HASH, 6, HASH));
        assertEquals(CloudUploadRecoveryPolicy.Decision.CONFLICT,
                CloudUploadRecoveryPolicy.evaluate(4, HASH, 5, "b".repeat(64)));
    }
    @Test public void invalidJournalDataFailsClosed() {
        assertEquals(CloudUploadRecoveryPolicy.Decision.CONFLICT,
                CloudUploadRecoveryPolicy.evaluate(-1, HASH, 0, HASH));
        assertEquals(CloudUploadRecoveryPolicy.Decision.CONFLICT,
                CloudUploadRecoveryPolicy.evaluate(4, "bad", 5, HASH));
    }
}
