package org.powernukkitx.bedrockextractor.extractor.generator;

import org.powernukkitx.bedrockextractor.extractor.generator.biome.BiomeMappingGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.biome.BiomesGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.block.BlockColorGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.block.BlockPaletteGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.misc.CommandsGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.misc.DisconnectionErrorMessagingGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.misc.LevelSoundIdMapGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.BiomeDefinitionsGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.BlockDefinitionsGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.CreativeItemsGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.EntityIdentifiersGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.ItemComponentsGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.ItemPaletteGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.JigsawStructureDataGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.RecipesGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.TrimDataGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.network.VoxelShapesGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.script.EffectsGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.script.EnchantmentsGenerator;
import org.powernukkitx.bedrockextractor.extractor.generator.tag.TagsGenerator;

import java.util.List;

/**
 * Holds every registered output generator in a fixed order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class Generators {
    private Generators() {
    }

    public static List<Generator> all() {
        return List.of(
                new BiomeDefinitionsGenerator(),
                new BiomesGenerator(),
                new BlockColorGenerator(),
                new BlockDefinitionsGenerator(),
                new BlockPaletteGenerator(),
                TagsGenerator.blocks(),
                new CommandsGenerator(),
                new CreativeItemsGenerator(),
                new DisconnectionErrorMessagingGenerator(),
                new EffectsGenerator(),
                new EnchantmentsGenerator(),
                new EntityIdentifiersGenerator(),
                new ItemComponentsGenerator(),
                new ItemPaletteGenerator(),
                TagsGenerator.items(),
                new JigsawStructureDataGenerator(),
                new RecipesGenerator(),
                new TrimDataGenerator(),
                new VoxelShapesGenerator(),
                new BiomeMappingGenerator(),
                new LevelSoundIdMapGenerator()
        );
    }
}
