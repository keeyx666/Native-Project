package com.keey.x;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class AutosaveFileTransactionTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private final AutosaveFileTransaction.Validator validText = file -> {
        if (file == null || !file.isFile()) return false;
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
                    .startsWith("VALID:");
        } catch (IOException failure) {
            return false;
        }
    };

    private File file(String name, String value) throws IOException {
        File result = new File(folder.getRoot(), name);
        Files.write(result.toPath(), value.getBytes(StandardCharsets.UTF_8));
        return result;
    }

    private AutosaveFileTransaction.FileOps realOps() {
        return new AutosaveFileTransaction.FileOps() {
            @Override public void move(File from, File to) throws IOException {
                Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            @Override public void delete(File file) {
                if (file != null) {
                    try { Files.deleteIfExists(file.toPath()); }
                    catch (IOException ignored) { }
                }
            }
        };
    }

    @Test public void validTargetRotatesIntoBackupBeforeNewTargetInstall() throws Exception {
        File target = file("session.Xsave", "VALID:old");
        File temp = file("session.tmp", "VALID:new");
        File previous = file("session.previous", "VALID:older");
        File invalid = new File(folder.getRoot(), "session.invalid");

        AutosaveFileTransaction.install(target, temp, previous, invalid, validText, realOps());

        assertTrue(validText.isValid(target));
        assertEquals("VALID:new", read(target));
        assertFalse(previous.exists());
        assertFalse(invalid.exists());
    }

    @Test public void corruptTargetNeverOverwritesValidPreviousWhenInstallFails() throws Exception {
        File target = file("session.Xsave", "CORRUPT:target");
        File temp = file("session.tmp", "VALID:new");
        File previous = file("session.previous", "VALID:backup");
        File invalid = new File(folder.getRoot(), "session.invalid");
        AutosaveFileTransaction.FileOps failSecondMove = new CountingOps(realOps(), 2);

        try {
            AutosaveFileTransaction.install(target, temp, previous, invalid, validText, failSecondMove);
            fail("Expected injected move failure");
        } catch (IOException expected) { }

        assertTrue("previous backup must remain valid", validText.isValid(previous)
                || validText.isValid(target));
        assertEquals("VALID:backup", read(validText.isValid(target) ? target : previous));
    }

    @Test public void failedInstallRestoresValidPreviousToTarget() throws Exception {
        File target = file("session.Xsave", "VALID:old");
        File temp = file("session.tmp", "VALID:new");
        File previous = new File(folder.getRoot(), "session.previous");
        File invalid = new File(folder.getRoot(), "session.invalid");
        AutosaveFileTransaction.FileOps failSecondMove = new CountingOps(realOps(), 2);

        try {
            AutosaveFileTransaction.install(target, temp, previous, invalid, validText, failSecondMove);
            fail("Expected injected move failure");
        } catch (IOException expected) { }

        assertTrue(validText.isValid(target));
        assertEquals("VALID:old", read(target));
    }

    @Test public void invalidTemporarySnapshotDoesNotTouchExistingCandidates() throws Exception {
        File target = file("session.Xsave", "VALID:old");
        File temp = file("session.tmp", "CORRUPT:new");
        File previous = file("session.previous", "VALID:backup");
        File invalid = new File(folder.getRoot(), "session.invalid");

        try {
            AutosaveFileTransaction.install(target, temp, previous, invalid, validText, realOps());
            fail("Expected invalid snapshot rejection");
        } catch (IOException expected) { }

        assertEquals("VALID:old", read(target));
        assertEquals("VALID:backup", read(previous));
        assertFalse(invalid.exists());
    }

    @Test public void processDeathAfterRotatingTargetLeavesValidPrevious() throws Exception {
        File target = file("session.Xsave", "VALID:old");
        File temp = file("session.tmp", "VALID:new");
        File previous = new File(folder.getRoot(), "session.previous");
        File invalid = new File(folder.getRoot(), "session.invalid");

        try {
            AutosaveFileTransaction.install(target, temp, previous, invalid, validText,
                    new CrashAfterMoveOps(realOps(), 1));
            fail("Expected simulated process death");
        } catch (SimulatedProcessDeath expected) { }

        assertTrue("a valid recovery candidate must survive", validText.isValid(target)
                || validText.isValid(previous));
        assertEquals("VALID:old", read(validText.isValid(target) ? target : previous));
    }

    @Test public void processDeathAfterInstallingNewTargetLeavesValidCandidate() throws Exception {
        File target = file("session.Xsave", "VALID:old");
        File temp = file("session.tmp", "VALID:new");
        File previous = new File(folder.getRoot(), "session.previous");
        File invalid = new File(folder.getRoot(), "session.invalid");

        try {
            AutosaveFileTransaction.install(target, temp, previous, invalid, validText,
                    new CrashAfterMoveOps(realOps(), 2));
            fail("Expected simulated process death");
        } catch (SimulatedProcessDeath expected) { }

        assertTrue("old backup or new target must be valid", validText.isValid(target)
                || validText.isValid(previous));
    }

    @Test public void corruptTargetAndValidBackupKeepBackupAcrossFirstMoveCrash() throws Exception {
        File target = file("session.Xsave", "CORRUPT:target");
        File temp = file("session.tmp", "VALID:new");
        File previous = file("session.previous", "VALID:backup");
        File invalid = new File(folder.getRoot(), "session.invalid");

        try {
            AutosaveFileTransaction.install(target, temp, previous, invalid, validText,
                    new CrashAfterMoveOps(realOps(), 1));
            fail("Expected simulated process death");
        } catch (SimulatedProcessDeath expected) { }

        assertTrue(validText.isValid(previous));
        assertEquals("VALID:backup", read(previous));
    }

    private String read(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    private static class CountingOps implements AutosaveFileTransaction.FileOps {
        private final AutosaveFileTransaction.FileOps delegate;
        private final int failAt;
        private int count;
        CountingOps(AutosaveFileTransaction.FileOps delegate, int failAt) {
            this.delegate = delegate; this.failAt = failAt;
        }
        @Override public void move(File from, File to) throws IOException {
            if (++count == failAt) throw new IOException("injected move failure");
            delegate.move(from, to);
        }
        @Override public void delete(File file) { delegate.delete(file); }
    }

    private static class CrashAfterMoveOps implements AutosaveFileTransaction.FileOps {
        private final AutosaveFileTransaction.FileOps delegate;
        private final int crashAt;
        private int count;
        CrashAfterMoveOps(AutosaveFileTransaction.FileOps delegate, int crashAt) {
            this.delegate = delegate; this.crashAt = crashAt;
        }
        @Override public void move(File from, File to) throws IOException {
            delegate.move(from, to);
            if (++count == crashAt) throw new SimulatedProcessDeath();
        }
        @Override public void delete(File file) { delegate.delete(file); }
    }

    private static final class SimulatedProcessDeath extends Error { }
}
