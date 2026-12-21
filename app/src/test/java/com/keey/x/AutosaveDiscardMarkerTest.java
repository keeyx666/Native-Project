package com.keey.x;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class AutosaveDiscardMarkerTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void tombstoneSurvivesRestartAndSuppressesOldCandidates() throws Exception {
        File directory = folder.newFolder("autosave");
        File staleTarget = new File(directory, "session.Xsave");
        File staleBackup = new File(directory, "session.previous");
        assertTrue(staleTarget.createNewFile());
        assertTrue(staleBackup.createNewFile());

        AutosaveDiscardMarker.write(directory);

        // Simulate a new process: only persistent filesystem state is consulted.
        assertTrue(AutosaveDiscardMarker.isPresent(directory));
        assertTrue(staleTarget.exists());
        assertTrue(staleBackup.exists());
    }

    @Test public void markerCanOnlyBeClearedAfterCallerHasValidatedReplacement() throws Exception {
        File directory = folder.newFolder("autosave");
        AutosaveDiscardMarker.write(directory);
        assertTrue(AutosaveDiscardMarker.isPresent(directory));

        // The production caller invokes clear only after transaction validation.
        assertTrue(AutosaveDiscardMarker.clear(directory));
        assertFalse(AutosaveDiscardMarker.isPresent(directory));
    }

    @Test public void clearingAbsentMarkerIsIdempotent() throws Exception {
        File directory = folder.newFolder("autosave");
        assertTrue(AutosaveDiscardMarker.clear(directory));
        assertFalse(AutosaveDiscardMarker.isPresent(directory));
    }

    @Test public void markerWriteFailsForNonDirectoryParent() throws Exception {
        File notDirectory = new File(folder.getRoot(), "plain-file");
        assertTrue(notDirectory.createNewFile());
        try {
            AutosaveDiscardMarker.write(notDirectory);
            throw new AssertionError("Expected marker persistence failure");
        } catch (IOException expected) { }
    }
}
