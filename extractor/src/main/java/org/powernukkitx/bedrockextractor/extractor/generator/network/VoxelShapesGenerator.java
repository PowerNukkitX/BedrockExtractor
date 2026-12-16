package org.powernukkitx.bedrockextractor.extractor.generator.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.cloudburstmc.protocol.bedrock.data.SerializableVoxelShape;
import org.cloudburstmc.protocol.bedrock.data.SerializableVoxelShape.SerializableCells;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Merges occupied voxel cells into boxes measured in block pixels.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class VoxelShapesGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/voxel_shapes.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        VoxelShapesPacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().voxelShapes();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null) {
            throw new IOException("Missing VoxelShapesPacket");
        }

        List<SerializableVoxelShape> shapes = packet.getShapes();
        Set<Integer> named = new HashSet<>(packet.getNameMap().values());
        JsonArray entries = new JsonArray();
        for (Map.Entry<String, Integer> entry : new TreeMap<>(packet.getNameMap()).entrySet()) {
            String name = entry.getKey();
            if (!name.equals("minecraft:empty") && !name.equals("minecraft:unit_cube")) {
                entries.add(shape(name, shapes.get(entry.getValue())));
            }
        }
        for (int i = 0; i < shapes.size(); i++) {
            if (!named.contains(i)) {
                entries.add(shape(null, shapes.get(i)));
            }
        }
        return new OutputFile(path(), JsonWriter.write(entries, false));
    }

    private static JsonObject shape(String name, SerializableVoxelShape shape) {
        JsonObject entry = new JsonObject();
        if (name != null) {
            entry.addProperty("identifier", name);
        }
        SerializableCells cells = shape.getCells();
        boolean[][][] filled = unpack(cells);
        JsonArray boxes = new JsonArray();
        for (int x = 0; x < cells.getXSize(); x++) {
            for (int y = 0; y < cells.getYSize(); y++) {
                for (int z = 0; z < cells.getZSize(); z++) {
                    if (!filled[x][y][z]) {
                        continue;
                    }
                    int x2 = x + 1;
                    while (x2 < cells.getXSize() && filled[x2][y][z]) {
                        x2++;
                    }
                    int y2 = y + 1;
                    while (y2 < cells.getYSize() && fullSlice(filled, x, x2, y2, y2 + 1, z)) {
                        y2++;
                    }
                    int z2 = z + 1;
                    while (z2 < cells.getZSize() && fullSlice(filled, x, x2, y, y2, z2)) {
                        z2++;
                    }
                    for (int i = x; i < x2; i++) {
                        for (int j = y; j < y2; j++) {
                            Arrays.fill(filled[i][j], z, z2, false);
                        }
                    }
                    JsonArray box = new JsonArray();
                    box.add(point(shape, x, y, z));
                    box.add(point(shape, x2, y2, z2));
                    boxes.add(box);
                }
            }
        }
        entry.add("boxes", boxes);
        return entry;
    }

    private static boolean[][][] unpack(SerializableCells cells) {
        boolean[][][] filled = new boolean[cells.getXSize()][cells.getYSize()][cells.getZSize()];
        int bit = 0;
        for (boolean[][] plane : filled) {
            for (boolean[] row : plane) {
                for (int z = 0; z < row.length; z++) {
                    row[z] = ((cells.getStorage().get(bit >>> 3) >>> (bit & 7)) & 1) != 0;
                    bit++;
                }
            }
        }
        return filled;
    }

    private static boolean fullSlice(boolean[][][] filled, int x, int x2, int y, int y2, int z) {
        for (int i = x; i < x2; i++) {
            for (int j = y; j < y2; j++) {
                if (!filled[i][j][z]) {
                    return false;
                }
            }
        }
        return true;
    }

    private static JsonArray point(SerializableVoxelShape shape, int x, int y, int z) {
        JsonArray point = new JsonArray();
        point.add(Math.round(shape.getXCoordinates().get(x) * 16.0f));
        point.add(Math.round(shape.getYCoordinates().get(y) * 16.0f));
        point.add(Math.round(shape.getZCoordinates().get(z) * 16.0f));
        return point;
    }
}
