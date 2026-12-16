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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks extraction, formatting and validation of disconnection error messaging definitions.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class DisconnectionErrorMessagingGeneratorTest {
    private static final String OUTPUT_PATH = "gamedata/disconnection_error_messaging.json";
    private static final String SOURCE_RELATIVE = "definitions/disconnection_errors/disconnection_error_messaging.json";
    private static final String EDU_RELATIVE = "definitions/disconnection_errors/disconnection_error_messaging_edu.json";

    private final DisconnectionErrorMessagingGenerator generator = new DisconnectionErrorMessagingGenerator();

    @TempDir
    Path serverDir;

    @Test
    void registeredInGeneratorsWithExactPath() {
        assertEquals(OUTPUT_PATH, generator.path());

        List<Generator> matches = Generators.all().stream()
                .filter(DisconnectionErrorMessagingGenerator.class::isInstance)
                .toList();
        assertEquals(1, matches.size());
        assertEquals(OUTPUT_PATH, matches.getFirst().path());
    }

    @Test
    void formatsWithTwoSpaceIndentAndPreservesKeyAndArrayOrder() throws Exception {
        writeSource("""
                {
                    "FallbackStrings": {
                      "WebUrl": "https://example.invalid/help?a=1&b=2",
                        "Codeword": "GENERIC",
                      "Title": "disconnectionScreen.disconnected",
                        "Body": "<error='é'>"
                    },
                  "Themes": [
                        {
                          "Name": "ZetaTheme",
                            "DefaultStrings": {
                                "Title": "zeta.title",
                              "IsReconnectable": false
                            },
                            "Errors": [
                                { "FailReason": "SecondReason" },
                                { "FailReason": "FirstReason", "OverrideStrings": { "Body": "custom.body" } }
                            ]
                        },
                        {
                          "Name": "AlphaTheme",
                            "DefaultStrings": {
                              "Title": "alpha.title",
                              "IsReconnectable": true
                            },
                          "Errors": []
                        }
                  ]
                }""");

        OutputFile file = generator.generate(context(serverDir));

        String expected = """
                {
                  "FallbackStrings": {
                    "WebUrl": "https://example.invalid/help?a=1&b=2",
                    "Codeword": "GENERIC",
                    "Title": "disconnectionScreen.disconnected",
                    "Body": "<error='é'>"
                  },
                  "Themes": [
                    {
                      "Name": "ZetaTheme",
                      "DefaultStrings": {
                        "Title": "zeta.title",
                        "IsReconnectable": false
                      },
                      "Errors": [
                        {
                          "FailReason": "SecondReason"
                        },
                        {
                          "FailReason": "FirstReason",
                          "OverrideStrings": {
                            "Body": "custom.body"
                          }
                        }
                      ]
                    },
                    {
                      "Name": "AlphaTheme",
                      "DefaultStrings": {
                        "Title": "alpha.title",
                        "IsReconnectable": true
                      },
                      "Errors": []
                    }
                  ]
                }
                """;
        assertEquals(OUTPUT_PATH, file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void ignoresEduCompanionFile() throws Exception {
        writeSource("""
                {
                  "FallbackStrings": { "Title": "base" },
                  "Themes": [
                    { "Name": "BaseTheme", "Errors": [] }
                  ]
                }
                """);
        Path eduFile = serverDir.resolve(EDU_RELATIVE);
        Files.createDirectories(eduFile.getParent());
        Files.writeString(eduFile, "{ broken edu json that must never be read", UTF_8);

        OutputFile file = generator.generate(context(serverDir));

        String expected = """
                {
                  "FallbackStrings": {
                    "Title": "base"
                  },
                  "Themes": [
                    {
                      "Name": "BaseTheme",
                      "Errors": []
                    }
                  ]
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void missingFileThrowsIoExceptionNamingPath() throws IOException {
        Path eduFile = serverDir.resolve(EDU_RELATIVE);
        Files.createDirectories(eduFile.getParent());
        Files.writeString(eduFile, "{\"FallbackStrings\":{},\"Themes\":[]}", UTF_8);

        IOException error = assertThrows(IOException.class, () -> generator.generate(context(serverDir)));

        assertNotNull(error.getMessage());
        assertTrue(error.getMessage().contains(SOURCE_RELATIVE), error::getMessage);
    }

    @Test
    void rejectsNonObjectRoot() throws IOException {
        for (String content : List.of("[]", "\"text\"", "42", "null")) {
            writeSource(content);
            assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
        }
    }

    @Test
    void rejectsMalformedJson() throws IOException {
        writeSource("{\"FallbackStrings\":");

        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void rejectsMissingFallbackStrings() throws IOException {
        writeSource("""
                {
                  "Themes": []
                }
                """);

        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    @Test
    void rejectsMissingThemes() throws IOException {
        writeSource("""
                {
                  "FallbackStrings": {}
                }
                """);

        assertThrows(IOException.class, () -> generator.generate(context(serverDir)));
    }

    private void writeSource(String content) throws IOException {
        Path source = serverDir.resolve(SOURCE_RELATIVE);
        Files.createDirectories(source.getParent());
        Files.writeString(source, content, UTF_8);
    }

    private static GeneratorContext context(Path serverDir) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, serverDir, List.of(), List.of(), List.of(), null, null, null);
    }
}
