package org.powernukkitx.bedrockextractor.extractor.generator.block;

import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.NameHash;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Writes the block palette as a GZIP NBT list in palette order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BlockPaletteGenerator implements Generator {
    public static final String PATH = "gamedata/block_palette.nbt";

    @Override
    public String path() {
        return PATH;
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        BlockPalette palette = context.palette();
        if (palette == null) {
            throw new IOException("No block palette to write");
        }
        List<NbtMap> blocks = new ArrayList<>(palette.states().size());
        for (BlockState state : palette.states()) {
            blocks.add(entry(state));
        }
        NbtMap root = NbtMap.builder().putList("blocks", NbtType.COMPOUND, new NbtList<>(NbtType.COMPOUND, blocks)).build();
        return new OutputFile(PATH, NbtWriter.writeGzip(root));
    }

    static NbtMap entry(BlockState state) {
        return NbtMap.builder()
                .putInt("network_id", StateHash.of(state))
                .putLong("name_hash", NameHash.of(state.name()))
                .putString("name", state.name())
                .putInt("version", state.version())
                .putCompound("states", NbtMap.fromMap(new TreeMap<>(state.states())))
                .build();
    }
}
