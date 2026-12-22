package com.keey.x;

/**
 * Coordinates revisioned cloud sync without silently replacing a newer local career.
 *
 * Implementations of SessionFence must return an immutable session snapshot whose
 * generation changes on login, logout, token/account replacement, or session reset.
 * CloudGateway operations must bind their request credentials to that snapshot;
 * they must not look up a mutable "current token" after the operation starts.
 * LocalSave.installIfGeneration must validate and atomically replace the local
 * .Xsave only when the supplied generation is still current.
 *
 * Call all methods from a background executor. This class never merges save data.
 */
public final class NativeCloudSaveCoordinator {
    public interface SessionFence {
        SessionSnapshot capture();
        boolean isCurrent(SessionSnapshot snapshot);
        /** Holds the session-transition lock while action runs; returns false only if snapshot is stale. */
        boolean commitIfCurrent(SessionSnapshot snapshot, CommitAction action) throws Exception;
    }

    public interface CommitAction {
        boolean run() throws Exception;
    }

    public static final class SessionSnapshot {
        public final String accountId;
        public final long generation;
        public final String credential;
        public SessionSnapshot(String accountId, long generation, String credential) {
            if (blank(accountId) || generation < 0 || blank(credential))
                throw new IllegalArgumentException("Snapshot sesi cloud tidak valid");
            this.accountId = accountId;
            this.generation = generation;
            this.credential = credential;
        }
    }

    public interface LocalSave {
        /** Monotonically increasing generation; increment for every committed local mutation. */
        long generation();
        /** Returns a validated, immutable gzip .Xsave snapshot. */
        byte[] snapshotXsave();
        /** Must atomically install only if generation is unchanged; returns false otherwise. */
        boolean installIfGeneration(long expectedGeneration, byte[] gzipXsave) throws Exception;
    }

    public interface CloudGateway {
        /** Uses only the account and credential contained in the supplied immutable snapshot. */
        NativeCloudSaveApiClient.Download download(SessionSnapshot session, String slot) throws Exception;
        /** Uses only the account and credential contained in the supplied immutable snapshot. */
        org.json.JSONObject upload(SessionSnapshot session, String slot, long expectedRevision,
                                   byte[] gzipXsave) throws Exception;
    }

    /** Production gateway: pins the captured bearer token into a per-operation API client. */
    public static final class ApiClientGateway implements CloudGateway {
        private final String apiBaseUrl;
        public ApiClientGateway(String apiBaseUrl) {
            if (blank(apiBaseUrl)) throw new IllegalArgumentException("URL cloud API kosong");
            this.apiBaseUrl = apiBaseUrl;
        }
        private NativeCloudSaveApiClient client(SessionSnapshot session) {
            if (session == null) throw new IllegalArgumentException("Snapshot sesi kosong");
            final String capturedToken = session.credential;
            return new NativeCloudSaveApiClient(apiBaseUrl, () -> capturedToken);
        }
        @Override public NativeCloudSaveApiClient.Download download(SessionSnapshot session, String slot)
                throws Exception {
            return client(session).download(slot);
        }
        @Override public org.json.JSONObject upload(SessionSnapshot session, String slot,
                long expectedRevision, byte[] gzipXsave) throws Exception {
            return client(session).upload(slot, expectedRevision, gzipXsave);
        }
    }

    public enum Status {
        UPLOADED, DOWNLOADED, LOCAL_CHANGED, SESSION_CHANGED,
        CLOUD_REVISION_CONFLICT, FAILED
    }

    public static final class Result {
        public final Status status;
        public final long cloudRevision;
        public final String detail;
        private Result(Status status, long cloudRevision, String detail) {
            this.status = status;
            this.cloudRevision = cloudRevision;
            this.detail = detail;
        }
        static Result of(Status status, long revision, String detail) {
            return new Result(status, revision, detail);
        }
    }

    private final SessionFence sessions;
    private final LocalSave local;
    private final CloudGateway cloud;

    public NativeCloudSaveCoordinator(SessionFence sessions, LocalSave local, CloudGateway cloud) {
        if (sessions == null || local == null || cloud == null)
            throw new IllegalArgumentException("Komponen cloud sync belum lengkap");
        this.sessions = sessions;
        this.local = local;
        this.cloud = cloud;
    }

