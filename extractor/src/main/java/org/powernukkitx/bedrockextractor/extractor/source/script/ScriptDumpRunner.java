package org.powernukkitx.bedrockextractor.extractor.source.script;

import org.powernukkitx.bedrockextractor.extractor.bds.BdsProcess;
import org.powernukkitx.bedrockextractor.extractor.source.docs.runner.DocumentationRunner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;

/**
 * Runs BDS with the dump behavior pack and collects the posted script dump.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class ScriptDumpRunner {
    private static final String STARTED_LINE = "Server started.";

    private ScriptDumpRunner() {
    }

    public static ScriptDump run(Path serverDir, String levelName, Duration timeout) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        try (DumpEndpoint endpoint = DumpEndpoint.start(0)) {
            // the pack picks its beta module version from the script docs
            if (!Files.isDirectory(serverDir.resolve(ScriptPackInstaller.SCRIPT_DOCS))) {
                DocumentationRunner.generate(serverDir, remaining(deadline, timeout));
            }
            ScriptPackInstaller.install(serverDir, levelName, endpoint.dumpUrl(), endpoint.errorUrl());
            // level.dat only exists after BDS creates the world on first boot
            try (BdsProcess first = BdsProcess.start(serverDir, List.of())) {
                first.awaitLine(line -> line.contains(STARTED_LINE), remaining(deadline, timeout));
            }
            Path levelDat = serverDir.resolve("worlds").resolve(levelName).resolve("level.dat");
            LevelExperiments.enableBetaApis(levelDat);
            try (BdsProcess second = BdsProcess.start(serverDir, List.of())) {
                second.awaitLine(line -> line.contains(STARTED_LINE), remaining(deadline, timeout));
                return endpoint.await(remaining(deadline, timeout));
            }
        } catch (TimeoutException e) {
            throw new IOException("Timed out waiting for BDS script dump after " + timeout, e);
        }
    }

    private static Duration remaining(long deadline, Duration total) throws TimeoutException {
        long nanos = deadline - System.nanoTime();
        if (nanos <= 0) {
            throw new TimeoutException("Timed out after " + total);
        }
        return Duration.ofNanos(nanos);
    }
}
