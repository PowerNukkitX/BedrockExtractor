package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;
import org.cloudburstmc.protocol.bedrock.data.SerializableVoxelShape;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies voxel shape bitset decoding, greedy merging, filtering, ordering, and compact JSON layout.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class VoxelShapesGeneratorTest {
    private static final int PROTOCOL = Bedrock_v2259.CODEC.getProtocolVersion();
    private static final BdsRelease RELEASE = new BdsRelease(
            "1.26.71.1",
            URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")
    );

    @Test
    void reportsExpectedPath() {
        assertEquals("gamedata/voxel_shapes.json", new VoxelShapesGenerator().path());
    }

    @Test
    void filtersExcludedShapesAndOrdersNamedSortedThenUnnamedInPacketOrder() throws Exception {
        SerializableVoxelShape empty = new SerializableVoxelShape(
                new SerializableVoxelShape.SerializableCells((short) 0, (short) 0, (short) 0, List.of()),
                List.of(0.0f),
                List.of(0.0f),
                List.of(0.0f)
        );
        SerializableVoxelShape unitCube = singleBox(0, 16, 0, 16, 0, 16);
        SerializableVoxelShape unnamedFirst = singleBox(8, 16, 0, 16, 0, 16);
        SerializableVoxelShape box16x1x16 = singleBox(0, 16, 0, 1, 0, 16);
        SerializableVoxelShape unnamedSecond = singleBox(0, 4, 0, 4, 0, 4);
        SerializableVoxelShape box16x15x16 = singleBox(0, 16, 0, 15, 0, 16);
        SerializableVoxelShape alpha = singleBox(2, 14, 0, 4, 2, 14);

        Map<String, Integer> names = new LinkedHashMap<>();
        names.put("minecraft:empty", 0);
        names.put("minecraft:unit_cube", 1);
        names.put("minecraft:box_16x1x16", 3);
        names.put("minecraft:box_16x15x16", 5);
        names.put("minecraft:alpha", 6);

        VoxelShapesPacket packet = packetOf(
                List.of(empty, unitCube, unnamedFirst, box16x1x16, unnamedSecond, box16x15x16, alpha),
                names,
                5
        );

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        String expected = "["
                + "{\"identifier\":\"minecraft:alpha\",\"boxes\":[[[2,0,2],[14,4,14]]]},"
                + "{\"identifier\":\"minecraft:box_16x15x16\",\"boxes\":[[[0,0,0],[16,15,16]]]},"
                + "{\"identifier\":\"minecraft:box_16x1x16\",\"boxes\":[[[0,0,0],[16,1,16]]]},"
                + "{\"boxes\":[[[8,0,0],[16,16,16]]]},"
                + "{\"boxes\":[[[0,0,0],[4,4,4]]]}"
                + "]";
        byte[] content = output.content();
        String text = new String(content, StandardCharsets.UTF_8);

        assertEquals("gamedata/voxel_shapes.json", output.path());
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), content);
        assertEquals((byte) ']', content[content.length - 1]);
        assertFalse(text.contains("\n"));
        assertFalse(text.contains("\r"));
        assertFalse(text.contains(" "));
        assertFalse(text.contains("minecraft:empty"));
        assertFalse(text.contains("minecraft:unit_cube"));
        assertFalse(text.contains("null"));
    }

    @Test
    void decodesBitsetIndexFormulaLsbFirstAcrossMultipleBytes() throws Exception {
        // Asymmetric 2x3x4 grid with bit index (x * ySize + y) * zSize + z across 3 bytes including bit 7
        SerializableVoxelShape probe = shape(
                2, 3, 4,
                List.of((short) 2, (short) 1, (short) 132),
                pixels(0, 8, 16),
                pixels(0, 4, 8, 12),
                pixels(0, 2, 4, 6, 8)
        );
        VoxelShapesPacket packet = packetOf(List.of(probe), Map.of("minecraft:bitset_probe", 0), 0);

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        String expected = "[{\"identifier\":\"minecraft:bitset_probe\",\"boxes\":["
                + "[[0,0,2],[8,4,4]],"
                + "[[0,8,0],[8,12,2]],"
                + "[[8,4,4],[16,8,6]],"
                + "[[8,8,6],[16,12,8]]"
                + "]}]";
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void mergesSingleVoxel() throws Exception {
        SerializableVoxelShape single = singleBox(4, 12, 0, 8, 6, 10);
        VoxelShapesPacket packet = packetOf(List.of(single), Map.of("minecraft:single_voxel", 0), 0);

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        String expected = "[{\"identifier\":\"minecraft:single_voxel\",\"boxes\":[[[4,0,6],[12,8,10]]]}]";
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void mergesFullCubeGridIntoSingleBox() throws Exception {
        SerializableVoxelShape full = shape(
                2, 2, 2,
                List.of((short) 255),
                pixels(0, 8, 16),
                pixels(0, 8, 16),
                pixels(0, 8, 16)
        );
        VoxelShapesPacket packet = packetOf(List.of(full), Map.of("minecraft:solid_cube", 0), 0);

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        String expected = "[{\"identifier\":\"minecraft:solid_cube\",\"boxes\":[[[0,0,0],[16,16,16]]]}]";
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void mergesLShapesAlongXThenYThenZ() throws Exception {
        // XY L missing (1,1,0) and YZ L missing (0,1,1) uniquely pin X then Y then Z expansion order
        SerializableVoxelShape lXy = shape(
                2, 2, 1,
                List.of((short) 7),
                pixels(0, 8, 16),
                pixels(0, 8, 16),
                pixels(0, 16)
        );
        SerializableVoxelShape lYz = shape(
                1, 2, 2,
                List.of((short) 7),
                pixels(0, 16),
                pixels(0, 8, 16),
                pixels(0, 8, 16)
        );
        Map<String, Integer> names = new LinkedHashMap<>();
        names.put("minecraft:l_yz", 1);
        names.put("minecraft:l_xy", 0);
        VoxelShapesPacket packet = packetOf(List.of(lXy, lYz), names, 0);

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        String expected = "["
                + "{\"identifier\":\"minecraft:l_xy\",\"boxes\":[[[0,0,0],[16,8,16]],[[0,8,0],[8,16,16]]]},"
                + "{\"identifier\":\"minecraft:l_yz\",\"boxes\":[[[0,0,0],[16,16,8]],[[0,0,8],[16,8,16]]]}"
                + "]";
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void mergesHollowCube() throws Exception {
        // 3x3x3 cube missing only center cell (1,1,1) at bit index 13
        SerializableVoxelShape hollow = shape(
                3, 3, 3,
                List.of((short) 255, (short) 223, (short) 255, (short) 7),
                pixels(0, 4, 12, 16),
                pixels(0, 4, 12, 16),
                pixels(0, 4, 12, 16)
        );
        VoxelShapesPacket packet = packetOf(List.of(hollow), Map.of("minecraft:hollow_cube", 0), 0);

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        String expected = "[{\"identifier\":\"minecraft:hollow_cube\",\"boxes\":["
                + "[[0,0,0],[16,16,4]],"
                + "[[0,0,4],[16,4,16]],"
                + "[[0,4,4],[4,16,16]],"
                + "[[4,4,12],[16,16,16]],"
                + "[[4,12,4],[16,16,12]],"
                + "[[12,4,4],[16,12,12]]"
                + "]}]";
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void mergesDisjointParts() throws Exception {
        SerializableVoxelShape disjoint = shape(
                3, 2, 3,
                List.of((short) 9, (short) 96, (short) 3),
                pixels(0, 4, 12, 16),
                pixels(0, 8, 16),
                pixels(0, 4, 12, 16)
        );
        VoxelShapesPacket packet = packetOf(List.of(disjoint), Map.of("minecraft:disjoint_parts", 0), 0);

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        String expected = "[{\"identifier\":\"minecraft:disjoint_parts\",\"boxes\":["
                + "[[0,0,0],[4,16,4]],"
                + "[[12,0,4],[16,16,16]]"
                + "]}]";
        assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void writesEmptyArrayWhenOnlyExcludedShapesArePresent() throws Exception {
        SerializableVoxelShape empty = new SerializableVoxelShape(
                new SerializableVoxelShape.SerializableCells((short) 0, (short) 0, (short) 0, List.of()),
                List.of(0.0f),
                List.of(0.0f),
                List.of(0.0f)
        );
        SerializableVoxelShape unitCube = singleBox(0, 16, 0, 16, 0, 16);
        Map<String, Integer> names = new LinkedHashMap<>();
        names.put("minecraft:empty", 0);
        names.put("minecraft:unit_cube", 1);
        VoxelShapesPacket packet = packetOf(List.of(empty, unitCube), names, 0);

        OutputFile output = new VoxelShapesGenerator().generate(contextWith(packet));

        assertArrayEquals("[]".getBytes(StandardCharsets.UTF_8), output.content());
    }

    @Test
    void failsWithIoExceptionWhenCaptureIsNull() {
        GeneratorContext context = new GeneratorContext(
                RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, null, null
        );
        assertThrows(IOException.class, () -> new VoxelShapesGenerator().generate(context));
    }

    @Test
    void failsWhenVoxelShapesPacketIsMissingFromCapture() throws IOException {
        PacketCapture emptyCapture = PacketCapture.fromFixture(emptyFixture(PROTOCOL));
        GeneratorContext context = new GeneratorContext(
                RELEASE, PROTOCOL, null, List.of(), List.of(), List.of(), null, emptyCapture, null
        );
        assertThrows(IOException.class, () -> new VoxelShapesGenerator().generate(context));
    }

    private static VoxelShapesPacket packetOf(
            List<SerializableVoxelShape> shapes,
            Map<String, Integer> nameMap,
            int customShapeCount
    ) {
        VoxelShapesPacket packet = new VoxelShapesPacket();
        packet.setShapes(shapes);
        packet.setNameMap(new LinkedHashMap<>(nameMap));
        packet.setCustomShapeCount(customShapeCount);
        return packet;
    }

    private static SerializableVoxelShape singleBox(int x0, int x1, int y0, int y1, int z0, int z1) {
        return shape(1, 1, 1, List.of((short) 1), pixels(x0, x1), pixels(y0, y1), pixels(z0, z1));
    }

    private static SerializableVoxelShape shape(
            int xSize,
            int ySize,
            int zSize,
            List<Short> storage,
            List<Float> xCoords,
            List<Float> yCoords,
            List<Float> zCoords
    ) {
        SerializableVoxelShape.SerializableCells cells = new SerializableVoxelShape.SerializableCells(
                (short) xSize, (short) ySize, (short) zSize, storage
        );
        return new SerializableVoxelShape(cells, xCoords, yCoords, zCoords);
    }

    private static List<Float> pixels(int... values) {
        List<Float> result = new ArrayList<>(values.length);
        for (int value : values) {
            result.add(value / 16.0f);
        }
        return result;
    }

    private static GeneratorContext contextWith(VoxelShapesPacket voxelShapes) {
        PacketCapture capture = PacketCapture.builder(PROTOCOL)
                .accept(new StartGamePacket())
                .accept(new ItemComponentPacket())
                .accept(new CreativeContentPacket())
                .accept(new CraftingDataPacket())
                .accept(new BiomeDefinitionListPacket())
                .accept(new AvailableEntityIdentifiersPacket())
                .accept(new TrimDataPacket())
                .accept(voxelShapes)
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
}
