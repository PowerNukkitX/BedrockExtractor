package org.powernukkitx.bedrockextractor.extractor.source.script;

import org.cloudburstmc.nbt.NBTInputStream;
import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks turning on the Beta APIs experiment in level.dat.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class LevelExperimentsTest {
    @TempDir
    Path temp;

    @Test
    void addsExperimentsAndKeepsEverythingElse() throws IOException {
        NbtMap root = NbtMap.builder()
                .putString("LevelName", "extractor")
                .putInt("StorageVersion", 10)
                .putCompound("experiments", NbtMap.builder().putByte("data_driven_biomes", (byte) 1).build())
                .build();
        Path levelDat = write(10, root);

        LevelExperiments.enableBetaApis(levelDat);

        byte[] raw = Files.readAllBytes(levelDat);
        ByteBuffer header = ByteBuffer.wrap(raw, 0, 8).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(10, header.getInt());
        assertEquals(raw.length - 8, header.getInt());
        NbtMap written = read(raw);
        assertEquals("extractor", written.getString("LevelName"));
        assertEquals(10, written.getInt("StorageVersion"));
        NbtMap experiments = written.getCompound("experiments");
        assertEquals((byte) 1, experiments.getByte("gametest"));
        assertEquals((byte) 1, experiments.getByte("experiments_ever_used"));
        assertEquals((byte) 1, experiments.getByte("saved_with_toggled_experiments"));
        assertEquals((byte) 1, experiments.getByte("data_driven_biomes"));
        assertEquals(4, experiments.size());
        assertEquals(3, written.size());
    }

    @Test
    void createsExperimentsCompoundWhenAbsentAndIsIdempotent() throws IOException {
        Path levelDat = write(9, NbtMap.builder().putString("LevelName", "x").build());
        LevelExperiments.enableBetaApis(levelDat);
        byte[] once = Files.readAllBytes(levelDat);
        LevelExperiments.enableBetaApis(levelDat);
        assertEquals(Arrays.toString(once), Arrays.toString(Files.readAllBytes(levelDat)));
        NbtMap experiments = read(once).getCompound("experiments");
        assertEquals((byte) 1, experiments.getByte("gametest"));
        assertEquals(3, experiments.size());
    }

    @Test
    void rejectsMissingFileAndBadLength() throws IOException {
        assertThrows(IOException.class, () -> LevelExperiments.enableBetaApis(temp.resolve("nope.dat")));
        Path levelDat = write(10, NbtMap.builder().putString("LevelName", "x").build());
        byte[] raw = Files.readAllBytes(levelDat);
        ByteBuffer.wrap(raw, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(raw.length);
        Files.write(levelDat, raw);
        assertThrows(IOException.class, () -> LevelExperiments.enableBetaApis(levelDat));
    }

    private Path write(int version, NbtMap root) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        try (NBTOutputStream out = NbtUtils.createWriterLE(payload)) {
            out.writeTag(root);
        }
        byte[] body = payload.toByteArray();
        ByteBuffer file = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        file.putInt(version).putInt(body.length).put(body);
        Path path = temp.resolve("level.dat");
        Files.write(path, file.array());
        return path;
    }

    private static NbtMap read(byte[] raw) throws IOException {
        try (NBTInputStream in = NbtUtils.createReaderLE(new ByteArrayInputStream(raw, 8, raw.length - 8))) {
            return (NbtMap) in.readTag();
        }
    }
}
