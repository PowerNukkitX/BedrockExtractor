package org.powernukkitx.bedrockextractor.extractor.generator.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.Comparator;

/**
 * Writes the item registry in identifier order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class ItemPaletteGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/item_palette.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        JsonArray items = new JsonArray();
        registry(context).getItems().stream().sorted(Comparator.comparing(ItemDefinition::getIdentifier)).forEach(item -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", item.getIdentifier());
            entry.addProperty("id", item.getRuntimeId());
            entry.addProperty("version", item.getVersion().ordinal());
            entry.addProperty("component_based", item.isComponentBased());
            items.add(entry);
        });
        JsonObject root = new JsonObject();
        root.add("items", items);
        return new OutputFile(path(), JsonWriter.write(root, true));
    }

    static ItemComponentPacket registry(GeneratorContext context) throws IOException {
        try {
            ItemComponentPacket packet = context.capture() == null ? null : context.capture().itemRegistry();
            if (packet == null) {
                throw new IOException("Missing ItemComponentPacket");
            }
            return packet;
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
    }
}
