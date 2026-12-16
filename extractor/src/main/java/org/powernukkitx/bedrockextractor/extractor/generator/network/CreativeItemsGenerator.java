package org.powernukkitx.bedrockextractor.extractor.generator.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemGroup;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;

/**
 * Writes the creative inventory groups and items in packet order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class CreativeItemsGenerator implements Generator {
    public static final String PATH = "gamedata/creative_items.json";
    private static final String EMPTY = "minecraft:empty";

    @Override
    public String path() {
        return PATH;
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        CreativeContentPacket packet = context.capture() == null ? null : context.capture().creativeContent();
        if (packet == null) {
            throw new IOException("No creative content packet for " + PATH);
        }
        JsonArray groups = new JsonArray();
        for (CreativeItemGroup group : packet.getGroups()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("creative_category", group.getCategory().ordinal());
            entry.addProperty("name", group.getName());
            entry.add("icon", item(context, group.getIcon()));
            groups.add(entry);
        }
        JsonArray items = new JsonArray();
        for (CreativeItemData data : packet.getContents()) {
            JsonObject entry = item(context, data.getItem());
            entry.addProperty("group_index", data.getGroupId());
            items.add(entry);
        }
        JsonObject root = new JsonObject();
        root.add("groups", groups);
        root.add("items", items);
        return new OutputFile(PATH, JsonWriter.write(root, true));
    }

    private static JsonObject item(GeneratorContext context, ItemData item) throws IOException {
        JsonObject entry = new JsonObject();
        if (item == null || item.getDefinition() == null || item.getDefinition().getRuntimeId() == 0) {
            // groups without a name carry an air icon
            entry.addProperty("id", EMPTY);
            return entry;
        }
        entry.addProperty("id", item.getDefinition().getIdentifier());
        if (item.getDamage() != 0) {
            entry.addProperty("damage", item.getDamage());
        }
        NbtMap tag = item.getTag();
        if (tag != null && !tag.isEmpty()) {
            entry.addProperty("nbt_b64", BlockStateBase64.encodeTag(tag));
        }
        if (item.getBlockDefinition() != null && item.getBlockDefinition().getRuntimeId() != 0) {
            entry.addProperty("block_state_b64", BlockStateBase64.encode(context.palette(), item.getBlockDefinition().getRuntimeId()));
        }
        return entry;
    }
}
