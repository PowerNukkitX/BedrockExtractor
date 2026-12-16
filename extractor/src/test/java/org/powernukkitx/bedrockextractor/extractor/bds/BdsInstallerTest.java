package org.powernukkitx.bedrockextractor.extractor.bds;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks BDS archive extraction and target directory boundaries.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BdsInstallerTest {
    @TempDir
    Path temp;

    @Test
    void extractsFilesAndMakesServerExecutable() throws IOException {
        Path zip = temp.resolve("server.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) {
            addEntry(out, "bedrock_server", "binary");
            addEntry(out, "packs/", "");
            addEntry(out, "packs/vanilla/manifest.json", "{}");
        }
        Path target = temp.resolve("server");
        BdsInstaller.unzip(zip, target);
        assertEquals("binary", Files.readString(target.resolve("bedrock_server")));
        assertTrue(Files.isExecutable(target.resolve("bedrock_server")));
        assertEquals("{}", Files.readString(target.resolve("packs/vanilla/manifest.json")));
    }

    @Test
    void rejectsParentTraversal() throws IOException {
        assertRejected("../evil");
    }

    @Test
    void rejectsAbsolutePath() throws IOException {
        assertRejected(temp.resolve("evil").toAbsolutePath().toString());
    }

    private void assertRejected(String entry) throws IOException {
        Path zip = temp.resolve("server.zip");
        try (var out = new ZipOutputStream(Files.newOutputStream(zip))) {
            addEntry(out, "bedrock_server", "binary");
            addEntry(out, entry, "outside");
        }
        assertThrows(IOException.class, () -> BdsInstaller.unzip(zip, temp.resolve("server")));
        assertFalse(Files.exists(temp.resolve("evil")));
    }

    private static void addEntry(ZipOutputStream out, String name, String content) throws IOException {
        out.putNextEntry(new ZipEntry(name));
        out.write(content.getBytes(UTF_8));
        out.closeEntry();
    }
}
