package org.powernukkitx.bedrockextractor.api.output;

import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Writes NBT files in the big endian, GZIP compressed encoding type.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class NbtWriter {
    private NbtWriter() {
    }

    public static byte[] writeGzip(NbtMap root) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (NBTOutputStream out = NbtUtils.createGZIPWriter(bytes)) {
            out.writeTag(root);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }
}
