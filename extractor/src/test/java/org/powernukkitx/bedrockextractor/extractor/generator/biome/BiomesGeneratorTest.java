package org.powernukkitx.bedrockextractor.extractor.generator.biome;

import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsBiomes;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Path;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks biome ordering by numeric id, namespace normalization, exact bytes and duplicate errors.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BiomesGeneratorTest {
    private final BiomesGenerator generator = new BiomesGenerator();

    @Test
    void sortsByNumericIdAddsMinecraftPrefixAndWritesExactBytes() throws IOException {
        List<DocBiome> biomes = List.of(
                new DocBiome("ice_caves", 196),
                new DocBiome("minecraft:plains", 1),
                new DocBiome("bamboo_jungle", 48),
                new DocBiome("minecraft:ocean", 0),
                new DocBiome("custom:meadow", 500)
        );

        OutputFile file = generator.generate(context(biomes));

        String expected = """
                {
                  "minecraft:ocean": 0,
                  "minecraft:plains": 1,
                  "minecraft:bamboo_jungle": 48,
                  "minecraft:ice_caves": 196,
                  "custom:meadow": 500
                }
                """;
        assertEquals("gamedata/biomes.json", generator.path());
        assertEquals("gamedata/biomes.json", file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void generatesExactJsonFromDocsFixture() throws IOException, URISyntaxException {
        URL resource = BiomesGeneratorTest.class.getResource("/docs/mojang-biomes.json");
        assertNotNull(resource);
        List<DocBiome> biomes = DocsBiomes.load(Path.of(resource.toURI()).getParent());

        OutputFile file = generator.generate(context(biomes));

        String expected = """
                {
                  "minecraft:ocean": 0,
                  "minecraft:plains": 1,
                  "minecraft:bamboo_jungle": 48,
                  "minecraft:pale_garden": 193
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionOnDuplicateIdOrDuplicateName() {
        assertThrows(IOException.class, () -> generator.generate(context(List.of(
                new DocBiome("minecraft:ocean", 0),
                new DocBiome("minecraft:plains", 0)))));

        assertThrows(IOException.class, () -> generator.generate(context(List.of(
                new DocBiome("minecraft:plains", 1),
                new DocBiome("minecraft:plains", 2)))));

        assertThrows(IOException.class, () -> generator.generate(context(List.of(
                new DocBiome("plains", 1),
                new DocBiome("minecraft:plains", 2)))));
    }

    @Test
    void throwsIoExceptionWhenDocBiomesIsEmpty() {
        assertThrows(IOException.class, () -> generator.generate(context(List.of())));
    }

    private static GeneratorContext context(List<DocBiome> biomes) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, null, List.of(), biomes, List.of(), null, null, null);
    }
}
