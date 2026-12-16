package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleBlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemCategory;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemGroup;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemVersion;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;

import java.io.IOException;
import java.net.URI;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks creative inventory group and item ordering, optional fields, NBT encoding and error paths.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class CreativeItemsGeneratorTest {
    private static final int PROTOCOL = Bedrock_v2225.CODEC.getProtocolVersion();
    private static final int BLOCK_VERSION = 18168865;

    private final CreativeItemsGenerator generator = new CreativeItemsGenerator();

    @Test
    void reproducesVerbatimSamplesAndPreservesPacketOrder() throws IOException {
        BlockState oakPlanksState = new BlockState("minecraft:oak_planks", NbtMap.EMPTY, BLOCK_VERSION);
        BlockPalette palette = new BlockPalette(List.of(oakPlanksState));
        int oakPlanksBlockId = StateHash.of(oakPlanksState);

        SimpleItemDefinition oakPlanksDef = itemDef("minecraft:oak_planks", 5);
        SimpleItemDefinition enchantedBookDef = itemDef("minecraft:enchanted_book", 403);
        SimpleItemDefinition arrowDef = itemDef("minecraft:arrow", 301);
        SimpleItemDefinition bannerDef = itemDef("minecraft:banner", 567);

        ItemData oakPlanksItem = ItemData.builder()
                .definition(oakPlanksDef)
                .count(1)
                .damage(0)
                .tag(NbtMap.EMPTY)
                .blockDefinition(new SimpleBlockDefinition("minecraft:oak_planks", oakPlanksBlockId, NbtMap.EMPTY))
                .build();

        NbtMap unsortedEnchTag = NbtMap.builder()
                .putList("ench", NbtType.COMPOUND, NbtMap.builder()
                        .putShort("lvl", (short) 1)
                        .putShort("id", (short) 0)
                        .build())
                .build();
        ItemData enchantedBookIcon = ItemData.builder()
                .definition(enchantedBookDef)
                .count(1)
                .tag(unsortedEnchTag)
                .build();

        ItemData arrowItem = ItemData.builder()
                .definition(arrowDef)
                .count(1)
                .damage(6)
                .blockDefinition(new SimpleBlockDefinition("minecraft:air", 0, NbtMap.EMPTY))
                .build();

        ItemData bannerItem = ItemData.builder()
                .definition(bannerDef)
                .count(1)
                .damage(8)
                .tag(NbtMap.builder().putInt("Type", 0).build())
                .build();

        CreativeContentPacket packet = new CreativeContentPacket();
        packet.getGroups().add(new CreativeItemGroup(CreativeItemCategory.CONSTRUCTION, "itemGroup.name.planks", oakPlanksItem));
        packet.getGroups().add(new CreativeItemGroup(CreativeItemCategory.CONSTRUCTION, "", ItemData.AIR));
        packet.getGroups().add(new CreativeItemGroup(CreativeItemCategory.ITEMS, "itemGroup.name.enchantedBook", enchantedBookIcon));

        packet.getContents().add(new CreativeItemData(oakPlanksItem, 1, 0));
        packet.getContents().add(new CreativeItemData(arrowItem, 2, 63));
        packet.getContents().add(new CreativeItemData(bannerItem, 3, 116));

        OutputFile file = generator.generate(context(captureWith(packet), palette));

        String expected = """
                {
                  "groups": [
                    {
                      "creative_category": 1,
                      "name": "itemGroup.name.planks",
                      "icon": {
                        "id": "minecraft:oak_planks",
                        "block_state_b64": "CgAAAwoAbmV0d29ya19pZLYai3IECQBuYW1lX2hhc2ilMDLR92rQ4wgEAG5hbWUUAG1pbmVjcmFmdDpvYWtfcGxhbmtzAwcAdmVyc2lvbiE8FQEKBgBzdGF0ZXMAAA=="
                      }
                    },
                    {
                      "creative_category": 1,
                      "name": "",
                      "icon": {
                        "id": "minecraft:empty"
                      }
                    },
                    {
                      "creative_category": 4,
                      "name": "itemGroup.name.enchantedBook",
                      "icon": {
                        "id": "minecraft:enchanted_book",
                        "nbt_b64": "CgAACQQAZW5jaAoBAAAAAgIAaWQAAAIDAGx2bAEAAAA="
                      }
                    }
                  ],
                  "items": [
                    {
                      "id": "minecraft:oak_planks",
                      "block_state_b64": "CgAAAwoAbmV0d29ya19pZLYai3IECQBuYW1lX2hhc2ilMDLR92rQ4wgEAG5hbWUUAG1pbmVjcmFmdDpvYWtfcGxhbmtzAwcAdmVyc2lvbiE8FQEKBgBzdGF0ZXMAAA==",
                      "group_index": 0
                    },
                    {
                      "id": "minecraft:arrow",
                      "damage": 6,
                      "group_index": 63
                    },
                    {
                      "id": "minecraft:banner",
                      "damage": 8,
                      "nbt_b64": "CgAAAwQAVHlwZQAAAAAA",
                      "group_index": 116
                    }
                  ]
                }
                """;
        assertEquals("gamedata/creative_items.json", generator.path());
        assertEquals("gamedata/creative_items.json", file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void handlesRecursiveTagSortingEmptyTagsZeroBlockIdsAndUnsortedOrder() throws IOException {
        SimpleItemDefinition fireworkStarDef = itemDef("minecraft:firework_star", 520);
        SimpleItemDefinition appleDef = itemDef("minecraft:apple", 260);
        SimpleItemDefinition airDef = itemDef("minecraft:air", 0);

        NbtMap nestedUnsorted = NbtMap.builder()
                .putInt("customColor", -8337633)
                .putCompound("FireworksItem", NbtMap.builder()
                        .putByte("FireworkType", (byte) 0)
                        .putByte("FireworkTrail", (byte) 0)
                        .putByte("FireworkFlicker", (byte) 0)
                        .putByteArray("FireworkFade", new byte[0])
                        .putByteArray("FireworkColor", new byte[]{10})
                        .build())
                .build();

        ItemData fireworkStar = ItemData.builder()
                .definition(fireworkStarDef)
                .count(1)
                .damage(10)
                .tag(nestedUnsorted)
                .build();
        ItemData plainApple = ItemData.builder()
                .definition(appleDef)
                .count(1)
                .damage(0)
                .tag(NbtMap.EMPTY)
                .blockDefinition(new SimpleBlockDefinition("minecraft:air", 0, NbtMap.EMPTY))
                .build();
        ItemData zeroIdIcon = ItemData.builder()
                .definition(airDef)
                .count(1)
                .build();

        CreativeContentPacket packet = new CreativeContentPacket();
        packet.getGroups().add(new CreativeItemGroup(CreativeItemCategory.ITEMS, "z_last", null));
        packet.getGroups().add(new CreativeItemGroup(CreativeItemCategory.NATURE, "a_first", zeroIdIcon));

        packet.getContents().add(new CreativeItemData(fireworkStar, 1, 1));
        packet.getContents().add(new CreativeItemData(plainApple, 2, 0));

        OutputFile file = generator.generate(context(captureWith(packet), new BlockPalette(List.of())));

        String expected = """
                {
                  "groups": [
                    {
                      "creative_category": 4,
                      "name": "z_last",
                      "icon": {
                        "id": "minecraft:empty"
                      }
                    },
                    {
                      "creative_category": 2,
                      "name": "a_first",
                      "icon": {
                        "id": "minecraft:empty"
                      }
                    }
                  ],
                  "items": [
                    {
                      "id": "minecraft:firework_star",
                      "damage": 10,
                      "nbt_b64": "CgAACg0ARmlyZXdvcmtzSXRlbQcNAEZpcmV3b3JrQ29sb3IBAAAACgcMAEZpcmV3b3JrRmFkZQAAAAABDwBGaXJld29ya0ZsaWNrZXIAAQ0ARmlyZXdvcmtUcmFpbAABDABGaXJld29ya1R5cGUAAAMLAGN1c3RvbUNvbG9yH8eA/wA=",
                      "group_index": 1
                    },
                    {
                      "id": "minecraft:apple",
                      "group_index": 0
                    }
                  ]
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionOnUnknownBlockRuntimeId() {
        SimpleItemDefinition stoneDef = itemDef("minecraft:stone", 1);
        ItemData unknownBlock = ItemData.builder()
                .definition(stoneDef)
                .count(1)
                .blockDefinition(new SimpleBlockDefinition("minecraft:stone", 424242, NbtMap.EMPTY))
                .build();

        CreativeContentPacket badItemPacket = new CreativeContentPacket();
        badItemPacket.getContents().add(new CreativeItemData(unknownBlock, 1, 0));

        IOException itemError = assertThrows(IOException.class, () ->
                generator.generate(context(captureWith(badItemPacket), new BlockPalette(List.of()))));
        assertNotNull(itemError.getMessage());
        assertTrue(itemError.getMessage().contains("424242"), itemError::getMessage);

        CreativeContentPacket badIconPacket = new CreativeContentPacket();
        badIconPacket.getGroups().add(new CreativeItemGroup(CreativeItemCategory.CONSTRUCTION, "stones", unknownBlock));

        IOException iconError = assertThrows(IOException.class, () ->
                generator.generate(context(captureWith(badIconPacket), null)));
        assertNotNull(iconError.getMessage());
        assertTrue(iconError.getMessage().contains("424242"), iconError::getMessage);
    }

    @Test
    void throwsIoExceptionWhenCaptureIsMissing() {
        assertThrows(IOException.class, () -> generator.generate(context(null, new BlockPalette(List.of()))));
    }

    private static SimpleItemDefinition itemDef(String id, int runtimeId) {
        return new SimpleItemDefinition(id, runtimeId, ItemVersion.NONE, false, NbtMap.EMPTY);
    }

    private static PacketCapture captureWith(CreativeContentPacket creative) {
        return PacketCapture.builder(PROTOCOL)
                .accept(new StartGamePacket())
                .accept(new ItemComponentPacket())
                .accept(creative)
                .accept(new CraftingDataPacket())
                .accept(new BiomeDefinitionListPacket())
                .accept(new AvailableEntityIdentifiersPacket())
                .accept(new TrimDataPacket())
                .accept(new VoxelShapesPacket())
                .accept(new JigsawStructureDataPacket())
                .accept(new AvailableCommandsPacket())
                .build();
    }

    private static GeneratorContext context(PacketCapture capture, BlockPalette palette) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                PROTOCOL, null, List.of(), List.of(), List.of(), null, capture, palette);
    }
}
