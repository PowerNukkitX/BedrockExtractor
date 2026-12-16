package org.powernukkitx.bedrockextractor.extractor.source.docs.reader;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocProperty;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.PropertyType;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads blocks from mojang-blocks.json, resolving each property name against the module's global property list.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class DocsBlocks {
    static final String FILE = "mojang-blocks.json";

    private DocsBlocks() {
    }

    public static List<DocBlock> load(Path modulesDir) {
        JsonObject root = ModuleReader.read(modulesDir, FILE);
        Map<String, DocProperty> properties = new HashMap<>();
        for (DocProperty property : ModuleReader.map(ModuleReader.array(root, "block_properties", FILE), FILE, DocsBlocks::property)) {
            if (properties.put(property.name(), property) != null) {
                throw new IllegalStateException(FILE + ": duplicate property " + property.name());
            }
        }
        return ModuleReader.map(ModuleReader.array(root, "data_items", FILE), FILE, item -> {
            String id = item.get("name").getAsString();
            List<DocProperty> blockProperties = new ArrayList<>();
            for (JsonElement reference : item.getAsJsonArray("properties")) {
                String name = reference.getAsJsonObject().get("name").getAsString();
                DocProperty property = properties.get(name);
                if (property == null) {
                    throw new IllegalStateException(FILE + ": block " + id + " references undefined property " + name);
                }
                blockProperties.add(property);
            }
            return new DocBlock(id, blockProperties);
        });
    }

    private static DocProperty property(JsonObject json) {
        String name = json.get("name").getAsString();
        PropertyType type = PropertyType.valueOf(json.get("type").getAsString().toUpperCase(Locale.ROOT));
        List<Object> values = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("values")) {
            JsonElement value = element.getAsJsonObject().get("value");
            values.add(switch (type) {
                case BOOL -> {
                    if (!value.getAsJsonPrimitive().isBoolean()) {
                        throw new IllegalStateException(FILE + ": property " + name + " has non boolean value " + value);
                    }
                    yield value.getAsBoolean();
                }
                case INT -> {
                    if (!value.getAsJsonPrimitive().isNumber()) {
                        throw new IllegalStateException(FILE + ": property " + name + " has non numeric value " + value);
                    }
                    yield value.getAsInt();
                }
                case STRING -> value.getAsString();
            });
        }
        return new DocProperty(name, type, values);
    }
}
