package org.powernukkitx.bedrockextractor.extractor.source.docs.runner;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks documentation generation and cleanup with a local server script.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class DocumentationRunnerTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    @TempDir
    Path serverDir;

    @Test
    void generatesModulesAndStopsServer() throws Exception {
        writeServer("""
                mkdir -p docs/vanilladata_modules
                echo "[INFO] Generated molang query docs successfully."
                read -r command
                echo "$command" > shutdown
                """);
        Path modules = DocumentationRunner.generate(serverDir, TIMEOUT);
        assertEquals(serverDir.resolve("docs/vanilladata_modules"), modules);
        assertTrue(Files.isDirectory(modules));
        assertEquals("stop\n", Files.readString(serverDir.resolve("shutdown")));
        assertConfigCleanedUp();
    }

    @Test
    void removesConfigAfterEarlyExit() throws IOException {
        writeServer("echo started\nexit 1\n");
        assertThrows(IOException.class, () -> DocumentationRunner.generate(serverDir, TIMEOUT));
        assertConfigCleanedUp();
    }

    private void writeServer(String script) throws IOException {
        Path binary = Files.writeString(serverDir.resolve("bedrock_server"), """
                #!/bin/sh
                set -e
                test -f test_config.json
                cp test_config.json observed.json
                """ + script);
        assertTrue(binary.toFile().setExecutable(true));
    }

    private void assertConfigCleanedUp() throws IOException {
        assertFalse(Files.exists(serverDir.resolve("test_config.json")));
        assertEquals(JsonParser.parseString("{\"generate_documentation\":true}"),
                JsonParser.parseString(Files.readString(serverDir.resolve("observed.json"))));
    }
}
