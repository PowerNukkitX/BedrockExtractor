package org.powernukkitx.bedrockextractor.extractor.source.docs.reader;

import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocProperty;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.PropertyType;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks vanilla module data and errors reported for invalid modules.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class DocsModulesTest {
    @Test
    void resolvesTypedBlockPropertiesInModuleOrder() throws URISyntaxException {
        assertEquals(List.of(
                new DocBlock("minecraft:acacia_button", List.of(
                        new DocProperty("button_pressed_bit", PropertyType.BOOL, List.of(false, true)),
                        new DocProperty("facing_direction", PropertyType.INT, List.of(0, 1, 2, 3, 4, 5)))),
                new DocBlock("minecraft:air", List.of()),
                new DocBlock("minecraft:stone", List.of()),
                new DocBlock("minecraft:torch", List.of(
                        new DocProperty("torch_facing_direction", PropertyType.STRING,
                                List.of("unknown", "west", "east", "north", "south", "top")))),
                new DocBlock("minecraft:wheat", List.of(
                        new DocProperty("growth", PropertyType.INT, List.of(0, 1, 2, 3, 4, 5, 6, 7))))
        ), DocsBlocks.load(modules()));
    }

    @Test
    void readsBiomeIds() throws URISyntaxException {
        assertEquals(List.of(
                new DocBiome("minecraft:bamboo_jungle", 48),
                new DocBiome("minecraft:ocean", 0),
                new DocBiome("minecraft:pale_garden", 193),
                new DocBiome("minecraft:plains", 1)
        ), DocsBiomes.load(modules()));
    }

    @Test
    void readsItemNames() throws URISyntaxException {
        assertEquals(List.of("minecraft:acacia_boat", "minecraft:diamond_sword", "minecraft:stick", "minecraft:stone"),
                DocsItems.load(modules()));
    }

    @Test
    void namesMissingFiles(@TempDir Path temp) {
        assertModuleError("mojang-blocks.json", () -> DocsBlocks.load(temp));
        assertModuleError("mojang-biomes.json", () -> DocsBiomes.load(temp));
        assertModuleError("mojang-items.json", () -> DocsItems.load(temp));
    }

    @Test
    void namesMalformedFiles(@TempDir Path temp) throws IOException {
        Files.writeString(temp.resolve("mojang-blocks.json"), "{");
        Files.writeString(temp.resolve("mojang-biomes.json"), "{");
        Files.writeString(temp.resolve("mojang-items.json"), "{");
        assertModuleError("mojang-blocks.json", () -> DocsBlocks.load(temp));
        assertModuleError("mojang-biomes.json", () -> DocsBiomes.load(temp));
        assertModuleError("mojang-items.json", () -> DocsItems.load(temp));
    }

    @Test
    void rejectsUndefinedBlockProperty(@TempDir Path temp) throws IOException {
        Files.writeString(temp.resolve("mojang-blocks.json"), """
                {
                  "block_properties": [],
                  "data_items": [{
                    "name": "minecraft:wheat",
                    "properties": [{"name": "growth"}],
                    "raw_id": 59,
                    "serialization_id": "tile.wheat"
                  }]
                }
                """);
        assertModuleError("mojang-blocks.json", () -> DocsBlocks.load(temp));
    }

    private static void assertModuleError(String file, Executable load) {
        IllegalStateException error = assertThrows(IllegalStateException.class, load);
        assertTrue(error.getMessage().contains(file), error::getMessage);
    }

    private static Path modules() throws URISyntaxException {
        return Path.of(DocsModulesTest.class.getResource("/docs/mojang-blocks.json").toURI()).getParent();
    }
}
