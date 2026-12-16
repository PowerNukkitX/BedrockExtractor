package org.powernukkitx.bedrockextractor.api.block;

import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.TreeMap;

/**
 * The 32-bit hash the game uses as a block network id when hashed ids are on.
 * FNV 1a over the little endian NBT of the name and the key sorted states, the version is not part of it.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class StateHash {
    private static final int FNV_OFFSET = 0x811c9dc5;
    private static final int FNV_PRIME = 0x01000193;

    private StateHash() {
    }

    public static int of(BlockState state) {
        NbtMapBuilder sortedStates = NbtMap.builder();
        new TreeMap<>(state.states()).forEach(sortedStates::put);
        NbtMap tag = NbtMap.builder()
                .putString("name", state.name())
                .putCompound("states", sortedStates.build())
                .build();
        int hash = FNV_OFFSET;
        for (byte b : littleEndian(tag)) {
            hash ^= b & 0xff;
            hash *= FNV_PRIME;
        }
        return hash;
    }

    private static byte[] littleEndian(NbtMap tag) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (NBTOutputStream out = NbtUtils.createWriterLE(bytes)) {
            out.writeTag(tag);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }
}
