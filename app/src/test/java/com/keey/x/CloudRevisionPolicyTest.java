package com.keey.x;

import org.junit.Test;
import static org.junit.Assert.*;

public class CloudRevisionPolicyTest {
    @Test public void firstUploadAllowedOnlyForEmptyCloudSlot() {
        assertEquals(CloudRevisionPolicy.Decision.ALLOW_UPLOAD, CloudRevisionPolicy.evaluate(-1, 0));
        assertEquals(CloudRevisionPolicy.Decision.REQUIRE_CONFLICT_REVIEW, CloudRevisionPolicy.evaluate(-1, 1));
    }
    @Test public void subsequentUploadRequiresExactLastObservedRevision() {
        assertEquals(CloudRevisionPolicy.Decision.ALLOW_UPLOAD, CloudRevisionPolicy.evaluate(8, 8));
        assertEquals(CloudRevisionPolicy.Decision.REQUIRE_CONFLICT_REVIEW, CloudRevisionPolicy.evaluate(8, 9));
        assertEquals(CloudRevisionPolicy.Decision.REQUIRE_CONFLICT_REVIEW, CloudRevisionPolicy.evaluate(8, 7));
    }
    @Test public void invalidRevisionNeverAllowsUpload() {
        assertEquals(CloudRevisionPolicy.Decision.REQUIRE_CONFLICT_REVIEW, CloudRevisionPolicy.evaluate(-2, 0));
        assertEquals(CloudRevisionPolicy.Decision.REQUIRE_CONFLICT_REVIEW, CloudRevisionPolicy.evaluate(0, -1));
    }
}
