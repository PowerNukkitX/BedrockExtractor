package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

/**
 * Writes block properties in block identifier order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BlockDefinitionsGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/block_definitions.nbt";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        StartGamePacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().startGame();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null) {
            throw new IOException("Missing StartGamePacket");
        }

        List<NbtMap> properties = packet.getBlockProperties().stream()
                .sorted(Comparator.comparing(BlockPropertyData::getName))
                .map(block -> NbtMap.builder()
                        .putString("name", block.getName())
                        .putCompound("properties", block.getProperties())
                        .build())
                .toList();
        NbtMap root = NbtMap.builder().putList("properties", NbtType.COMPOUND, properties).build();
        return new OutputFile(path(), NbtWriter.writeGzip(root));
    }
}
