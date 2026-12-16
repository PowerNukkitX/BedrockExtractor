package org.powernukkitx.bedrockextractor.extractor.bds;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks command exchange and shutdown with a local server script.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
@Timeout(25)
class BdsProcessTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final String SERVER = """
            echo "dir:$(pwd)"
            echo "lib:$LD_LIBRARY_PATH"
            echo "args:$1,$2"
            echo "ready"
            while IFS= read -r line; do
                if [ "$line" = stop ]; then
                    echo stopped > shutdown
                    exit 0
                fi
                echo "got:$line"
            done
            """;

    @TempDir
    Path serverDir;

    @Test
    void startsInServerDirectoryWithLibraryPathAndArguments() throws Exception {
        try (BdsProcess process = start(SERVER, "--name", "test server")) {
            assertEquals("ready", process.awaitLine("ready"::equals, TIMEOUT));
            assertTrue(process.isAlive());
            assertEquals("dir:" + serverDir.toRealPath(), process.awaitLine(line -> line.startsWith("dir:"), TIMEOUT));
            assertEquals("lib:" + serverDir.toAbsolutePath(), process.awaitLine(line -> line.startsWith("lib:"), TIMEOUT));
            assertEquals("args:--name,test server", process.awaitLine(line -> line.startsWith("args:"), TIMEOUT));
        }
    }

    @Test
    void sendsCommandsAndReturnsFirstMatchSinceStart() throws Exception {
        try (BdsProcess process = start(SERVER)) {
            process.send("say hello");
            process.send("list");
            assertEquals("got:list", process.awaitLine("got:list"::equals, TIMEOUT));
            assertEquals("got:say hello", process.awaitLine(line -> line.startsWith("got:"), TIMEOUT));
        }
    }

    @Test
    void timesOutWhileServerIsAlive() throws Exception {
        try (BdsProcess process = start(SERVER)) {
            process.awaitLine("ready"::equals, TIMEOUT);
            assertThrows(TimeoutException.class, () -> process.awaitLine("missing"::equals, Duration.ofMillis(100)));
            assertTrue(process.isAlive());
        }
    }

    @Test
    void reportsExitBeforeMatch() throws Exception {
        try (BdsProcess process = start("echo failed\nexit 1\n")) {
            assertThrows(IllegalStateException.class, () -> process.awaitLine("ready"::equals, TIMEOUT));
        }
    }

    @Test
    void closesGracefullyTwice() throws Exception {
        BdsProcess process = start(SERVER);
        try (process) {
            process.awaitLine("ready"::equals, TIMEOUT);
            process.close();
            assertFalse(process.isAlive());
            assertEquals("stopped\n", Files.readString(serverDir.resolve("shutdown")));
        }
        assertFalse(process.isAlive());
    }

    @Test
    void killsUnresponsiveServerAndChild() throws Exception {
        BdsProcess process = start("""
                sleep 1000 &
                child=$!
                echo "child:$child"
                wait "$child"
                """);
        try (process) {
            String line = process.awaitLine(value -> value.startsWith("child:"), TIMEOUT);
            ProcessHandle child = ProcessHandle.of(Long.parseLong(line.substring("child:".length()))).orElseThrow();
            try {
                assertTrue(child.isAlive());
                process.close();
                assertFalse(process.isAlive());
                child.onExit().get(5, TimeUnit.SECONDS);
                assertFalse(child.isAlive());
            } finally {
                if (child.isAlive()) {
                    child.destroyForcibly();
                }
            }
        }
    }

    private BdsProcess start(String script, String... args) throws IOException {
        Path binary = Files.writeString(serverDir.resolve("bedrock_server"), "#!/bin/sh\n" + script);
        assertTrue(binary.toFile().setExecutable(true));
        return BdsProcess.start(serverDir, List.of(args));
    }
}
