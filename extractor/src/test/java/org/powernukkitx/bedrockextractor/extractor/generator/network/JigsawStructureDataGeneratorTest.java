package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.assertNbtExact;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWith;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithEmptyFixture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithNullCapture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.readGzipNbt;

/**
 * Verifies jigsaw structure data NBT untouched pass through and failure handling.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class JigsawStructureDataGeneratorTest {
    private static final String EXPECTED_PATH = "gamedata/jigsaw_structure_data.nbt";

    @Test
    void pathMatchesSpecification() {
        assertEquals(EXPECTED_PATH, new JigsawStructureDataGenerator().path());
    }

    @Test
    void passesThroughJigsawStructureDataUntouchedIncludingEndListsAndPoolOrder() throws Exception {
        NbtMap abandonedCamp = NbtMap.builder()
                .putList("biome_filters", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putString("operator", "==")
                                .putString("test", "has_biome_tag")
                                .putString("value", "jungle")
                                .build()
                ))
                .putCompound("description", NbtMap.builder()
                        .putString("identifier", "minecraft:abandoned_camp_bamboo_jungle")
                        .build())
                .putInt("dimension_padding", 10)
                .putString("heightmap_projection", "world_surface")
                .putString("liquid_settings", "apply_waterlogging")
                .putByte("max_depth", (byte) 3)
                .putCompound("max_distance_from_center", NbtMap.builder()
                        .putInt("horizontal", 116)
                        .putInt("vertical", 116)
                        .build())
                .putList("pool_aliases", NbtType.END)
                .putCompound("start_height", NbtMap.builder()
                        .putString("type", "constant")
                        .putCompound("value", NbtMap.builder()
                                .putShort("absolute", (short) 0)
                                .build())
                        .build())
                .putString("start_jigsaw_name", "")
                .putString("start_pool", "minecraft:abandoned_camp/tent/bamboo_jungle")
                .putString("step", "surface_structures")
                .putString("terrain_adaptation", "beard_thin")
                .build();

        NbtMap trailRuins = NbtMap.builder()
                .putList("biome_filters", NbtType.COMPOUND, List.of())
                .putCompound("description", NbtMap.builder()
                        .putString("identifier", "minecraft:trail_ruins")
                        .build())
                .putByte("max_depth", (byte) 7)
                .putList("pool_aliases", NbtType.END)
                .putString("step", "underground_structures")
                .putString("terrain_adaptation", "bury")
                .build();

        NbtMap processorList = NbtMap.builder()
                .putCompound("description", NbtMap.builder()
                        .putString("identifier", "minecraft:trail_ruins_roads")
                        .build())
                .putList("processors", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putString("processor_type", "minecraft:rule")
                                .putList("rules", NbtType.COMPOUND, List.of(
                                        NbtMap.builder()
                                                .putCompound("input_predicate", NbtMap.builder()
                                                        .putString("block", "minecraft:gravel")
                                                        .putString("predicate_type", "minecraft:random_block_match")
                                                        .putFloat("probability", 0.25f)
                                                        .build())
                                                .putCompound("location_predicate", NbtMap.builder()
                                                        .putString("predicate_type", "minecraft:always_true")
                                                        .build())
                                                .putCompound("output_state", NbtMap.builder()
                                                        .putString("name", "minecraft:suspicious_gravel")
                                                        .putCompound("states", NbtMap.EMPTY)
                                                        .build())
                                                .build()
                                ))
                                .build()
                ))
                .build();

        NbtMap structureSet = NbtMap.builder()
                .putCompound("description", NbtMap.builder()
                        .putString("identifier", "minecraft:abandoned_camp")
                        .build())
                .putCompound("placement", NbtMap.builder()
                        .putInt("salt", 91231127)
                        .putShort("separation", (short) 8)
                        .putShort("spacing", (short) 37)
                        .putString("spread_type", "linear")
                        .putString("type", "minecraft:random_spread")
                        .build())
                .putList("structures", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putString("structure", "minecraft:abandoned_camp_bamboo_jungle")
                                .putByte("weight", (byte) 1)
                                .build()
                ))
                .build();

        // Non alphabetical pool order and key order confirm zero transformation
        NbtMap villagePool = NbtMap.builder()
                .putCompound("description", NbtMap.builder()
                        .putString("identifier", "minecraft:village/plains/houses")
                        .build())
                .putList("elements", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putCompound("element", NbtMap.builder()
                                        .putString("z_order_check", "first")
                                        .putString("a_order_check", "second")
                                        .putString("element_type", "minecraft:single_pool_element")
                                        .putString("location", "village/plains/houses/plains_small_house_1")
                                        .putString("processors", "minecraft:empty")
                                        .putString("projection", "rigid")
                                        .build())
                                .putByte("weight", (byte) 2)
                                .build()
                ))
                .putString("fallback", "minecraft:empty")
                .build();

        NbtMap campPool = NbtMap.builder()
                .putCompound("description", NbtMap.builder()
                        .putString("identifier", "minecraft:abandoned_camp/trees/acacia")
                        .build())
                .putList("elements", NbtType.COMPOUND, List.of(
                        NbtMap.builder()
                                .putCompound("element", NbtMap.builder()
                                        .putString("element_type", "minecraft:feature_pool_element")
                                        .putString("feature", "minecraft:savanna_tree_feature")
                                        .build())
                                .putByte("weight", (byte) 1)
                                .build()
                ))
                .putString("fallback", "minecraft:empty")
                .build();

        NbtMap tag = NbtMap.builder()
                .putList("jigsaws", NbtType.COMPOUND, List.of(abandonedCamp, trailRuins))
                .putList("processors", NbtType.COMPOUND, List.of(processorList))
                .putList("structure_sets", NbtType.COMPOUND, List.of(structureSet))
                .putList("template_pools", NbtType.COMPOUND, List.of(villagePool, campPool))
                .build();

        JigsawStructureDataPacket packet = new JigsawStructureDataPacket();
        packet.setJigsawStructureDataTag(tag);

        JigsawStructureDataGenerator generator = new JigsawStructureDataGenerator();
        OutputFile output = generator.generate(contextWith(packet));
        assertEquals(EXPECTED_PATH, output.path());

        NbtMap actual = readGzipNbt(output.content());
        assertNbtExact(tag, actual);

        NbtList<?> poolAliases = assertInstanceOf(
                NbtList.class,
                actual.getList("jigsaws", NbtType.COMPOUND).get(0).get("pool_aliases")
        );
        assertEquals(NbtType.END, poolAliases.getType());
        assertEquals(0, poolAliases.size());
    }

    @Test
    void throwsIOExceptionWhenCapturePacketOrTagIsNull() throws Exception {
        JigsawStructureDataGenerator generator = new JigsawStructureDataGenerator();
        assertThrows(IOException.class, () -> generator.generate(contextWithNullCapture()));

        GeneratorContext missingPacket = contextWithEmptyFixture();
        assertThrows(IOException.class, () -> generator.generate(missingPacket));

        JigsawStructureDataPacket nullPayload = new JigsawStructureDataPacket();
        nullPayload.setJigsawStructureDataTag(null);
        assertThrows(IOException.class, () -> generator.generate(contextWith(nullPayload)));
    }
}
