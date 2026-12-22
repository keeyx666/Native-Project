package com.keey.x;

/** Fail-closed policy for deciding whether this device may advance a cloud slot revision. */
public final class CloudRevisionPolicy {
    public enum Decision { ALLOW_UPLOAD, REQUIRE_CONFLICT_REVIEW }
    private CloudRevisionPolicy() { }

    /**
     * knownRevision=-1 means this device has never accepted a cloud baseline.
     * A first upload is allowed only into an empty slot. Existing cloud data must
     * first be restored/reviewed; later uploads require an exact known revision.
     */
    public static Decision evaluate(long knownRevision, long currentCloudRevision) {
        if (knownRevision < -1 || currentCloudRevision < 0)
            return Decision.REQUIRE_CONFLICT_REVIEW;
        if (knownRevision == -1)
            return currentCloudRevision == 0 ? Decision.ALLOW_UPLOAD : Decision.REQUIRE_CONFLICT_REVIEW;
        return knownRevision == currentCloudRevision
                ? Decision.ALLOW_UPLOAD : Decision.REQUIRE_CONFLICT_REVIEW;
    }
}
