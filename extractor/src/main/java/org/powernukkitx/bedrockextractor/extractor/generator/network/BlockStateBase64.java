package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.nbt.NbtUtils;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.NameHash;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.TreeMap;

/**
 * Encodes block states and item tags as little endian NBT for JSON item entries.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
final class BlockStateBase64 {
    private BlockStateBase64() {
    }

    static String encode(BlockPalette palette, int runtimeId) throws IOException {
        BlockState state = palette == null ? null : palette.byHash(runtimeId);
        if (state == null) {
            throw new IOException("Unknown block runtime ID " + runtimeId);
        }
        NbtMap tag = NbtMap.builder()
                .putInt("network_id", runtimeId)
                .putLong("name_hash", NameHash.of(state.name()))
                .putString("name", state.name())
                .putInt("version", state.version())
                .putCompound("states", sorted(state.states()))
                .build();
        return littleEndian(tag);
    }

    static String encodeTag(NbtMap tag) throws IOException {
        return littleEndian(sorted(tag));
    }

    private static NbtMap sorted(NbtMap map) {
        NbtMapBuilder result = NbtMap.builder();
        new TreeMap<>(map).forEach((key, value) -> result.put(key, sortedValue(value)));
        return result.build();
    }

    private static Object sortedValue(Object value) {
        return switch (value) {
            case NbtMap map -> sorted(map);
            case NbtList<?> list -> sorted(list);
            default -> value;
        };
    }

    private static <T> NbtList<T> sorted(NbtList<T> list) {
        return new NbtList<>(list.getType(), list.stream()
                .map(BlockStateBase64::sortedValue)
                .map(list.getType().getTagClass()::cast)
                .toList());
    }

    private static String littleEndian(NbtMap tag) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (NBTOutputStream out = NbtUtils.createWriterLE(bytes)) {
            out.writeTag(tag);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }
}
