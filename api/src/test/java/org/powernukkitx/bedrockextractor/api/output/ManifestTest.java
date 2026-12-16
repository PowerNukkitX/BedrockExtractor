package org.powernukkitx.bedrockextractor.api.output;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks release tags, file digests and manifest serialization.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class ManifestTest {
    private static final String EMPTY_HASH = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
    private static final String ABC_HASH = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    @ParameterizedTest
    @CsvSource({
            "1.26.71.1, 1.26.70",
            "1.26.32.2, 1.26.30",
            "1.26.0.2, 1.26.0",
            "1.26.79.5, 1.26.70",
            "26.32.2, 26.30",
            "26.30.1, 26.30",
            "26.0.4, 26.0"
    })
    void derivesReleaseTag(String version, String expected) {
        assertEquals(expected, Manifest.releaseTag(version));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1.26", "", "1.26.71.1.0", "26.x.2", "1.26.71.x", "1.26..1"})
    void rejectsInvalidVersions(String version) {
        assertThrows(IllegalArgumentException.class, () -> Manifest.releaseTag(version));
    }

    @Test
    void hashesFilesInPathOrder() {
        Manifest manifest = manifest();
        assertEquals("1.26.71.1", manifest.bdsVersion());
        assertEquals("1.26.70", manifest.releaseTag());
        assertEquals(900, manifest.protocol());
        assertEquals(List.of("items", "biomes"), manifest.skipped());
        assertEquals(Map.of("a.json", EMPTY_HASH, "data/z.nbt", ABC_HASH), manifest.sha256());
        assertEquals(List.of("a.json", "data/z.nbt"), List.copyOf(manifest.sha256().keySet()));
    }

    @Test
    void rejectsDuplicatePaths() {
        List<OutputFile> files = List.of(
                new OutputFile("a.json", new byte[0]),
                new OutputFile("a.json", "abc".getBytes(UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> Manifest.of("1.26.71.1", 900, files, List.of()));
    }

    @Test
    void writesOrderedManifestJson() {
        String expected = """
                {
                  "bdsVersion": "1.26.71.1",
                  "releaseTag": "1.26.70",
                  "protocol": 900,
                  "sha256": {
                    "a.json": "%s",
                    "data/z.nbt": "%s"
                  },
                  "skipped": [
                    "items",
                    "biomes"
                  ]
                }
                """.formatted(EMPTY_HASH, ABC_HASH);
        assertArrayEquals(expected.getBytes(UTF_8), manifest().toJson());
    }

    private static Manifest manifest() {
        return Manifest.of("1.26.71.1", 900, List.of(
                new OutputFile("data/z.nbt", "abc".getBytes(UTF_8)),
                new OutputFile("a.json", new byte[0])), List.of("items", "biomes"));
    }
}
