package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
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
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.generator.Generators;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks item palette sorting, field mapping, JSON layout and missing packet errors.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class ItemPaletteGeneratorTest {
    private static final String OUTPUT_PATH = "gamedata/item_palette.json";
    private static final int PROTOCOL = Bedrock_v2225.CODEC.getProtocolVersion();

    private final ItemPaletteGenerator generator = new ItemPaletteGenerator();

    @Test
    void registeredInGeneratorsWithExactPath() {
        assertEquals(OUTPUT_PATH, generator.path());

        List<Generator> matches = Generators.all().stream()
                .filter(ItemPaletteGenerator.class::isInstance)
                .toList();
        assertEquals(1, matches.size());
        assertEquals(OUTPUT_PATH, matches.getFirst().path());
    }

    @Test
    void reproducesVerbatimSamplesSortedByNameAndOmitsComponentData() throws Exception {
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        itemRegistry.getItems().add(new SimpleItemDefinition(
                "minecraft:baked_potato",
                281,
                ItemVersion.LEGACY,
                false,
                NbtMap.builder().putString("ignored", "legacy_data").build()));
        itemRegistry.getItems().add(new SimpleItemDefinition(
                "minecraft:apple",
                886,
                ItemVersion.DATA_DRIVEN,
                true,
                NbtMap.builder().putInt("nutrition", 4).build()));
        itemRegistry.getItems().add(new SimpleItemDefinition(
                "minecraft:acacia_boat",
                382,
                ItemVersion.NONE,
                false,
                NbtMap.EMPTY));

        OutputFile file = generator.generate(context(captureWith(itemRegistry)));

        String expected = """
                {
                  "items": [
                    {
                      "name": "minecraft:acacia_boat",
                      "id": 382,
                      "version": 2,
                      "component_based": false
                    },
                    {
                      "name": "minecraft:apple",
                      "id": 886,
                      "version": 1,
                      "component_based": true
                    },
                    {
                      "name": "minecraft:baked_potato",
                      "id": 281,
                      "version": 0,
                      "component_based": false
                    }
                  ]
                }
                """;
        assertEquals(OUTPUT_PATH, file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void sortsAsciiNamesIncludingNegativeIdsDottedAliasesAndIndependentFlags() throws Exception {
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        itemRegistry.getItems().add(new SimpleItemDefinition(
                "minecraft:item_frame", 515, ItemVersion.NONE, true, NbtMap.EMPTY));
        itemRegistry.getItems().add(new SimpleItemDefinition(
                "minecraft:item.bed", -1246, ItemVersion.LEGACY, true, NbtMap.EMPTY));
        itemRegistry.getItems().add(new SimpleItemDefinition(
                "minecraft:iron_ingot", 307, ItemVersion.DATA_DRIVEN, false, NbtMap.EMPTY));
        itemRegistry.getItems().add(new SimpleItemDefinition(
                "minecraft:air", 0, ItemVersion.NONE, false, NbtMap.EMPTY));

        OutputFile file = generator.generate(context(captureWith(itemRegistry)));

        String expected = """
                {
                  "items": [
                    {
                      "name": "minecraft:air",
                      "id": 0,
                      "version": 2,
                      "component_based": false
                    },
                    {
                      "name": "minecraft:iron_ingot",
                      "id": 307,
                      "version": 1,
                      "component_based": false
                    },
                    {
                      "name": "minecraft:item.bed",
                      "id": -1246,
                      "version": 0,
                      "component_based": true
                    },
                    {
                      "name": "minecraft:item_frame",
                      "id": 515,
                      "version": 2,
                      "component_based": true
                    }
                  ]
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void writesInlineEmptyArrayWhenRegistryHasNoItems() throws Exception {
        OutputFile file = generator.generate(context(captureWith(new ItemComponentPacket())));

        String expected = """
                {
                  "items": []
                }
                """;
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionWhenCaptureOrItemRegistryIsMissing() throws Exception {
        assertThrows(IOException.class, () -> generator.generate(context(null)));

        PacketCapture emptyCapture = PacketCapture.fromFixture(emptyFixture(PROTOCOL));
        assertThrows(IOException.class, () -> generator.generate(context(emptyCapture)));
    }

    private static PacketCapture captureWith(ItemComponentPacket itemRegistry) {
        return PacketCapture.builder(PROTOCOL)
                .accept(new StartGamePacket())
                .accept(itemRegistry)
                .accept(new CreativeContentPacket())
                .accept(new CraftingDataPacket())
                .accept(new BiomeDefinitionListPacket())
                .accept(new AvailableEntityIdentifiersPacket())
                .accept(new TrimDataPacket())
                .accept(new VoxelShapesPacket())
                .accept(new JigsawStructureDataPacket())
                .accept(new AvailableCommandsPacket())
                .build();
    }

    private static GeneratorContext context(PacketCapture capture) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                PROTOCOL, null, List.of(), List.of(), List.of(), null, capture, new BlockPalette(List.of()));
    }

    private static byte[] emptyFixture(int protocolVersion) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeInt(protocolVersion);
            out.writeInt(0);
        }
        return raw.toByteArray();
    }
}
