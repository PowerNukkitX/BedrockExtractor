package org.powernukkitx.bedrockextractor.extractor.generator.script;

import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.generator.Generators;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks formatting, sorting and missing data handling for effects output.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
class EffectsGeneratorTest {
    private static final String OUTPUT_PATH = "gamedata/effects.json";

    private final EffectsGenerator generator = new EffectsGenerator();

    @Test
    void registeredInGeneratorsWithExactPath() {
        assertEquals(OUTPUT_PATH, generator.path());

        List<Generator> matches = Generators.all().stream()
                .filter(EffectsGenerator.class::isInstance)
                .toList();
        assertEquals(1, matches.size());
        assertEquals(OUTPUT_PATH, matches.getFirst().path());
    }

    @Test
    void writesExactSortedEffectsArray() throws IOException {
        ScriptDump dump = new ScriptDump(
                Map.of(), Map.of(), Map.of(),
                Map.of(),
                List.of("speed", "absorption", "night_vision", "speed", "haste"),
                Map.of());
        OutputFile file = generator.generate(context(dump));

        String expected = """
                [
                  "absorption",
                  "haste",
                  "night_vision",
                  "speed"
                ]
                """;
        assertEquals(OUTPUT_PATH, file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionWhenScriptDumpIsMissingOrEmpty() {
        assertThrows(IOException.class, () -> generator.generate(context(null)));
        ScriptDump empty = new ScriptDump(Map.of(), Map.of(), Map.of(), Map.of("mending", 1), List.of(), Map.of());
        assertThrows(IOException.class, () -> generator.generate(context(empty)));
    }

    private static GeneratorContext context(ScriptDump script) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, null, List.of(), List.of(), List.of(), script, null, null);
    }
}
