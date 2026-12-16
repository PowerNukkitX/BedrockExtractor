package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NBTInputStream;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared helpers for testing compressed NBT packet generators.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
final class NbtGeneratorTestSupport {
    static final int PROTOCOL = Bedrock_v2259.CODEC.getProtocolVersion();
    private static final BdsRelease RELEASE = new BdsRelease(
            "1.26.70.1",
            URI.create("https://example.invalid/bedrock-server-1.26.70.1.zip")
    );

    private NbtGeneratorTestSupport() {
    }

    static GeneratorContext contextWith(BedrockPacket... overrides) {
        PacketCapture.Builder builder = PacketCapture.builder(PROTOCOL)
                .accept(new StartGamePacket())
                .accept(new ItemComponentPacket())
                .accept(new CreativeContentPacket())
                .accept(new CraftingDataPacket())
                .accept(new BiomeDefinitionListPacket())
                .accept(new AvailableEntityIdentifiersPacket())
                .accept(new TrimDataPacket())
                .accept(new VoxelShapesPacket())
                .accept(new JigsawStructureDataPacket())
                .accept(new AvailableCommandsPacket());
        for (BedrockPacket packet : overrides) {
            builder.accept(packet);
        }
        return new GeneratorContext(RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, builder.build(), null);
    }

    static GeneratorContext contextWithNullCapture() {
        return new GeneratorContext(RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, null, null);
    }

    static GeneratorContext contextWithEmptyFixture() throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeInt(PROTOCOL);
            out.writeInt(0);
        }
        PacketCapture capture = PacketCapture.fromFixture(raw.toByteArray());
        return new GeneratorContext(RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, capture, null);
    }

    static NbtMap readGzipNbt(byte[] bytes) throws IOException {
        assertTrue(bytes.length >= 2, "Expected GZIP payload");
        assertEquals((byte) 0x1f, bytes[0], "Expected GZIP magic byte 0");
        assertEquals((byte) 0x8b, bytes[1], "Expected GZIP magic byte 1");
        try (NBTInputStream reader = NbtUtils.createGZIPReader(new ByteArrayInputStream(bytes))) {
            Object root = reader.readTag();
            return assertInstanceOf(NbtMap.class, root, "Expected root TAG_Compound");
        }
    }

    static void assertNbtExact(NbtMap expected, NbtMap actual) {
        assertTagExact("$", expected, actual);
    }

    private static void assertTagExact(String path, Object expected, Object actual) {
        assertNotNull(actual, path);
        if (expected instanceof NbtMap expectedMap) {
            NbtMap actualMap = assertInstanceOf(NbtMap.class, actual, path);
            // NbtMap equality ignores key insertion order, so compare key lists explicitly
            assertEquals(List.copyOf(expectedMap.keySet()), List.copyOf(actualMap.keySet()), path + " key order");
            for (String key : expectedMap.keySet()) {
                assertTagExact(path + "." + key, expectedMap.get(key), actualMap.get(key));
            }
            return;
        }
        if (expected instanceof NbtList<?> expectedList) {
            NbtList<?> actualList = assertInstanceOf(NbtList.class, actual, path);
            // NbtList equality ignores the element NbtType, which matters for empty lists
            assertEquals(expectedList.getType(), actualList.getType(), path + " list element type");
            assertEquals(expectedList.size(), actualList.size(), path + " list size");
            for (int i = 0; i < expectedList.size(); i++) {
                assertTagExact(path + "[" + i + "]", expectedList.get(i), actualList.get(i));
            }
            return;
        }
        if (expected instanceof byte[] expectedBytes) {
            assertArrayEquals(expectedBytes, assertInstanceOf(byte[].class, actual, path), path);
            return;
        }
        if (expected instanceof int[] expectedInts) {
            assertArrayEquals(expectedInts, assertInstanceOf(int[].class, actual, path), path);
            return;
        }
        if (expected instanceof long[] expectedLongs) {
            assertArrayEquals(expectedLongs, assertInstanceOf(long[].class, actual, path), path);
            return;
        }
        assertEquals(expected.getClass(), actual.getClass(), path + " tag type");
        assertEquals(expected, actual, path);
    }
}
