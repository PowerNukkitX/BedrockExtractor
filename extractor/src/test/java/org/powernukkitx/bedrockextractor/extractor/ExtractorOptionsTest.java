package org.powernukkitx.bedrockextractor.extractor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.powernukkitx.bedrockextractor.extractor.bds.Channel;

import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks command line parsing for the extractor.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class ExtractorOptionsTest {
    @Test
    void extractDefaults() {
        ExtractorOptions options = ExtractorOptions.parse(new String[]{"extract"});
        assertEquals("extract", options.command());
        assertEquals(Path.of("generated"), options.output());
        assertEquals(Path.of(".work"), options.work());
        assertEquals(Channel.STABLE, options.channel());
        assertEquals(Optional.empty(), options.version());
        assertEquals(Set.of(), options.only());
        assertFalse(options.keepServer());
    }

    @Test
    void extractEverything() {
        ExtractorOptions options = ExtractorOptions.parse(new String[]{
                "extract", "--output=out/x", "--work=/tmp/w", "--channel=preview", "--version=1.27.0.22",
                "--only=gamedata/a.json,mappings/b.json", "--keep-server"});
        assertEquals(Path.of("out/x"), options.output());
        assertEquals(Path.of("/tmp/w"), options.work());
        assertEquals(Channel.PREVIEW, options.channel());
        assertEquals(Optional.of("1.27.0.22"), options.version());
        assertEquals(Set.of("gamedata/a.json", "mappings/b.json"), options.only());
        assertTrue(options.keepServer());
    }

    @Test
    void resolveCommand() {
        ExtractorOptions options = ExtractorOptions.parse(new String[]{"resolve", "--channel=stable", "--version=1.26.71.1"});
        assertEquals("resolve", options.command());
        assertEquals(Channel.STABLE, options.channel());
        assertEquals(Optional.of("1.26.71.1"), options.version());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "frobnicate", "extract --bogus", "extract --channel=beta", "extract --output=", "extract --only=", "extract keep-server", "extract --version="})
    void rejectsBadArguments(String line) {
        String[] args = line.isEmpty() ? new String[0] : line.split(" ");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ExtractorOptions.parse(args));
        assertTrue(e.getMessage().toLowerCase().contains("usage"), e.getMessage());
    }
}
