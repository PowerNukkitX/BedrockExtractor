package org.powernukkitx.bedrockextractor.verification;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Joins a live server and checks a generated output directory against what it sends.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
@Tag("live")
@Timeout(300)
class LiveVerifierIT {

    @Test
    void generatedOutputMatchesLiveServer() throws Exception {
        String bdsDir = System.getProperty("bds.dir");
        String outputDir = System.getProperty("verify.output");
        assertNotNull(bdsDir, "Set -Dbds.dir to an installed server directory");
        assertNotNull(outputDir, "Set -Dverify.output to a generated output directory");
        Path server = Path.of(bdsDir);
        Path output = Path.of(outputDir);
        assertTrue(Files.isRegularFile(server.resolve("server.properties")), "Missing server.properties in " + server);
        assertTrue(Files.isDirectory(output.resolve("gamedata")), "Missing gamedata in " + output);

        byte[] properties = Files.readAllBytes(server.resolve("server.properties"));
        List<CheckResult> results;
        try {
            results = LiveVerifier.run(server, output);
        } finally {
            Files.write(server.resolve("server.properties"), properties);
        }

        assertEquals(List.of("live-creative-blocks", "live-items"), results.stream().map(CheckResult::name).toList());
        for (CheckResult result : results) {
            assertTrue(result.passed(), result.name() + " " + result.detail());
        }
    }
}
