package com.keey.x;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class NativeCloudSaveCoordinatorTest {
    private static final class Sessions implements NativeCloudSaveCoordinator.SessionFence {
        NativeCloudSaveCoordinator.SessionSnapshot current =
                new NativeCloudSaveCoordinator.SessionSnapshot("acct-a", 1, "credential-a");
        public synchronized NativeCloudSaveCoordinator.SessionSnapshot capture() { return current; }
        public synchronized boolean isCurrent(NativeCloudSaveCoordinator.SessionSnapshot s) {
            return s != null && current.accountId.equals(s.accountId)
                    && current.generation == s.generation;
        }
        public synchronized boolean commitIfCurrent(NativeCloudSaveCoordinator.SessionSnapshot s,
                NativeCloudSaveCoordinator.CommitAction action) throws Exception {
            if (!isCurrent(s)) return false;
            action.run();
            return true;
        }
        synchronized void switchAccount() {
            current = new NativeCloudSaveCoordinator.SessionSnapshot("acct-b", 2, "credential-b");
        }
    }

    private static final class Local implements NativeCloudSaveCoordinator.LocalSave {
        long generation = 4;
        byte[] bytes = new byte[] { 31, (byte) 139, 8, 0 };
        boolean installAllowed = true;
        int installs;
        public synchronized long generation() { return generation; }
        public synchronized byte[] snapshotXsave() { return bytes.clone(); }
        public synchronized boolean installIfGeneration(long expected, byte[] incoming) {
            if (generation != expected || !installAllowed) return false;
            bytes = incoming.clone(); generation++; installs++; return true;
        }
        synchronized void edit() { generation++; bytes = new byte[] { 31, (byte) 139, 8, 1 }; }
    }

    private static final class Cloud implements NativeCloudSaveCoordinator.CloudGateway {
        Runnable duringDownload;
        Runnable duringUpload;
        long uploadedExpected = -1;
        String lastAccount;
        public NativeCloudSaveApiClient.Download download(NativeCloudSaveCoordinator.SessionSnapshot s,
                String slot) {
            lastAccount = s.accountId;
            if (duringDownload != null) duringDownload.run();
            return new NativeCloudSaveApiClient.Download(new byte[] {31, (byte)139, 8, 9}, 7, "0".repeat(64));
        }
        public JSONObject upload(NativeCloudSaveCoordinator.SessionSnapshot s, String slot,
                long expected, byte[] bytes) {
            lastAccount = s.accountId; uploadedExpected = expected;
            if (duringUpload != null) duringUpload.run();
            return new JSONObject().put("revision", expected + 1);
        }
    }

    @Test public void successfulDownloadAtomicallyInstallsCloudRevision() {
        Sessions sessions = new Sessions(); Local local = new Local(); Cloud cloud = new Cloud();
        NativeCloudSaveCoordinator sync = new NativeCloudSaveCoordinator(sessions, local, cloud);
        NativeCloudSaveCoordinator.Result result = sync.download("career-1");
        assertEquals(NativeCloudSaveCoordinator.Status.DOWNLOADED, result.status);
        assertEquals(7, result.cloudRevision);
        assertEquals(1, local.installs);
        assertEquals(5, local.generation);
    }

    @Test public void localEditDuringDownloadPreventsCloudReplacement() {
        Sessions sessions = new Sessions(); Local local = new Local(); Cloud cloud = new Cloud();
        cloud.duringDownload = local::edit;
        NativeCloudSaveCoordinator sync = new NativeCloudSaveCoordinator(sessions, local, cloud);
        NativeCloudSaveCoordinator.Result result = sync.download("career-1");
        assertEquals(NativeCloudSaveCoordinator.Status.LOCAL_CHANGED, result.status);
        assertEquals(0, local.installs);
        assertArrayEquals(new byte[] {31, (byte)139, 8, 1}, local.bytes);
    }

    @Test public void accountSwitchDuringDownloadPreventsInstall() {
        Sessions sessions = new Sessions(); Local local = new Local(); Cloud cloud = new Cloud();
        cloud.duringDownload = sessions::switchAccount;
        NativeCloudSaveCoordinator sync = new NativeCloudSaveCoordinator(sessions, local, cloud);
        NativeCloudSaveCoordinator.Result result = sync.download("career-1");
        assertEquals(NativeCloudSaveCoordinator.Status.SESSION_CHANGED, result.status);
        assertEquals(0, local.installs);
        assertEquals("acct-a", cloud.lastAccount);
    }

    @Test public void localEditDuringUploadIsNotReportedAsFullySynced() {
        Sessions sessions = new Sessions(); Local local = new Local(); Cloud cloud = new Cloud();
        cloud.duringUpload = local::edit;
        NativeCloudSaveCoordinator sync = new NativeCloudSaveCoordinator(sessions, local, cloud);
        NativeCloudSaveCoordinator.Result result = sync.upload("career-1", 6);
        assertEquals(NativeCloudSaveCoordinator.Status.LOCAL_CHANGED, result.status);
        assertEquals(7, result.cloudRevision);
        assertEquals(6, cloud.uploadedExpected);
    }

    @Test public void uploadUsesCapturedAccountAndExpectedRevision() {
        Sessions sessions = new Sessions(); Local local = new Local(); Cloud cloud = new Cloud();
        NativeCloudSaveCoordinator sync = new NativeCloudSaveCoordinator(sessions, local, cloud);
        NativeCloudSaveCoordinator.Result result = sync.upload("career-1", 6);
        assertEquals(NativeCloudSaveCoordinator.Status.UPLOADED, result.status);
        assertEquals("acct-a", cloud.lastAccount);
        assertEquals(6, cloud.uploadedExpected);
    }
}
