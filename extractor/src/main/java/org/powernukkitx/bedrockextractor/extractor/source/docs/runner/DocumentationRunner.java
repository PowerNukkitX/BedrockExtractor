package org.powernukkitx.bedrockextractor.extractor.source.docs.runner;

import org.powernukkitx.bedrockextractor.extractor.bds.BdsProcess;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * Makes BDS write its documentation modules.
 * The server only does that when test_config.json asks for it, there is no command line switch.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class DocumentationRunner {
    private static final String DONE_LINE = "Generated molang query docs successfully.";

    private DocumentationRunner() {
    }

    public static Path generate(Path serverDir, Duration timeout) throws IOException, InterruptedException {
        Path testConfig = serverDir.resolve("test_config.json");
        Files.writeString(testConfig, "{\"generate_documentation\":true}", StandardCharsets.UTF_8);
        try (BdsProcess process = BdsProcess.start(serverDir, List.of())) {
            process.awaitLine(line -> line.contains(DONE_LINE), timeout);
        } catch (TimeoutException e) {
            throw new IOException("BDS did not finish writing documentation within " + timeout, e);
        } catch (IllegalStateException e) {
            throw new IOException("BDS exited before writing documentation", e);
        } finally {
            Files.deleteIfExists(testConfig);
        }
        return serverDir.resolve("docs").resolve("vanilladata_modules");
    }
}
