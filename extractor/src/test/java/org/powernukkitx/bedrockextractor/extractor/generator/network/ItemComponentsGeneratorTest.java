package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemVersion;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.assertNbtExact;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWith;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithEmptyFixture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithNullCapture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.readGzipNbt;

/**
 * Verifies item component filtering, arrival order, empty compound retention, and failure paths.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class ItemComponentsGeneratorTest {
    private static final String EXPECTED_PATH = "gamedata/item_components.nbt";

    @Test
    void pathMatchesSpecification() {
        assertEquals(EXPECTED_PATH, new ItemComponentsGenerator().path());
    }

    @Test
    void filtersItemsAndPreservesArrivalOrderEmptyCompoundsAndEndLists() throws Exception {
        NbtMap honeyBottleData = NbtMap.builder()
                .putCompound("components", NbtMap.builder()
                        .putCompound("minecraft:food", NbtMap.builder()
                                .putBoolean("can_always_eat", true)
                                .putInt("nutrition", 6)
                                .putList("on_use_range", NbtType.FLOAT, 8.0f, 8.0f, 8.0f)
                                .putList("remove_effects", NbtType.INT, 19)
                                .putFloat("saturation_modifier", 0.1f)
                                .putString("using_converts_to", "glass_bottle")
                                .build())
                        .putInt("minecraft:max_stack_size", 16)
                        .putInt("minecraft:use_duration", 40)
                        .build())
                .build();

        // Non alphabetical inner key order verifies verbatim pass through
        NbtMap cameraData = NbtMap.builder()
                .putCompound("components", NbtMap.builder()
                        .putCompound("minecraft:camera", NbtMap.EMPTY)
                        .putString("minecraft:block", "minecraft:camera")
                        .putInt("minecraft:use_duration", 32)
                        .build())
                .build();

        NbtMap bundleData = NbtMap.builder()
                .putCompound("components", NbtMap.builder()
                        .putList("item_tags", NbtType.END)
                        .putCompound("minecraft:max_stack_size", NbtMap.builder()
                                .putByte("value", (byte) 1)
                                .build())
                        .putCompound("minecraft:storage_item", NbtMap.builder()
                                .putBoolean("allow_nested_storage_items", true)
                                .putList("allowed_items", NbtType.END)
                                .putList("banned_items", NbtType.COMPOUND,
                                        NbtMap.builder().putString("name", "minecraft:shulker_box").build())
                                .putInt("max_slots", 64)
                                .build())
                        .build())
                .build();

        ItemComponentPacket packet = new ItemComponentPacket();
        packet.getItems().add(new SimpleItemDefinition("minecraft:stone", 1, ItemVersion.NONE, false, NbtMap.EMPTY));
        packet.getItems().add(new SimpleItemDefinition("minecraft:music_disc_otherside", 500, ItemVersion.NONE, true, NbtMap.EMPTY));
        packet.getItems().add(new SimpleItemDefinition("minecraft:honeycomb", 501, ItemVersion.LEGACY, false, NbtMap.EMPTY));
        packet.getItems().add(new SimpleItemDefinition("minecraft:honey_bottle", 502, ItemVersion.LEGACY, false, honeyBottleData));
        packet.getItems().add(new SimpleItemDefinition("minecraft:camera", 503, ItemVersion.LEGACY, false, cameraData));
        packet.getItems().add(new SimpleItemDefinition("minecraft:light_gray_bundle", 504, ItemVersion.DATA_DRIVEN, true, bundleData));
        packet.getItems().add(new SimpleItemDefinition("minecraft:dirt", 3, ItemVersion.LEGACY, false, null));
        packet.getItems().add(new SimpleItemDefinition("minecraft:coal", 263, ItemVersion.NONE, true, null));

        ItemComponentsGenerator generator = new ItemComponentsGenerator();
        OutputFile output = generator.generate(contextWith(packet));
        assertEquals(EXPECTED_PATH, output.path());

        NbtMap actual = readGzipNbt(output.content());
        NbtMap expected = NbtMap.builder()
                .putCompound("minecraft:music_disc_otherside", NbtMap.EMPTY)
                .putCompound("minecraft:honey_bottle", honeyBottleData)
                .putCompound("minecraft:camera", cameraData)
                .putCompound("minecraft:light_gray_bundle", bundleData)
                .putCompound("minecraft:coal", NbtMap.EMPTY)
                .build();

        assertNbtExact(expected, actual);

        NbtMap bundleComponents = actual.getCompound("minecraft:light_gray_bundle").getCompound("components");
        NbtList<?> itemTags = assertInstanceOf(NbtList.class, bundleComponents.get("item_tags"));
        NbtList<?> allowedItems = assertInstanceOf(NbtList.class, bundleComponents.getCompound("minecraft:storage_item").get("allowed_items"));
        assertEquals(NbtType.END, itemTags.getType());
        assertEquals(NbtType.END, allowedItems.getType());
    }

    @Test
    void writesEmptyRootCompoundWhenNoItemMatchesFilter() throws Exception {
        ItemComponentPacket packet = new ItemComponentPacket();
        packet.getItems().add(new SimpleItemDefinition("minecraft:stone", 1, ItemVersion.NONE, false, NbtMap.EMPTY));
        packet.getItems().add(new SimpleItemDefinition("minecraft:dirt", 2, ItemVersion.LEGACY, false, null));

        ItemComponentsGenerator generator = new ItemComponentsGenerator();
        OutputFile output = generator.generate(contextWith(packet));

        NbtMap actual = readGzipNbt(output.content());
        assertNbtExact(NbtMap.EMPTY, actual);
    }

    @Test
    void throwsIOExceptionWhenCaptureOrItemRegistryPacketIsMissing() throws Exception {
        ItemComponentsGenerator generator = new ItemComponentsGenerator();
        assertThrows(IOException.class, () -> generator.generate(contextWithNullCapture()));

        GeneratorContext missingPacket = contextWithEmptyFixture();
        assertThrows(IOException.class, () -> generator.generate(missingPacket));
    }
}
