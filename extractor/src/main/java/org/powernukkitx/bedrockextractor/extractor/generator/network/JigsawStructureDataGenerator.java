package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;

/**
 * Writes the jigsaw structure compound as received from the server.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class JigsawStructureDataGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/jigsaw_structure_data.nbt";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        JigsawStructureDataPacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().jigsawStructureData();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null || packet.getJigsawStructureDataTag() == null) {
            throw new IOException("Missing JigsawStructureDataPacket data");
        }
        return new OutputFile(path(), NbtWriter.writeGzip(packet.getJigsawStructureDataTag()));
    }
}
