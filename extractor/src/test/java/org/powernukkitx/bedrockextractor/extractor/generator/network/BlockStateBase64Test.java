package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.StateHash;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks little endian NBT encoding, FNV 1 64 name hashing, key ordering and missing entry errors.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BlockStateBase64Test {
    private static final int OAK_PLANKS_VERSION = 18168865;
    private static final int OAK_PLANKS_RUNTIME_ID = 1921718966;
    private static final long OAK_PLANKS_NAME_HASH = -2031005819344899931L;
    private static final String OAK_PLANKS_B64 =
            "CgAAAwoAbmV0d29ya19pZLYai3IECQBuYW1lX2hhc2ilMDLR92rQ4wgEAG5hbWUUAG1pbmVjcmFmdDpvYWtfcGxhbmtzAwcAdmVyc2lvbiE8FQEKBgBzdGF0ZXMAAA==";

    @Test
    void encodesVerbatimOakPlanksBlockState() throws IOException {
        BlockState oakPlanks = new BlockState("minecraft:oak_planks", NbtMap.EMPTY, OAK_PLANKS_VERSION);
        BlockPalette palette = new BlockPalette(List.of(oakPlanks));
        int runtimeId = StateHash.of(oakPlanks);

        assertEquals(OAK_PLANKS_RUNTIME_ID, runtimeId);

        String encoded = BlockStateBase64.encode(palette, runtimeId);
        assertEquals(OAK_PLANKS_B64, encoded);
        assertTrue(encoded.startsWith("CgAA"));

        byte[] raw = Base64.getDecoder().decode(encoded);
        assertEquals((byte) 0x0a, raw[0]);
        assertEquals((byte) 0x00, raw[1]);
        assertEquals((byte) 0x00, raw[2]);

        List<TagEntry> rootTags = readRootCompound(raw);
        assertEquals(List.of("network_id", "name_hash", "name", "version", "states"),
                rootTags.stream().map(TagEntry::name).toList());
        assertEquals(new TagEntry((byte) 3, "network_id", OAK_PLANKS_RUNTIME_ID), rootTags.get(0));
        assertEquals(new TagEntry((byte) 4, "name_hash", OAK_PLANKS_NAME_HASH), rootTags.get(1));
        assertEquals(new TagEntry((byte) 8, "name", "minecraft:oak_planks"), rootTags.get(2));
        assertEquals(new TagEntry((byte) 3, "version", OAK_PLANKS_VERSION), rootTags.get(3));
        assertEquals(new TagEntry((byte) 10, "states", List.of()), rootTags.get(4));
    }

    @Test
    void sortsStatePropertiesAndPreservesFixedRootKeyOrder() throws IOException {
        NbtMap unsortedStates = NbtMap.builder()
                .putInt("weirdo_direction", 3)
                .putByte("upside_down_bit", (byte) 1)
                .putString("facing_direction", "north")
                .build();
        BlockState stairs = new BlockState("minecraft:oak_stairs", unsortedStates, OAK_PLANKS_VERSION);
        BlockPalette palette = new BlockPalette(List.of(stairs));
        int runtimeId = StateHash.of(stairs);

        String encoded = BlockStateBase64.encode(palette, runtimeId);
        byte[] raw = Base64.getDecoder().decode(encoded);

        long expectedNameHash = fnv1SixtyFour("minecraft:oak_stairs");
        assertNotEquals(fnv1aSixtyFour("minecraft:oak_stairs"), expectedNameHash);

        List<TagEntry> rootTags = readRootCompound(raw);
        assertEquals(List.of("network_id", "name_hash", "name", "version", "states"),
                rootTags.stream().map(TagEntry::name).toList());
        assertEquals(runtimeId, rootTags.get(0).value());
        assertEquals(expectedNameHash, rootTags.get(1).value());
        assertEquals("minecraft:oak_stairs", rootTags.get(2).value());
        assertEquals(OAK_PLANKS_VERSION, rootTags.get(3).value());

        @SuppressWarnings("unchecked")
        List<TagEntry> stateTags = (List<TagEntry>) rootTags.get(4).value();
        assertEquals(List.of("facing_direction", "upside_down_bit", "weirdo_direction"),
                stateTags.stream().map(TagEntry::name).toList());
        assertEquals(new TagEntry((byte) 8, "facing_direction", "north"), stateTags.get(0));
        assertEquals(new TagEntry((byte) 1, "upside_down_bit", (byte) 1), stateTags.get(1));
        assertEquals(new TagEntry((byte) 3, "weirdo_direction", 3), stateTags.get(2));

        byte[] expectedBytes = buildExpectedBlockStateBytes(runtimeId, expectedNameHash, "minecraft:oak_stairs",
                OAK_PLANKS_VERSION, stateTags);
        assertArrayEquals(expectedBytes, raw);
        assertEquals(Base64.getEncoder().encodeToString(expectedBytes), encoded);
    }

    @Test
    void computesFnv1SixtyFourNameHashOverUnsignedUtf8Bytes() throws IOException {
        String utf8Name = "minecraft:test_é";
        BlockState state = new BlockState(utf8Name, NbtMap.EMPTY, OAK_PLANKS_VERSION);
        BlockPalette palette = new BlockPalette(List.of(state));
        int runtimeId = StateHash.of(state);

        String encoded = BlockStateBase64.encode(palette, runtimeId);
        List<TagEntry> rootTags = readRootCompound(Base64.getDecoder().decode(encoded));

        long expected = fnv1SixtyFour(utf8Name);
        assertNotEquals(fnv1aSixtyFour(utf8Name), expected);
        assertEquals(expected, rootTags.get(1).value());
    }

    @Test
    void throwsIoExceptionNamingMissingRuntimeId() {
        BlockPalette palette = new BlockPalette(List.of(
                new BlockState("minecraft:oak_planks", NbtMap.EMPTY, OAK_PLANKS_VERSION)));

        IOException missing = assertThrows(IOException.class, () -> BlockStateBase64.encode(palette, -987654321));
        assertNotNull(missing.getMessage());
        assertTrue(missing.getMessage().contains("-987654321"), missing::getMessage);

        IOException zero = assertThrows(IOException.class, () -> BlockStateBase64.encode(palette, 0));
        assertNotNull(zero.getMessage());
        assertTrue(zero.getMessage().contains("0"), zero::getMessage);

        IOException nullPalette = assertThrows(IOException.class, () -> BlockStateBase64.encode(null, 42));
        assertNotNull(nullPalette.getMessage());
        assertTrue(nullPalette.getMessage().contains("42"), nullPalette::getMessage);
    }

    @Test
    void encodesItemTagsWithRecursiveKeySorting() throws IOException {
        NbtMap fireworkStar = NbtMap.builder()
                .putInt("customColor", -8337633)
                .putCompound("FireworksItem", NbtMap.builder()
                        .putByte("FireworkType", (byte) 0)
                        .putByte("FireworkTrail", (byte) 0)
                        .putByte("FireworkFlicker", (byte) 0)
                        .putByteArray("FireworkFade", new byte[0])
                        .putByteArray("FireworkColor", new byte[]{10})
                        .build())
                .build();
        assertEquals(
                "CgAACg0ARmlyZXdvcmtzSXRlbQcNAEZpcmV3b3JrQ29sb3IBAAAACgcMAEZpcmV3b3JrRmFkZQAAAAABDwBGaXJld29ya0ZsaWNrZXIAAQ0ARmlyZXdvcmtUcmFpbAABDABGaXJld29ya1R5cGUAAAMLAGN1c3RvbUNvbG9yH8eA/wA=",
                BlockStateBase64.encodeTag(fireworkStar));

        NbtMap enchantedBook = NbtMap.builder()
                .putList("ench", NbtType.COMPOUND, NbtMap.builder()
                        .putShort("lvl", (short) 1)
                        .putShort("id", (short) 0)
                        .build())
                .build();
        assertEquals("CgAACQQAZW5jaAoBAAAAAgIAaWQAAAIDAGx2bAEAAAA=", BlockStateBase64.encodeTag(enchantedBook));

        NbtMap banner = NbtMap.builder().putInt("Type", 0).build();
        assertEquals("CgAAAwQAVHlwZQAAAAAA", BlockStateBase64.encodeTag(banner));
    }

    private static long fnv1SixtyFour(String value) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            hash *= 0x100000001b3L;
            hash ^= b & 0xff;
        }
        return hash;
    }

    private static long fnv1aSixtyFour(String value) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            hash ^= b & 0xff;
            hash *= 0x100000001b3L;
        }
        return hash;
    }

    private static byte[] buildExpectedBlockStateBytes(
            int networkId,
            long nameHash,
            String name,
            int version,
            List<TagEntry> stateTags) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(10);
        writeLeShort(out, 0);

        writeNamedTagHeader(out, 3, "network_id");
        writeLeInt(out, networkId);

        writeNamedTagHeader(out, 4, "name_hash");
        writeLeLong(out, nameHash);

        writeNamedTagHeader(out, 8, "name");
        writeLeString(out, name);

        writeNamedTagHeader(out, 3, "version");
        writeLeInt(out, version);

        writeNamedTagHeader(out, 10, "states");
        for (TagEntry entry : stateTags) {
            writeNamedTagHeader(out, entry.type(), entry.name());
            switch (entry.type()) {
                case 1 -> out.write((Byte) entry.value());
                case 3 -> writeLeInt(out, (Integer) entry.value());
                case 8 -> writeLeString(out, (String) entry.value());
                default -> throw new IllegalArgumentException("Unsupported tag type " + entry.type());
            }
        }
        out.write(0);
        out.write(0);
        return out.toByteArray();
    }

    private static void writeNamedTagHeader(ByteArrayOutputStream out, int type, String name) throws IOException {
        out.write(type);
        writeLeString(out, name);
    }

    private static void writeLeShort(ByteArrayOutputStream out, int value) {
        out.write(value & 0xff);
        out.write((value >>> 8) & 0xff);
    }

    private static void writeLeInt(ByteArrayOutputStream out, int value) {
        for (int i = 0; i < 4; i++) {
            out.write((value >>> (i * 8)) & 0xff);
        }
    }

    private static void writeLeLong(ByteArrayOutputStream out, long value) {
        for (int i = 0; i < 8; i++) {
            out.write((int) ((value >>> (i * 8)) & 0xff));
        }
    }

    private static void writeLeString(ByteArrayOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        writeLeShort(out, bytes.length);
        out.write(bytes);
    }

    private static List<TagEntry> readRootCompound(byte[] raw) {
        ByteBuffer buffer = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals((byte) 10, buffer.get());
        assertEquals("", readString(buffer));
        List<TagEntry> entries = readCompoundEntries(buffer);
        assertEquals(0, buffer.remaining());
        return entries;
    }

    private static List<TagEntry> readCompoundEntries(ByteBuffer buffer) {
        List<TagEntry> entries = new ArrayList<>();
        while (true) {
            byte type = buffer.get();
            if (type == 0) {
                return entries;
            }
            String name = readString(buffer);
            Object value = switch (type) {
                case 1 -> buffer.get();
                case 3 -> buffer.getInt();
                case 4 -> buffer.getLong();
                case 8 -> readString(buffer);
                case 10 -> readCompoundEntries(buffer);
                default -> throw new IllegalArgumentException("Unexpected NBT tag type " + type);
            };
            entries.add(new TagEntry(type, name, value));
        }
    }

    private static String readString(ByteBuffer buffer) {
        int length = Short.toUnsignedInt(buffer.getShort());
        byte[] bytes = new byte[length];
        buffer.get(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private record TagEntry(byte type, String name, Object value) {
    }
}
