package com.keey.x;

import org.junit.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class ModInstallTransactionTest {
    @Test
    public void successfulPromotionReplacesOldModAndRemovesBackup() throws Exception {
        MemoryStore store = new MemoryStore();
        store.put("old-uri", "patch", "old files");
        store.put("stage-uri", ".staging", "new files");

        String installed = ModInstallTransaction.promote(store, "stage-uri", "patch", ".backup");

        assertEquals("stage-uri", installed);
        assertEquals("new files", store.content("patch"));
        assertNull(store.content(".backup"));
    }

    @Test
    public void failedPromotionRestoresPreviousModAndLeavesStageForCleanup() throws Exception {
        MemoryStore store = new MemoryStore();
        store.put("old-uri", "patch", "old files");
        store.put("stage-uri", ".staging", "new files");
        store.failRenameFrom = "stage-uri";

        try {
            ModInstallTransaction.promote(store, "stage-uri", "patch", ".backup");
            fail("Expected promotion failure");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("injected"));
        }

        assertEquals("old files", store.content("patch"));
        assertNull(store.content(".backup"));
        assertEquals("new files", store.content(".staging"));
    }

    @Test
    public void failureToBackUpExistingModDoesNotAttemptReplacement() throws Exception {
        MemoryStore store = new MemoryStore();
        store.put("old-uri", "patch", "old files");
        store.put("stage-uri", ".staging", "new files");
        store.failRenameFrom = "old-uri";

        try {
            ModInstallTransaction.promote(store, "stage-uri", "patch", ".backup");
            fail("Expected backup failure");
        } catch (IOException expected) { }

        assertEquals("old files", store.content("patch"));
        assertEquals("new files", store.content(".staging"));
        assertNull(store.content(".backup"));
    }

    @Test
    public void failedRestoreReportsWhereOldModWasPreserved() throws Exception {
        MemoryStore store = new MemoryStore();
        store.put("old-uri", "patch", "old files");
        store.put("stage-uri", ".staging", "new files");
        store.failRenameFrom = "stage-uri";
        store.failRestoreFrom = ".backup";

        try {
            ModInstallTransaction.promote(store, "stage-uri", "patch", ".backup");
            fail("Expected promotion failure");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains(".backup"));
        }

        assertEquals("old files", store.content(".backup"));
        assertEquals("new files", store.content(".staging"));
    }

    private static final class MemoryStore implements ModInstallTransaction.Store {
        final Map<String, String> uriToName = new HashMap<>();
        final Map<String, String> contents = new HashMap<>();
        String failRenameFrom;
        String failRestoreFrom;

        void put(String uri, String name, String contentsValue) {
            uriToName.put(uri, name);
            contents.put(name, contentsValue);
        }

        String content(String name) { return contents.get(name); }

        @Override public String find(String name) {
            for (Map.Entry<String, String> entry : uriToName.entrySet()) {
                if (name.equals(entry.getValue())) return entry.getKey();
            }
            return null;
        }

        @Override public String rename(String uri, String name) throws IOException {
            String oldName = uriToName.get(uri);
            if (uri.equals(failRenameFrom) || (failRestoreFrom != null
                    && uriToName.containsKey(uri) && failRestoreFrom.equals(oldName))) {
                throw new IOException("injected rename failure");
            }
            if (oldName == null) throw new IOException("missing document");
            uriToName.put(uri, name);
            contents.put(name, contents.remove(oldName));
            return uri;
        }

        @Override public void delete(String uri) throws IOException {
            String name = uriToName.remove(uri);
            if (name == null) throw new IOException("missing document");
            contents.remove(name);
        }
    }
}
