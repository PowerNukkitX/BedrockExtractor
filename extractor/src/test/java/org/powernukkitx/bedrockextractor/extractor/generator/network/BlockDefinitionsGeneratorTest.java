package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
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
 * Verifies block definitions NBT sorting, pass through preservation, and missing packet failures.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BlockDefinitionsGeneratorTest {
    private static final String EXPECTED_PATH = "gamedata/block_definitions.nbt";

    @Test
    void pathMatchesSpecification() {
        assertEquals(EXPECTED_PATH, new BlockDefinitionsGenerator().path());
    }

    @Test
    void sortsEntriesByNameAndPreservesPassThroughCompoundsAndEndLists() throws Exception {
        NbtMap redShrubProps = NbtMap.builder()
                .putCompound("components", NbtMap.builder()
                        .putCompound("minecraft:collision_box", NbtMap.builder()
                                .putList("boxes", NbtType.END)
                                .putBoolean("enabled", false)
                                .build())
                        .putCompound("minecraft:replaceable", NbtMap.EMPTY)
                        .putCompound("minecraft:selection_box", NbtMap.builder()
                                .putBoolean("enabled", true)
                                .putList("origin", NbtType.FLOAT, -8.0f, 0.0f, -8.0f)
                                .putList("size", NbtType.FLOAT, 16.0f, 16.0f, 16.0f)
                                .build())
                        .build())
                .putInt("molangVersion", 13)
                .putCompound("vanilla_block_data", NbtMap.builder()
                        .putInt("block_id", 1403)
                        .putString("material", "plant")
                        .build())
                .build();

        NbtMap stairsProps = NbtMap.builder()
                .putList("blockTags", NbtType.STRING, "minecraft:is_pickaxe_item_destructible")
                .putCompound("components", NbtMap.builder()
                        .putCompound("minecraft:destructible_by_mining", NbtMap.builder()
                                .putFloat("value", 1.8f)
                                .build())
                        .putCompound("minecraft:support", NbtMap.builder()
                                .putString("shape", "stair")
                                .build())
                        .build())
                .putCompound("custom_order", NbtMap.builder()
                        .putInt("z_field", 1)
                        .putInt("a_field", 2)
                        .build())
                .putInt("molangVersion", 13)
                .putCompound("vanilla_block_data", NbtMap.builder()
                        .putInt("block_id", 1469)
                        .putString("material", "solid")
                        .build())
                .build();

        NbtMap doubleSlabProps = NbtMap.builder()
                .putList("blockTags", NbtType.STRING, "minecraft:is_pickaxe_item_destructible")
                .putInt("molangVersion", 13)
                .putCompound("vanilla_block_data", NbtMap.builder()
                        .putInt("block_id", 1489)
                        .putString("material", "solid")
                        .build())
                .build();

        // Arrival order matches block_id ascending, which disagrees with lexicographical name order
        StartGamePacket startGame = new StartGamePacket();
        startGame.getBlockProperties().add(new BlockPropertyData("minecraft:red_shrub", redShrubProps));
        startGame.getBlockProperties().add(new BlockPropertyData("minecraft:black_concrete_stairs", stairsProps));
        startGame.getBlockProperties().add(new BlockPropertyData("minecraft:black_concrete_double_slab", doubleSlabProps));

        BlockDefinitionsGenerator generator = new BlockDefinitionsGenerator();
        OutputFile output = generator.generate(contextWith(startGame));
        assertEquals(EXPECTED_PATH, output.path());

        NbtMap actual = readGzipNbt(output.content());
        NbtMap expected = NbtMap.builder()
                .putList("properties", NbtType.COMPOUND, List.of(
                        entry("minecraft:black_concrete_double_slab", doubleSlabProps),
                        entry("minecraft:black_concrete_stairs", stairsProps),
                        entry("minecraft:red_shrub", redShrubProps)
                ))
                .build();

        assertNbtExact(expected, actual);

        List<NbtMap> entries = actual.getList("properties", NbtType.COMPOUND);
        NbtMap collisionBox = entries.get(2)
                .getCompound("properties")
                .getCompound("components")
                .getCompound("minecraft:collision_box");
        NbtList<?> boxes = assertInstanceOf(NbtList.class, collisionBox.get("boxes"));
        assertEquals(NbtType.END, boxes.getType());
        assertEquals(0, boxes.size());
    }

    @Test
    void writesEmptyCompoundListWhenPacketHasNoBlockProperties() throws Exception {
        StartGamePacket startGame = new StartGamePacket();
        BlockDefinitionsGenerator generator = new BlockDefinitionsGenerator();
        OutputFile output = generator.generate(contextWith(startGame));

        NbtMap actual = readGzipNbt(output.content());
        NbtMap expected = NbtMap.builder()
                .putList("properties", NbtType.COMPOUND, List.of())
                .build();
        assertNbtExact(expected, actual);
    }

    @Test
    void throwsIOExceptionWhenCaptureOrStartGamePacketIsMissing() throws Exception {
        BlockDefinitionsGenerator generator = new BlockDefinitionsGenerator();
        assertThrows(IOException.class, () -> generator.generate(contextWithNullCapture()));

        GeneratorContext missingPacket = contextWithEmptyFixture();
        assertThrows(IOException.class, () -> generator.generate(missingPacket));
    }

    private static NbtMap entry(String name, NbtMap properties) {
        return NbtMap.builder()
                .putString("name", name)
                .putCompound("properties", properties)
                .build();
    }
}
