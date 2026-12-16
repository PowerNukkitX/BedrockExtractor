package org.powernukkitx.bedrockextractor.extractor.generator.block;

import org.cloudburstmc.nbt.NBTInputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.nbt.NbtUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Reads the block state version the server writes, from the structure files its behavior packs ship.
 * No packet carries it, but every saved block state has it.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BlockStateVersion {
    private BlockStateVersion() {
    }

    public static int read(Path serverDir) throws IOException {
        Path packs = serverDir.resolve("behavior_packs");
        List<Path> files;
        try (Stream<Path> walk = Files.walk(packs)) {
            files = walk.filter(path -> path.getFileName().toString().endsWith(".mcstructure")).sorted().toList();
        }
        int newest = -1;
        for (Path file : files) {
            for (NbtMap state : palette(file)) {
                newest = Math.max(newest, state.getInt("version", -1));
            }
        }
        if (newest < 0) {
            throw new IOException("No block state version found in structures under " + packs);
        }
        return newest;
    }

    private static List<NbtMap> palette(Path file) throws IOException {
        NbtMap root;
        try (InputStream in = Files.newInputStream(file); NBTInputStream nbt = NbtUtils.createReaderLE(in)) {
            root = (NbtMap) nbt.readTag();
        }
        return root.getCompound("structure")
                .getCompound("palette")
                .getCompound("default")
                .getList("block_palette", NbtType.COMPOUND);
    }
}
