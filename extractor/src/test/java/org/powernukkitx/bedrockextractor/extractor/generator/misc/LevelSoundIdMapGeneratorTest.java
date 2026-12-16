package org.powernukkitx.bedrockextractor.extractor.generator.misc;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.generator.Generators;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks extraction, sorting, formatting and validation of the level sound id map.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class LevelSoundIdMapGeneratorTest {
    private static final String OUTPUT_PATH = "mappings/level_sound_id_map.json";
    private static final String SCHEMA_RELATIVE = "docs/json_schemas/protocol/LevelSoundEvent.json";

    private final LevelSoundIdMapGenerator generator = new LevelSoundIdMapGenerator();

    @TempDir
    Path serverDir;

    @Test
    void registeredInGeneratorsWithExactPathInPathOrder() {
        assertEquals(OUTPUT_PATH, generator.path());

        List<Generator> all = Generators.all();
        List<Generator> matches = all.stream()
                .filter(LevelSoundIdMapGenerator.class::isInstance)
                .toList();
        assertEquals(1, matches.size());
        assertEquals(OUTPUT_PATH, matches.getFirst().path());

        int disconnectionIndex = -1;
        int soundIndex = -1;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i) instanceof DisconnectionErrorMessagingGenerator) {
                disconnectionIndex = i;
            } else if (all.get(i) instanceof LevelSoundIdMapGenerator) {
                soundIndex = i;
            }
        }
        assertTrue(disconnectionIndex >= 0 && disconnectionIndex < soundIndex);
    }

    @Test
    void zipsDropsUndefinedSortsByCodePointAndWritesFourSpaceJson() throws Exception {
        writeSchema("""
                {
                  "title": "LevelSoundEvent",
                  "type": "string",
                  "x-underlying-type": "uint32",
                  "x-minecraft-version": "1.26.71",
                  "x-protocol-version": 2259,
                  "enum": [
                    "hit_2",
                    "hit",
                    "item.use.on",
                    "undefined",
                    "a_b",
                    "aa",
                    "a0",
                    "aA",
                    "_prefix",
                    "9_digit",
                    "A_upper",
                    "a.dot",
                    "hit_10"
                  ],
                  "x-enum-binary-value": [
                    2,
                    1,
                    0,
                    620,
                    10,
                    11,
                    12,
                    13,
                    14,
                    15,
                    16,
                    17,
                    18
                  ]
                }
                """);

        OutputFile file = generator.generate(context(serverDir));

        String expected = """
                {
                    "9_digit": 15,
                    "A_upper": 16,
                    "_prefix": 14,
                    "a.dot": 17,
                    "a0": 12,
                    "aA": 13,
                    "a_b": 10,
                    "aa": 11,
                    "hit": 1,
                    "hit_10": 18,
                    "hit_2": 2,
                    "item.use.on": 0
                }
                """;
        assertEquals(OUTPUT_PATH, file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void missingSchemaFileThrowsIoException() {
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void missingEnumArrayThrowsIoException() throws IOException {
        writeSchema("""
                {
                  "x-enum-binary-value": [0, 1]
                }
                """);

        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void missingBinaryValueArrayThrowsIoException() throws IOException {
        writeSchema("""
                {
                  "enum": ["item.use.on", "hit"]
                }
                """);

        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void nonArrayEnumOrBinaryValuesThrowIoException() throws IOException {
        writeSchema("""
                {
                  "enum": "hit",
                  "x-enum-binary-value": [1]
                }
                """);
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));

        writeSchema("""
                {
                  "enum": ["hit"],
                  "x-enum-binary-value": 1
                }
                """);
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void mismatchedArrayLengthsThrowIoException() throws IOException {
        writeSchema("""
                {
                  "enum": ["item.use.on", "hit"],
                  "x-enum-binary-value": [0]
                }
                """);
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));

        writeSchema("""
                {
                  "enum": ["item.use.on"],
                  "x-enum-binary-value": [0, 1]
                }
                """);
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void duplicateNameThrowsIoException() throws IOException {
        writeSchema("""
                {
                  "enum": ["hit", "step", "hit"],
                  "x-enum-binary-value": [1, 2, 3]
                }
                """);

        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void duplicateIdThrowsIoException() throws IOException {
        writeSchema("""
                {
                  "enum": ["hit", "step", "break"],
                  "x-enum-binary-value": [1, 2, 1]
                }
                """);

        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void nonObjectOrMalformedSchemaThrowsIoException() throws IOException {
        for (String content : List.of("[]", "{")) {
            writeSchema(content);
            assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
        }
    }

    @Test
    void invalidArrayElementTypesThrowIoException() throws IOException {
        writeSchema("""
                {
                  "enum": [123],
                  "x-enum-binary-value": [0]
                }
                """);
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));

        writeSchema("""
                {
                  "enum": ["hit"],
                  "x-enum-binary-value": ["1"]
                }
                """);
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));

        writeSchema("""
                {
                  "enum": ["hit"],
                  "x-enum-binary-value": [1.5]
                }
                """);
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    private void writeSchema(String content) throws IOException {
        Path schema = serverDir.resolve(SCHEMA_RELATIVE);
        Files.createDirectories(schema.getParent());
        Files.writeString(schema, content, UTF_8);
    }

    private static GeneratorContext context(Path serverDir) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, serverDir, List.of(), List.of(), List.of(), null, null, null);
    }
}
