package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;

/**
 * Writes item component compounds in registry order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class ItemComponentsGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/item_components.nbt";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        ItemComponentPacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().itemRegistry();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null) {
            throw new IOException("Missing ItemComponentPacket");
        }

        NbtMapBuilder root = NbtMap.builder();
        for (ItemDefinition item : packet.getItems()) {
            NbtMap data = item.getComponentData();
            if (item.isComponentBased() || (data != null && !data.isEmpty())) {
                root.putCompound(item.getIdentifier(), data == null ? NbtMap.EMPTY : data);
            }
        }
        return new OutputFile(path(), NbtWriter.writeGzip(root.build()));
    }
}
