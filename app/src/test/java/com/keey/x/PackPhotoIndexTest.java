package com.keey.x;

import org.junit.Test;
import java.io.File;
import java.nio.file.Files;
import java.util.Map;
import static org.junit.Assert.*;

public class PackPhotoIndexTest {
    private static void touch(File f) throws Exception {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), new byte[]{1});
    }

    @Test public void findsByCardIdInAnyLayout() throws Exception {
        File root = Files.createTempDirectory("kxpack").toFile();
        touch(new File(root, "faces/a/b/123456.png"));
        touch(new File(root, "x/player_0099887_face.JPG"));
        touch(new File(root, "x/readme.txt"));
        touch(new File(root, "x/12.png"));      // terlalu pendek, diabaikan
        Map<String, File> m = PackPhotoIndex.buildIndex(root);
        assertTrue(m.containsKey("123456"));
        assertTrue(m.containsKey("99887"));      // nol di depan dibuang
        assertFalse(m.containsKey("12"));
        assertEquals(2, m.size());
    }

    @Test public void missingFolderGivesEmptyIndex() {
        assertTrue(PackPhotoIndex.buildIndex(new File("/tmp/tidak-ada-kx")).isEmpty());
    }
    @Test public void exactCardFilenameWinsOverAmbiguousPackFilename() throws Exception {
        File root = Files.createTempDirectory("kxpack-priority").toFile();
        File embedded = new File(root, "z/player_123456_face.png");
        File exact = new File(root, "a/123456.png");
        touch(embedded);
        touch(exact);
        Map<String, File> m = PackPhotoIndex.buildIndex(root);
        assertEquals(exact.getCanonicalFile(), m.get("123456").getCanonicalFile());
    }

}
