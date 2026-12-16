package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;

/**
 * Writes the entity identifiers compound as received from the server.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class EntityIdentifiersGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/entity_identifiers.nbt";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        AvailableEntityIdentifiersPacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().entityIdentifiers();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null || packet.getIdentifiers() == null) {
            throw new IOException("Missing AvailableEntityIdentifiersPacket data");
        }
        return new OutputFile(path(), NbtWriter.writeGzip(packet.getIdentifiers()));
    }
}
