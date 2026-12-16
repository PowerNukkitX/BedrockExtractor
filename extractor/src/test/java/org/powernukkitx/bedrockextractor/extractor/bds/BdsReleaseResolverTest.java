package org.powernukkitx.bedrockextractor.extractor.bds;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.URI;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks Linux release selection from the download links response.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BdsReleaseResolverTest {
    @Test
    void resolvesLinuxChannels() throws IOException {
        String json;
        try (var input = getClass().getResourceAsStream("/bds/download_links.json")) {
            json = new String(input.readAllBytes(), UTF_8);
        }
        URI base = URI.create("https://www.minecraft.net/bedrockdedicatedserver/");
        assertEquals(new BdsRelease("1.26.71.1", base.resolve("bin-linux/bedrock-server-1.26.71.1.zip")),
                BdsReleaseResolver.parse(json, Channel.STABLE));
        assertEquals(new BdsRelease("1.27.0.22", base.resolve("bin-linux-preview/bedrock-server-1.27.0.22.zip")),
                BdsReleaseResolver.parse(json, Channel.PREVIEW));
    }

    @Test
    void rejectsMissingChannel() {
        String stable = stableLink("bedrock-server-1.26.71.1.zip");
        assertThrows(IllegalStateException.class, () -> BdsReleaseResolver.parse(stable, Channel.PREVIEW));
    }

    @Test
    void rejectsMalformedJson() {
        assertThrows(IllegalStateException.class, () -> BdsReleaseResolver.parse("{", Channel.STABLE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"server-1.26.71.1.zip", "bedrock-server-latest.zip", "bedrock-server-1.26.71.1.zip.bak"})
    void rejectsInvalidFileNames(String fileName) {
        assertThrows(IllegalStateException.class, () -> BdsReleaseResolver.parse(stableLink(fileName), Channel.STABLE));
    }

    private static String stableLink(String fileName) {
        return """
                {"result":{"links":[
                  {"downloadType":"serverBedrockLinux","downloadUrl":"https://example.org/%s"}
                ]}}
                """.formatted(fileName);
    }
}
