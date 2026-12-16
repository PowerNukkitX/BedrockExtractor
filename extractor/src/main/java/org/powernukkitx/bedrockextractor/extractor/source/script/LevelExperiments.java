package org.powernukkitx.bedrockextractor.extractor.source.script;

import org.cloudburstmc.nbt.NBTInputStream;
import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Turns on the Beta APIs experiment in a Bedrock level.dat file.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class LevelExperiments {
    private static final int HEADER_BYTES = 8;

    private LevelExperiments() {
    }

    public static void enableBetaApis(Path levelDat) throws IOException {
        byte[] raw = Files.readAllBytes(levelDat);
        if (raw.length < HEADER_BYTES) {
            throw new IOException("level.dat is shorter than the 8 byte header " + levelDat);
        }
        ByteBuffer header = ByteBuffer.wrap(raw, 0, HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN);
        int storageVersion = header.getInt();
        int payloadLength = header.getInt();
        if (payloadLength != raw.length - HEADER_BYTES) {
            throw new IOException("level.dat payload length " + payloadLength + " does not match file size " + (raw.length - HEADER_BYTES));
        }

        NbtMap root;
        try (NBTInputStream in = NbtUtils.createReaderLE(new ByteArrayInputStream(raw, HEADER_BYTES, payloadLength))) {
            Object tag = in.readTag();
            if (!(tag instanceof NbtMap map)) {
                throw new IOException("Expected root NBT compound in " + levelDat);
            }
            root = map;
        }

        NbtMap experiments = root.getCompound("experiments", NbtMap.EMPTY).toBuilder()
                .putByte("gametest", (byte) 1)
                .putByte("experiments_ever_used", (byte) 1)
                .putByte("saved_with_toggled_experiments", (byte) 1)
                .build();
        NbtMap updated = root.toBuilder()
                .putCompound("experiments", experiments)
                .build();

        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        try (NBTOutputStream out = NbtUtils.createWriterLE(payload)) {
            out.writeTag(updated);
        }
        byte[] body = payload.toByteArray();
        ByteBuffer output = ByteBuffer.allocate(HEADER_BYTES + body.length).order(ByteOrder.LITTLE_ENDIAN);
        output.putInt(storageVersion).putInt(body.length).put(body);
        Files.write(levelDat, output.array());
    }
}
