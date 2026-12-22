package com.keey.x;

/** Resolves an upload whose server commit may have succeeded before the client lost its response. */
public final class CloudUploadRecoveryPolicy {
    public enum Decision { COMMITTED, NOT_COMMITTED, CONFLICT }
    private CloudUploadRecoveryPolicy() { }

    public static Decision evaluate(long baseRevision, String pendingSha256,
                                    long currentRevision, String currentSha256) {
        if (baseRevision < 0 || currentRevision < 0 || !validDigest(pendingSha256))
            return Decision.CONFLICT;
        if (currentRevision == baseRevision) return Decision.NOT_COMMITTED;
        if (currentRevision == baseRevision + 1
                && pendingSha256.equals(currentSha256)) return Decision.COMMITTED;
        return Decision.CONFLICT;
    }

    private static boolean validDigest(String digest) {
        return digest != null && digest.matches("[0-9a-f]{64}");
    }
}
