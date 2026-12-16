package org.powernukkitx.bedrockextractor.extractor.source.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.SerializableVoxelShape;
import org.cloudburstmc.protocol.bedrock.data.TrimMaterial;
import org.cloudburstmc.protocol.bedrock.data.TrimPattern;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemVersion;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TextPacket;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies packet capture builder state, missing packet errors, and fixture encoding.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class PacketCaptureTest {
    private static final int PROTOCOL_V2259 = Bedrock_v2259.CODEC.getProtocolVersion();
    private static final List<String> EXPECTED_ORDER = List.of(
            "StartGamePacket",
            "ItemComponentPacket",
            "CreativeContentPacket",
            "CraftingDataPacket",
            "BiomeDefinitionListPacket",
            "AvailableEntityIdentifiersPacket",
            "TrimDataPacket",
            "VoxelShapesPacket",
            "JigsawStructureDataPacket",
            "AvailableCommandsPacket"
    );

    @Test
    void tracksMissingInAccessorOrderAndIgnoresOtherPackets() {
        PacketCapture.Builder builder = PacketCapture.builder(PROTOCOL_V2259);
        assertFalse(builder.complete());
        assertEquals(EXPECTED_ORDER, builder.missing());

        builder.accept(new TextPacket());
        assertFalse(builder.complete());
        assertEquals(EXPECTED_ORDER, builder.missing());

        TrimDataPacket trimData = new TrimDataPacket();
        builder.accept(trimData);
        assertEquals(List.of(
                "StartGamePacket",
                "ItemComponentPacket",
                "CreativeContentPacket",
                "CraftingDataPacket",
                "BiomeDefinitionListPacket",
                "AvailableEntityIdentifiersPacket",
                "VoxelShapesPacket",
                "JigsawStructureDataPacket",
                "AvailableCommandsPacket"
        ), builder.missing());

        StartGamePacket startGame = new StartGamePacket();
        ItemComponentPacket itemRegistry = new ItemComponentPacket();
        CreativeContentPacket creativeContent = new CreativeContentPacket();
        CraftingDataPacket craftingData = new CraftingDataPacket();
        BiomeDefinitionListPacket biomeDefinitions = new BiomeDefinitionListPacket();
        AvailableEntityIdentifiersPacket entityIdentifiers = new AvailableEntityIdentifiersPacket();
        VoxelShapesPacket voxelShapes = new VoxelShapesPacket();
        JigsawStructureDataPacket jigsaw = new JigsawStructureDataPacket();
        AvailableCommandsPacket availableCommands = new AvailableCommandsPacket();

        builder.accept(startGame);
        builder.accept(itemRegistry);
        builder.accept(creativeContent);
        builder.accept(craftingData);
        builder.accept(biomeDefinitions);
        builder.accept(entityIdentifiers);
        builder.accept(voxelShapes);
        builder.accept(jigsaw);

        assertFalse(builder.complete());
        assertEquals(List.of("AvailableCommandsPacket"), builder.missing());
        IllegalStateException incomplete = assertThrows(IllegalStateException.class, builder::build);
        assertNotNull(incomplete.getMessage());
        assertTrue(incomplete.getMessage().contains("AvailableCommandsPacket"));
        assertFalse(incomplete.getMessage().contains("StartGamePacket"));

        builder.accept(availableCommands);
        assertTrue(builder.complete());
        assertTrue(builder.missing().isEmpty());

        PacketCapture capture = builder.build();
        assertEquals(PROTOCOL_V2259, capture.protocolVersion());
        assertSame(startGame, capture.startGame());
        assertSame(itemRegistry, capture.itemRegistry());
        assertSame(creativeContent, capture.creativeContent());
        assertSame(craftingData, capture.craftingData());
        assertSame(biomeDefinitions, capture.biomeDefinitions());
        assertSame(entityIdentifiers, capture.entityIdentifiers());
        assertSame(trimData, capture.trimData());
        assertSame(voxelShapes, capture.voxelShapes());
        assertSame(jigsaw, capture.jigsawStructureData());
        assertSame(availableCommands, capture.availableCommands());
    }

    @Test
    void listsEveryMissingPacketWhenBuildingEmpty() {
        PacketCapture.Builder builder = PacketCapture.builder(PROTOCOL_V2259);
        IllegalStateException error = assertThrows(IllegalStateException.class, builder::build);
        assertNotNull(error.getMessage());
        for (String name : EXPECTED_ORDER) {
            assertTrue(error.getMessage().contains(name), "Missing " + name + " in: " + error.getMessage());
        }
    }

    @Test
    void keepsLastAcceptedPacketForDuplicateType() {
        PacketCapture.Builder builder = PacketCapture.builder(PROTOCOL_V2259);
        TrimDataPacket first = new TrimDataPacket();
        first.getPatterns().add(new TrimPattern("minecraft:first_template", "first"));
        TrimDataPacket second = new TrimDataPacket();
        second.getPatterns().add(new TrimPattern("minecraft:second_template", "second"));

        builder.accept(new StartGamePacket());
        builder.accept(new ItemComponentPacket());
        builder.accept(new CreativeContentPacket());
        builder.accept(new CraftingDataPacket());
        builder.accept(new BiomeDefinitionListPacket());
        builder.accept(new AvailableEntityIdentifiersPacket());
        builder.accept(first);
        builder.accept(second);
        builder.accept(new VoxelShapesPacket());
        builder.accept(new JigsawStructureDataPacket());
        builder.accept(new AvailableCommandsPacket());

        PacketCapture capture = builder.build();
        assertSame(second, capture.trimData());
        assertEquals(List.of(new TrimPattern("minecraft:second_template", "second")), capture.trimData().getPatterns());
    }

    @Test
    void throwsIllegalStateExceptionNamingPacketClassWhenNotCaptured() throws Exception {
        byte[] emptyFixture = encodeFixture(PROTOCOL_V2259, Bedrock_v2259.CODEC, List.of());
        PacketCapture capture = PacketCapture.fromFixture(emptyFixture);
        assertEquals(PROTOCOL_V2259, capture.protocolVersion());

        assertMissingAccessor(capture::startGame, "StartGamePacket");
        assertMissingAccessor(capture::itemRegistry, "ItemComponentPacket");
        assertMissingAccessor(capture::creativeContent, "CreativeContentPacket");
        assertMissingAccessor(capture::craftingData, "CraftingDataPacket");
        assertMissingAccessor(capture::biomeDefinitions, "BiomeDefinitionListPacket");
        assertMissingAccessor(capture::entityIdentifiers, "AvailableEntityIdentifiersPacket");
        assertMissingAccessor(capture::trimData, "TrimDataPacket");
        assertMissingAccessor(capture::voxelShapes, "VoxelShapesPacket");
        assertMissingAccessor(capture::jigsawStructureData, "JigsawStructureDataPacket");
        assertMissingAccessor(capture::availableCommands, "AvailableCommandsPacket");
    }

    @Test
    void roundTripsRealPacketsThroughFixtureByteIdentically() throws Exception {
        ItemComponentPacket items = new ItemComponentPacket();
        items.getItems().add(new SimpleItemDefinition(
                "minecraft:apple",
                260,
                ItemVersion.DATA_DRIVEN,
                true,
                NbtMap.builder().putInt("id", 260).build()
        ));
        items.getItems().add(new SimpleItemDefinition(
                "minecraft:stone",
                1,
                ItemVersion.LEGACY,
                false,
                NbtMap.EMPTY
        ));

        NbtMap pig = NbtMap.builder()
                .putString("id", "minecraft:pig")
                .putInt("rid", 12)
                .putBoolean("summonable", true)
                .build();
        AvailableEntityIdentifiersPacket entities = new AvailableEntityIdentifiersPacket();
        entities.setIdentifiers(NbtMap.builder()
                .putList("idlist", NbtType.COMPOUND, pig)
                .build());

        TrimDataPacket trimData = new TrimDataPacket();
        trimData.getPatterns().add(new TrimPattern("minecraft:sentry_armor_trim_smithing_template", "sentry"));
        trimData.getPatterns().add(new TrimPattern("minecraft:dune_armor_trim_smithing_template", "dune"));
        trimData.getMaterials().add(new TrimMaterial("quartz", "h", "minecraft:quartz"));
        trimData.getMaterials().add(new TrimMaterial("iron", "i", "minecraft:iron_ingot"));

        VoxelShapesPacket voxelShapes = new VoxelShapesPacket();
        SerializableVoxelShape.SerializableCells cells = new SerializableVoxelShape.SerializableCells(
                (short) 1, (short) 1, (short) 1, List.of((short) 1)
        );
        voxelShapes.setShapes(List.of(new SerializableVoxelShape(
                cells,
                List.of(0.0f, 1.0f),
                List.of(0.0f, 1.0f),
                List.of(0.0f, 1.0f)
        )));
        Map<String, Integer> nameMap = new LinkedHashMap<>();
        nameMap.put("minecraft:unit_cube", 0);
        voxelShapes.setNameMap(nameMap);
        voxelShapes.setCustomShapeCount(2);

        JigsawStructureDataPacket jigsaw = new JigsawStructureDataPacket();
        jigsaw.setJigsawStructureDataTag(NbtMap.builder()
                .putString("name", "minecraft:village")
                .putInt("size", 3)
                .build());

        List<BedrockPacket> packets = List.of(items, entities, trimData, voxelShapes, jigsaw);
        byte[] synthetic = encodeFixture(PROTOCOL_V2259, Bedrock_v2259.CODEC, packets);

        PacketCapture decoded = PacketCapture.fromFixture(synthetic);
        assertEquals(PROTOCOL_V2259, decoded.protocolVersion());
        assertEquals(items.getItems(), decoded.itemRegistry().getItems());
        assertEquals(entities.getIdentifiers(), decoded.entityIdentifiers().getIdentifiers());
        assertEquals(trimData.getPatterns(), decoded.trimData().getPatterns());
        assertEquals(trimData.getMaterials(), decoded.trimData().getMaterials());
        assertEquals(voxelShapes.getShapes(), decoded.voxelShapes().getShapes());
        assertEquals(voxelShapes.getNameMap(), decoded.voxelShapes().getNameMap());
        assertEquals(2, decoded.voxelShapes().getCustomShapeCount());
        assertEquals(jigsaw.getJigsawStructureDataTag(), decoded.jigsawStructureData().getJigsawStructureDataTag());
        assertMissingAccessor(decoded::startGame, "StartGamePacket");

        byte[] firstRoundTrip = decoded.toFixture();
        byte[] secondRoundTrip = PacketCapture.fromFixture(firstRoundTrip).toFixture();
        assertArrayEquals(firstRoundTrip, secondRoundTrip);

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(firstRoundTrip))) {
            assertEquals(PROTOCOL_V2259, in.readInt());
            assertEquals(packets.size(), in.readInt());
        }
    }

    @Test
    void rejectsUnknownProtocolVersionInFixture() throws Exception {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeInt(1);
            out.writeInt(0);
        }
        assertThrows(IllegalStateException.class, () -> PacketCapture.fromFixture(raw.toByteArray()));
    }

    @Test
    void decodesRealFixtureRewrittenToNewerProtocol() throws Exception {
        byte[] raw;
        try (InputStream in = PacketCaptureTest.class.getResourceAsStream("/network/capture.bin")) {
            assertNotNull(in, "Missing /network/capture.bin test resource");
            raw = in.readAllBytes();
        }
        ByteBuffer.wrap(raw, 0, Integer.BYTES).putInt(2272);

        PacketCapture capture = PacketCapture.fromFixture(raw);
        assertEquals(2272, capture.protocolVersion());
        assertNotNull(capture.startGame());
        assertNotNull(capture.itemRegistry());
        assertFalse(capture.itemRegistry().getItems().isEmpty());
        assertNotNull(capture.creativeContent());
        assertNotNull(capture.craftingData());
        assertNotNull(capture.biomeDefinitions());
        assertNotNull(capture.entityIdentifiers());
        assertNotNull(capture.trimData());
        assertNotNull(capture.voxelShapes());
        assertNotNull(capture.jigsawStructureData());
        assertNotNull(capture.availableCommands());
    }

    private static void assertMissingAccessor(Executable call, String expectedClassName) {
        IllegalStateException error = assertThrows(IllegalStateException.class, call);
        assertNotNull(error.getMessage());
        assertTrue(error.getMessage().contains(expectedClassName),
                "Expected " + expectedClassName + " in: " + error.getMessage());
    }

    private static byte[] encodeFixture(int protocolVersion, BedrockCodec codec, List<BedrockPacket> packets) throws IOException {
        BedrockCodecHelper helper = codec.createHelper();
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeInt(protocolVersion);
            out.writeInt(packets.size());
            for (BedrockPacket packet : packets) {
                int packetId = codec.getPacketDefinition(packet.getClass()).getId();
                ByteBuf buffer = Unpooled.buffer();
                try {
                    codec.tryEncode(helper, buffer, packet);
                    byte[] payload = new byte[buffer.readableBytes()];
                    buffer.readBytes(payload);
                    out.writeInt(packetId);
                    out.writeInt(payload.length);
                    out.write(payload);
                } finally {
                    buffer.release();
                }
            }
        }
        return raw.toByteArray();
    }
}
