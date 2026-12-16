package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.TrimMaterial;
import org.cloudburstmc.protocol.bedrock.data.TrimPattern;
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
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies trim data JSON structure, sorting, raw UTF 8 section signs, and missing packet handling.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class TrimDataGeneratorTest {
    private static final int PROTOCOL = Bedrock_v2259.CODEC.getProtocolVersion();
    private static final BdsRelease RELEASE = new BdsRelease(
            "1.26.71.1",
            URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")
    );

    @Test
    void reportsExpectedPath() {
        assertEquals("gamedata/trim_data.json", new TrimDataGenerator().path());
    }

    @Test
    void writesSortedPrettyJsonWithRawUtf8SectionSign() throws Exception {
        TrimDataPacket packet = new TrimDataPacket();
        packet.getPatterns().add(new TrimPattern("minecraft:wild_armor_trim_smithing_template", "wild"));
        packet.getPatterns().add(new TrimPattern("minecraft:bolt_armor_trim_smithing_template", "bolt"));
        packet.getPatterns().add(new TrimPattern("minecraft:dune_armor_trim_smithing_template", "dune"));
        packet.getPatterns().add(new TrimPattern("minecraft:coast_armor_trim_smithing_template", "coast"));
        packet.getMaterials().add(new TrimMaterial("redstone", "\u00a7m", "minecraft:redstone"));
        packet.getMaterials().add(new TrimMaterial("amethyst", "\u00a7u", "minecraft:amethyst_shard"));
        packet.getMaterials().add(new TrimMaterial("diamond", "\u00a7s", "minecraft:diamond"));
        packet.getMaterials().add(new TrimMaterial("copper", "\u00a7n", "minecraft:copper_ingot"));

        OutputFile output = new TrimDataGenerator().generate(contextWith(packet));

        String expected = """
                {
                  "patterns": [
                    {
                      "itemName": "minecraft:bolt_armor_trim_smithing_template",
                      "patternId": "bolt"
                    },
                    {
                      "itemName": "minecraft:coast_armor_trim_smithing_template",
                      "patternId": "coast"
                    },
                    {
                      "itemName": "minecraft:dune_armor_trim_smithing_template",
                      "patternId": "dune"
                    },
                    {
                      "itemName": "minecraft:wild_armor_trim_smithing_template",
                      "patternId": "wild"
                    }
                  ],
                  "materials": [
                    {
                      "materialId": "amethyst",
                      "color": "§u",
                      "itemName": "minecraft:amethyst_shard"
                    },
                    {
                      "materialId": "copper",
                      "color": "§n",
                      "itemName": "minecraft:copper_ingot"
                    },
                    {
                      "materialId": "diamond",
                      "color": "§s",
                      "itemName": "minecraft:diamond"
                    },
                    {
                      "materialId": "redstone",
                      "color": "§m",
                      "itemName": "minecraft:redstone"
                    }
                  ]
                }
                """;
        byte[] content = output.content();
        String text = new String(content, StandardCharsets.UTF_8);

        assertEquals("gamedata/trim_data.json", output.path());
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), content);
        assertTrue(containsSequence(content, new byte[]{(byte) 0xC2, (byte) 0xA7}));
        assertFalse(text.contains("\\u00a7"));
        assertFalse(text.contains("\\u00A7"));
        assertFalse(text.contains("\r"));
        assertTrue(text.endsWith("\n"));
    }

    @Test
    void sortsEntriesByCodepointOrder() throws Exception {
        TrimDataPacket packet = new TrimDataPacket();
        packet.getPatterns().add(new TrimPattern("minecraft:p2_template", "p2"));
        packet.getPatterns().add(new TrimPattern("minecraft:ab_template", "ab"));
        packet.getPatterns().add(new TrimPattern("minecraft:a_b_template", "a_b"));
        packet.getPatterns().add(new TrimPattern("minecraft:p10_template", "p10"));
        packet.getMaterials().add(new TrimMaterial("m2", "§b", "minecraft:m2_item"));
        packet.getMaterials().add(new TrimMaterial("ma", "§a", "minecraft:ma_item"));
        packet.getMaterials().add(new TrimMaterial("m_1", "§z", "minecraft:m_1_item"));
        packet.getMaterials().add(new TrimMaterial("m10", "§c", "minecraft:m10_item"));

        OutputFile output = new TrimDataGenerator().generate(contextWith(packet));

        String expected = """
                {
                  "patterns": [
                    {
                      "itemName": "minecraft:a_b_template",
                      "patternId": "a_b"
                    },
                    {
                      "itemName": "minecraft:ab_template",
                      "patternId": "ab"
                    },
                    {
                      "itemName": "minecraft:p10_template",
                      "patternId": "p10"
                    },
                    {
                      "itemName": "minecraft:p2_template",
                      "patternId": "p2"
                    }
                  ],
                  "materials": [
                    {
                      "materialId": "m10",
                      "color": "§c",
                      "itemName": "minecraft:m10_item"
                    },
                    {
                      "materialId": "m2",
                      "color": "§b",
                      "itemName": "minecraft:m2_item"
                    },
                    {
                      "materialId": "m_1",
                      "color": "§z",
                      "itemName": "minecraft:m_1_item"
                    },
                    {
                      "materialId": "ma",
                      "color": "§a",
                      "itemName": "minecraft:ma_item"
                    }
                  ]
                }
                """;
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void writesEmptyArraysWhenPacketIsEmpty() throws Exception {
        OutputFile output = new TrimDataGenerator().generate(contextWith(new TrimDataPacket()));

        String expected = """
                {
                  "patterns": [],
                  "materials": []
                }
                """;
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void failsWithIoExceptionWhenCaptureIsNull() {
        GeneratorContext context = new GeneratorContext(
                RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, null, null
        );
        assertThrows(IOException.class, () -> new TrimDataGenerator().generate(context));
    }

    @Test
    void failsWhenTrimDataPacketIsMissingFromCapture() throws IOException {
        PacketCapture emptyCapture = PacketCapture.fromFixture(emptyFixture(PROTOCOL));
        GeneratorContext context = new GeneratorContext(
                RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, emptyCapture, null
        );
        assertThrows(IOException.class, () -> new TrimDataGenerator().generate(context));
    }

    private static GeneratorContext contextWith(TrimDataPacket trimData) {
        PacketCapture capture = PacketCapture.builder(PROTOCOL)
                .accept(new StartGamePacket())
                .accept(new ItemComponentPacket())
                .accept(new CreativeContentPacket())
                .accept(new CraftingDataPacket())
                .accept(new BiomeDefinitionListPacket())
                .accept(new AvailableEntityIdentifiersPacket())
                .accept(trimData)
                .accept(new VoxelShapesPacket())
                .accept(new JigsawStructureDataPacket())
                .accept(new AvailableCommandsPacket())
                .build();
        return new GeneratorContext(RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, capture, null);
    }

    private static byte[] emptyFixture(int protocolVersion) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeInt(protocolVersion);
            out.writeInt(0);
        }
        return raw.toByteArray();
    }

    private static boolean containsSequence(byte[] data, byte[] target) {
        for (int i = 0; i <= data.length - target.length; i++) {
            boolean match = true;
            for (int j = 0; j < target.length; j++) {
                if (data[i + j] != target[j]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return true;
            }
        }
        return false;
    }
}
