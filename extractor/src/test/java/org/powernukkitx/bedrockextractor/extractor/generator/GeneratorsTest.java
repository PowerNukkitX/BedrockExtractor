package org.powernukkitx.bedrockextractor.extractor.generator;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks that every registered output generator appears once and in path order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class GeneratorsTest {
    private static final List<String> EXPECTED_PATHS = List.of(
            "gamedata/biome_definitions.nbt",
            "gamedata/biomes.json",
            "gamedata/block_color.json",
            "gamedata/block_definitions.nbt",
            "gamedata/block_palette.nbt",
            "gamedata/block_tags.json",
            "gamedata/commands.json",
            "gamedata/creative_items.json",
            "gamedata/disconnection_error_messaging.json",
            "gamedata/effects.json",
            "gamedata/enchantments.json",
            "gamedata/entity_identifiers.nbt",
            "gamedata/item_components.nbt",
            "gamedata/item_palette.json",
            "gamedata/item_tags.json",
            "gamedata/jigsaw_structure_data.nbt",
            "gamedata/recipes.json",
            "gamedata/trim_data.json",
            "gamedata/voxel_shapes.json",
            "mappings/biomes.json",
            "mappings/level_sound_id_map.json"
    );

    @Test
    void containsEveryPathExactlyOnceAndSortedByPath() {
        List<String> paths = Generators.all().stream().map(Generator::path).toList();

        assertEquals(EXPECTED_PATHS, paths);
        assertEquals(paths.size(), new HashSet<>(paths).size());

        List<String> sorted = new ArrayList<>(paths);
        sorted.sort(Comparator.naturalOrder());
        assertEquals(sorted, paths);
    }
}
