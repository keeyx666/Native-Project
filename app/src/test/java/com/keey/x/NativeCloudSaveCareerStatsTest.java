package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;

import static org.junit.Assert.*;

/** End-to-end contract test: career statistics travel as part of an immutable .Xsave snapshot. */
public class NativeCloudSaveCareerStatsTest {
    private static byte[] xsave(int games, int goals, int assists) throws Exception {
        JSONObject player = new JSONObject().put("games", games).put("goal", goals)
                .put("assist", assists).put("_iml_years", 3);
        JSONObject gameplayers = new JSONObject()
                .put("cols", new JSONArray().put("id").put("serial").put("json"))
                .put("rows", new JSONArray().put(new JSONArray().put(99).put(1).put(player.toString())));
        JSONObject squads = new JSONObject()
                .put("cols", new JSONArray().put("json"))
                .put("rows", new JSONArray().put(new JSONArray().put("{}")));
        JSONObject source = new JSONObject().put("format", "73ml-save").put("schema", 6)
                .put("meta", new JSONObject())
                .put("tables", new JSONObject().put("gameplayers", gameplayers).put("squads", squads));
        SaveFileCodec.SaveDocument document = SaveFileCodec.read(
                new ByteArrayInputStream(source.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        SaveFileCodec.write(document, out);
        byte[] packed = out.toByteArray();
        SaveFileCodec.read(new ByteArrayInputStream(packed));
        return packed;
    }

    private static int[] careerTotals(byte[] packed) throws Exception {
        SaveFileCodec.SaveDocument document = SaveFileCodec.read(new ByteArrayInputStream(packed));
        JSONObject player = new NativeCareerRepository(document).player(0);
        return new int[] { player.getInt("games"), player.getInt("goal"), player.getInt("assist") };
    }

    private static final class Sessions implements NativeCloudSaveCoordinator.SessionFence {
        final NativeCloudSaveCoordinator.SessionSnapshot session =
                new NativeCloudSaveCoordinator.SessionSnapshot("career-account", 1, "fixed-test-token");
        @Override public NativeCloudSaveCoordinator.SessionSnapshot capture() { return session; }
        @Override public boolean isCurrent(NativeCloudSaveCoordinator.SessionSnapshot value) {
            return value != null && session.accountId.equals(value.accountId)
                    && session.generation == value.generation;
        }
        @Override public boolean commitIfCurrent(NativeCloudSaveCoordinator.SessionSnapshot value,
                NativeCloudSaveCoordinator.CommitAction action) throws Exception {
            if (!isCurrent(value)) return false;
            return action.run();
        }
    }

    private static final class Local implements NativeCloudSaveCoordinator.LocalSave {
        private long generation;
        private byte[] bytes;
        Local(byte[] bytes) { this.bytes = bytes.clone(); }
        @Override public synchronized long generation() { return generation; }
        @Override public synchronized byte[] snapshotXsave() { return bytes.clone(); }
        @Override public synchronized boolean installIfGeneration(long expected, byte[] incoming) throws Exception {
            if (generation != expected) return false;
            SaveFileCodec.read(new ByteArrayInputStream(incoming));
            SaveFileCodec.read(new ByteArrayInputStream(incoming));
            bytes = incoming.clone();
            generation++;
            return true;
        }
        synchronized byte[] copy() { return bytes.clone(); }
    }

    private static final class Cloud implements NativeCloudSaveCoordinator.CloudGateway {
        private long revision;
        private byte[] payload;
        private int commits;
        @Override public synchronized NativeCloudSaveApiClient.Download download(
                NativeCloudSaveCoordinator.SessionSnapshot session, String slot) throws Exception {
            if (payload == null) throw new IllegalStateException("cloud_save_not_found");
            SaveFileCodec.read(new ByteArrayInputStream(payload));
            return new NativeCloudSaveApiClient.Download(payload.clone(), revision, "0".repeat(64));
        }
        @Override public synchronized JSONObject upload(NativeCloudSaveCoordinator.SessionSnapshot session,
                String slot, long expectedRevision, byte[] gzipXsave) throws Exception {
            SaveFileCodec.read(new ByteArrayInputStream(gzipXsave));
            if (expectedRevision != revision)
                throw new NativeCloudSaveApiClient.CloudSaveApiException(409, "cloud_save_revision_conflict");
            payload = gzipXsave.clone();
            revision++;
            commits++;
            return new JSONObject().put("revision", revision);
        }
    }

    @Test public void concurrentCareerSnapshotsConflictWithoutMergingAndExplicitRestorePreservesTotals()
            throws Exception {
        byte[] deviceABytes = xsave(14, 9, 6);
        byte[] deviceBBytes = xsave(4, 2, 1);
        Sessions sessionsA = new Sessions();
        Sessions sessionsB = new Sessions();
        Local deviceALocal = new Local(deviceABytes);
        Local deviceBLocal = new Local(deviceBBytes);
        Cloud cloud = new Cloud();
        NativeCloudSaveCoordinator deviceA =
                new NativeCloudSaveCoordinator(sessionsA, deviceALocal, cloud);
        NativeCloudSaveCoordinator deviceB =
                new NativeCloudSaveCoordinator(sessionsB, deviceBLocal, cloud);

        NativeCloudSaveCoordinator.Result uploadA = deviceA.upload("career_main", 0);
        NativeCloudSaveCoordinator.Result uploadB = deviceB.upload("career_main", 0);

        assertEquals(NativeCloudSaveCoordinator.Status.UPLOADED, uploadA.status);
        assertEquals(1, uploadA.cloudRevision);
        assertEquals(NativeCloudSaveCoordinator.Status.CLOUD_REVISION_CONFLICT, uploadB.status);
        assertEquals(1, cloud.commits);
        assertArrayEquals(new int[] {4, 2, 1}, careerTotals(deviceBLocal.copy()));

        NativeCloudSaveCoordinator.Result restoreB = deviceB.download("career_main");
        assertEquals(NativeCloudSaveCoordinator.Status.DOWNLOADED, restoreB.status);
        assertEquals(1, restoreB.cloudRevision);
        assertArrayEquals(new int[] {14, 9, 6}, careerTotals(deviceBLocal.copy()));
        assertArrayEquals(new int[] {14, 9, 6}, careerTotals(cloud.payload));
    }
}
