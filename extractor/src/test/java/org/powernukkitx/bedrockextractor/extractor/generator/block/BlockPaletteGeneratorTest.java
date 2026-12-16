package org.powernukkitx.bedrockextractor.extractor.generator.block;

import org.cloudburstmc.nbt.NbtMap;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.NameHash;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks exact GZIP big endian NBT layout, entry key order and sorted states of the block palette file.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BlockPaletteGeneratorTest {
    private static final int VERSION = 18168865;

    private final BlockPaletteGenerator generator = new BlockPaletteGenerator();

    @Test
    void writesExactBigEndianGzipNbtWithFixedKeyOrderAndSortedStates() throws IOException {
        BlockState cyan = new BlockState("minecraft:cyan_terracotta", NbtMap.EMPTY, VERSION);
        BlockState candle = new BlockState(
                "minecraft:blue_candle",
                NbtMap.builder()
                        .putByte("lit", (byte) 0)
                        .putInt("candles", 0)
                        .build(),
                VERSION);
        BlockState stairs = new BlockState(
                "minecraft:dark_oak_stairs",
                NbtMap.builder()
                        .putInt("weirdo_direction", 1)
                        .putByte("upside_down_bit", (byte) 1)
                        .putString("minecraft:corner", "none")
                        .build(),
                VERSION);
        BlockState door = new BlockState(
                "minecraft:warped_door",
                NbtMap.builder()
                        .putByte("upper_block_bit", (byte) 1)
                        .putByte("open_bit", (byte) 0)
                        .putString("minecraft:cardinal_direction", "north")
                        .putByte("door_hinge_bit", (byte) 0)
                        .build(),
                VERSION);

        BlockPalette palette = new BlockPalette(List.of(cyan, candle, stairs, door));
        OutputFile file = generator.generate(context(palette));

        assertEquals("gamedata/block_palette.nbt", generator.path());
        assertEquals("gamedata/block_palette.nbt", file.path());

        byte[] gz = file.content();
        assertEquals((byte) 0x1f, gz[0]);
        assertEquals((byte) 0x8b, gz[1]);

        byte[] raw = gunzip(gz);
        List<TagEntry> rootTags = readBigEndianRoot(raw);
        assertEquals(1, rootTags.size());
        assertEquals("blocks", rootTags.getFirst().name());
        assertEquals((byte) 9, rootTags.getFirst().type());

        @SuppressWarnings("unchecked")
        List<List<TagEntry>> blocks = (List<List<TagEntry>>) rootTags.getFirst().value();
        assertEquals(4, blocks.size());

        for (List<TagEntry> entry : blocks) {
            assertEquals(List.of("network_id", "name_hash", "name", "version", "states"),
                    entry.stream().map(TagEntry::name).toList());
        }

        assertEquals(List.of(
                new TagEntry((byte) 3, "network_id", 973836165),
                new TagEntry((byte) 4, "name_hash", 35106087384923613L),
                new TagEntry((byte) 8, "name", "minecraft:cyan_terracotta"),
                new TagEntry((byte) 3, "version", VERSION),
                new TagEntry((byte) 10, "states", List.of())
        ), blocks.get(0));

        assertEquals(List.of(
                new TagEntry((byte) 3, "network_id", 1088625327),
                new TagEntry((byte) 4, "name_hash", 36472373684339712L),
                new TagEntry((byte) 8, "name", "minecraft:blue_candle"),
                new TagEntry((byte) 3, "version", VERSION),
                new TagEntry((byte) 10, "states", List.of(
                        new TagEntry((byte) 3, "candles", 0),
                        new TagEntry((byte) 1, "lit", (byte) 0)))
        ), blocks.get(1));

        assertEquals(List.of(
                new TagEntry((byte) 3, "network_id", -1184931665),
                new TagEntry((byte) 4, "name_hash", -9162173152165236537L),
                new TagEntry((byte) 8, "name", "minecraft:dark_oak_stairs"),
                new TagEntry((byte) 3, "version", VERSION),
                new TagEntry((byte) 10, "states", List.of(
                        new TagEntry((byte) 8, "minecraft:corner", "none"),
                        new TagEntry((byte) 1, "upside_down_bit", (byte) 1),
                        new TagEntry((byte) 3, "weirdo_direction", 1)))
        ), blocks.get(2));

        assertEquals(List.of(
                new TagEntry((byte) 3, "network_id", StateHash.of(door)),
                new TagEntry((byte) 4, "name_hash", NameHash.of("minecraft:warped_door")),
                new TagEntry((byte) 8, "name", "minecraft:warped_door"),
                new TagEntry((byte) 3, "version", VERSION),
                new TagEntry((byte) 10, "states", List.of(
                        new TagEntry((byte) 1, "door_hinge_bit", (byte) 0),
                        new TagEntry((byte) 8, "minecraft:cardinal_direction", "north"),
                        new TagEntry((byte) 1, "open_bit", (byte) 0),
                        new TagEntry((byte) 1, "upper_block_bit", (byte) 1)))
        ), blocks.get(3));

        assertArrayEquals(buildExpectedBigEndianPayload(blocks), raw);
    }

    @Test
    void writesEmptyBlockListForEmptyPalette() throws IOException {
        OutputFile file = generator.generate(context(new BlockPalette(List.of())));
        byte[] raw = gunzip(file.content());

        List<TagEntry> rootTags = readBigEndianRoot(raw);
        assertEquals(1, rootTags.size());
        assertEquals(new TagEntry((byte) 9, "blocks", List.of()), rootTags.getFirst());
    }

    @Test
    void throwsIoExceptionWhenPaletteIsMissing() {
        assertThrows(IOException.class, () -> generator.generate(context(null)));
    }

    private static GeneratorContext context(BlockPalette palette) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, null, List.of(), List.of(), List.of(), null, null, palette);
    }

    private static byte[] gunzip(byte[] gz) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(gz))) {
            return in.readAllBytes();
        }
    }

    private static List<TagEntry> readBigEndianRoot(byte[] raw) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
        assertEquals((byte) 10, in.readByte());
        assertEquals("", in.readUTF());
        List<TagEntry> entries = readCompound(in);
        assertEquals(0, in.available());
        return entries;
    }

    private static List<TagEntry> readCompound(DataInputStream in) throws IOException {
        List<TagEntry> entries = new ArrayList<>();
        while (true) {
            byte type = in.readByte();
            if (type == 0) {
                return entries;
            }
            String name = in.readUTF();
            Object value = readPayload(in, type);
            entries.add(new TagEntry(type, name, value));
        }
    }

    private static Object readPayload(DataInputStream in, byte type) throws IOException {
        return switch (type) {
            case 1 -> in.readByte();
            case 3 -> in.readInt();
            case 4 -> in.readLong();
            case 8 -> in.readUTF();
            case 9 -> {
                byte elementType = in.readByte();
                int length = in.readInt();
                assertEquals((byte) 10, elementType);
                List<Object> items = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    items.add(readPayload(in, elementType));
                }
                yield items;
            }
            case 10 -> readCompound(in);
            default -> throw new IllegalArgumentException("Unexpected NBT tag type " + type);
        };
    }

    private static byte[] buildExpectedBigEndianPayload(List<List<TagEntry>> blocks) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeByte(10);
            out.writeUTF("");
            out.writeByte(9);
            out.writeUTF("blocks");
            out.writeByte(10);
            out.writeInt(blocks.size());
            for (List<TagEntry> entry : blocks) {
                writeCompound(out, entry);
            }
            out.writeByte(0);
        }
        return bytes.toByteArray();
    }

    @SuppressWarnings("unchecked")
    private static void writeCompound(DataOutputStream out, List<TagEntry> entries) throws IOException {
        for (TagEntry entry : entries) {
            out.writeByte(entry.type());
            out.writeUTF(entry.name());
            switch (entry.type()) {
                case 1 -> out.writeByte((Byte) entry.value());
                case 3 -> out.writeInt((Integer) entry.value());
                case 4 -> out.writeLong((Long) entry.value());
                case 8 -> out.writeUTF((String) entry.value());
                case 10 -> writeCompound(out, (List<TagEntry>) entry.value());
                default -> throw new IllegalArgumentException("Unsupported NBT tag type " + entry.type());
            }
        }
        out.writeByte(0);
    }

    private record TagEntry(byte type, String name, Object value) {
    }
}
