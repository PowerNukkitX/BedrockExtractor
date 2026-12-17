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

/**
 * Checks extraction, sorting and validation of command module documentation.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
class CommandsGeneratorTest {
    private static final String OUTPUT_PATH = "gamedata/commands.json";

    private final CommandsGenerator generator = new CommandsGenerator();

    @TempDir
    Path serverDir;

    @Test
    void registeredInGeneratorsWithExactPath() {
        assertEquals(OUTPUT_PATH, generator.path());

        List<Generator> matches = Generators.all().stream()
                .filter(CommandsGenerator.class::isInstance)
                .toList();
        assertEquals(1, matches.size());
        assertEquals(OUTPUT_PATH, matches.getFirst().path());
    }

    @Test
    void sortsCommandsAndEnumsByNameAndCopiesEntriesUnchanged() throws IOException {
        writeSource("""
                {
                  "name": "mojang-commands",
                  "module_type": "commands",
                  "commands": [
                    {
                      "name": "tp",
                      "description": "Teleports <target> & entities",
                      "permission_level": 1,
                      "overloads": [
                        {
                          "name": "0",
                          "params": [
                            {
                              "name": "destination",
                              "type": { "name": "target" },
                              "is_optional": false
                            }
                          ]
                        }
                      ]
                    },
                    {
                      "name": "clear",
                      "aliases": [{ "name": "cl" }],
                      "requires_cheats": true,
                      "overloads": []
                    }
                  ],
                  "command_enums": [
                    {
                      "name": "WeatherType",
                      "values": [{ "value": "clear" }, { "value": "rain" }]
                    },
                    {
                      "name": "Boolean",
                      "values": [{ "value": "false" }, { "value": "true" }]
                    }
                  ]
                }
                """);

        OutputFile file = generator.generate(context(serverDir));

        String expected = """
                {
                  "commands": [
                    {
                      "name": "clear",
                      "aliases": [
                        {
                          "name": "cl"
                        }
                      ],
                      "requires_cheats": true,
                      "overloads": []
                    },
                    {
                      "name": "tp",
                      "description": "Teleports <target> & entities",
                      "permission_level": 1,
                      "overloads": [
                        {
                          "name": "0",
                          "params": [
                            {
                              "name": "destination",
                              "type": {
                                "name": "target"
                              },
                              "is_optional": false
                            }
                          ]
                        }
                      ]
                    }
                  ],
                  "command_enums": [
                    {
                      "name": "Boolean",
                      "values": [
                        {
                          "value": "false"
                        },
                        {
                          "value": "true"
                        }
                      ]
                    },
                    {
                      "name": "WeatherType",
                      "values": [
                        {
                          "value": "clear"
                        },
                        {
                          "value": "rain"
                        }
                      ]
                    }
                  ]
                }
                """;
        assertEquals(OUTPUT_PATH, file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionWhenSourceFileIsMissing() {
        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void throwsIoExceptionWhenCommandsOrEnumsArrayIsMissingOrWrongType() throws IOException {
        for (String content : List.of(
                "{\"command_enums\":[]}",
                "{\"commands\":[]}",
                "{\"commands\":{},\"command_enums\":[]}",
                "{\"commands\":[],\"command_enums\":\"none\"}"
        )) {
            writeSource(content);
            assertThrows(IOException.class, () -> generator.generate(context(serverDir)), content);
        }
    }

    @Test
    void throwsIoExceptionWhenEntryHasNoNameOrIsNotAnObject() throws IOException {
        for (String content : List.of(
                "{\"commands\":[{\"description\":\"missing name\"}],\"command_enums\":[]}",
                "{\"commands\":[\"tp\"],\"command_enums\":[]}",
                "{\"commands\":[],\"command_enums\":[{\"values\":[]}]}",
                "{\"commands\":[],\"command_enums\":[42]}"
        )) {
            writeSource(content);
            assertThrows(IOException.class, () -> generator.generate(context(serverDir)), content);
        }
    }

    @Test
    void throwsIoExceptionWhenRootIsMalformedOrNotAnObject() throws IOException {
        for (String content : List.of("{broken", "[]", "\"text\"", "null")) {
            writeSource(content);
            assertThrows(IOException.class, () -> generator.generate(context(serverDir)), content);
        }
    }

    private void writeSource(String content) throws IOException {
        Path source = serverDir.resolve(CommandsGenerator.SOURCE);
        Files.createDirectories(source.getParent());
        Files.writeString(source, content, UTF_8);
    }

    private static GeneratorContext context(Path serverDir) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, serverDir, List.of(), List.of(), List.of(), null, null, null);
    }
}