    /**
     * Uploads an immutable local snapshot against the caller's last observed cloud revision.
     * A concurrent local edit is never rolled back; caller receives LOCAL_CHANGED and can
     * schedule another upload against the returned revision after reviewing the state.
     */
    public Result upload(String slot, long expectedCloudRevision) {
        if (!validSlot(slot) || expectedCloudRevision < 0)
            return Result.of(Status.FAILED, -1, "invalid_upload_arguments");
        SessionSnapshot session = sessions.capture();
        if (session == null || !sessions.isCurrent(session))
            return Result.of(Status.SESSION_CHANGED, -1, "session_not_current");
        long localGeneration = local.generation();
        byte[] snapshot = local.snapshotXsave();
        if (snapshot == null || snapshot.length < 3)
            return Result.of(Status.FAILED, -1, "local_xsave_snapshot_missing");
        if (!sessions.isCurrent(session))
            return Result.of(Status.SESSION_CHANGED, -1, "session_changed_before_upload");
        if (local.generation() != localGeneration)
            return Result.of(Status.LOCAL_CHANGED, -1, "local_save_changed_before_upload");
        try {
            org.json.JSONObject response = cloud.upload(session, slot, expectedCloudRevision, snapshot);
            if (!sessions.isCurrent(session))
                return Result.of(Status.SESSION_CHANGED, -1, "session_changed_during_upload");
            long revision = response == null ? -1 : response.optLong("revision", -1);
            if (revision <= expectedCloudRevision)
                return Result.of(Status.FAILED, revision, "cloud_revision_not_advanced");
            if (local.generation() != localGeneration)
                return Result.of(Status.LOCAL_CHANGED, revision, "local_changed_during_upload");
            return Result.of(Status.UPLOADED, revision, null);
        } catch (NativeCloudSaveApiClient.CloudSaveApiException conflict) {
            if (conflict.httpStatus == 409)
                return Result.of(Status.CLOUD_REVISION_CONFLICT, -1, conflict.errorCode);
            return Result.of(Status.FAILED, -1, conflict.errorCode);
        } catch (Exception failure) {
            return Result.of(Status.FAILED, -1, failure.getClass().getSimpleName());
        }
    }

    /**
     * Downloads into memory, then rechecks account/session and local generation immediately
     * before the LocalSave implementation performs its atomic validated replacement.
     */
    public Result download(String slot) {
        if (!validSlot(slot)) return Result.of(Status.FAILED, -1, "invalid_slot");
        SessionSnapshot session = sessions.capture();
        if (session == null || !sessions.isCurrent(session))
            return Result.of(Status.SESSION_CHANGED, -1, "session_not_current");
        long localGeneration = local.generation();
        try {
            NativeCloudSaveApiClient.Download downloaded = cloud.download(session, slot);
            if (downloaded == null || downloaded.bytes == null || downloaded.revision < 1)
                return Result.of(Status.FAILED, -1, "invalid_cloud_download");
            final boolean[] installed = { false };
            final boolean[] localChanged = { false };
            boolean sameSession = sessions.commitIfCurrent(session, () -> {
                if (local.generation() != localGeneration) {
                    localChanged[0] = true;
                    return false;
                }
                installed[0] = local.installIfGeneration(localGeneration, downloaded.bytes);
                localChanged[0] = !installed[0];
                return installed[0];
            });
            if (!sameSession)
                return Result.of(Status.SESSION_CHANGED, downloaded.revision, "session_changed_before_local_commit");
            if (localChanged[0] || !installed[0])
                return Result.of(Status.LOCAL_CHANGED, downloaded.revision, "local_atomic_install_rejected");
            return Result.of(Status.DOWNLOADED, downloaded.revision, null);
        } catch (Exception failure) {
            return Result.of(Status.FAILED, -1, failure.getClass().getSimpleName());
        }
    }

    private static boolean validSlot(String slot) {
        return slot != null && slot.matches("[a-zA-Z0-9_-]{1,48}");
    }
    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
