package org.powernukkitx.bedrockextractor.extractor.generator.network;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.cloudburstmc.protocol.bedrock.data.TrimMaterial;
import org.cloudburstmc.protocol.bedrock.data.TrimPattern;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.Comparator;

/**
 * Writes armor trim patterns and materials in identifier order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class TrimDataGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/trim_data.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        TrimDataPacket packet;
        try {
            packet = context.capture() == null ? null : context.capture().trimData();
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage(), e);
        }
        if (packet == null) {
            throw new IOException("Missing TrimDataPacket");
        }

        JsonArray patterns = new JsonArray();
        packet.getPatterns().stream().sorted(Comparator.comparing(TrimPattern::getPatternId)).forEach(pattern -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("itemName", pattern.getItemName());
            entry.addProperty("patternId", pattern.getPatternId());
            patterns.add(entry);
        });
        JsonArray materials = new JsonArray();
        packet.getMaterials().stream().sorted(Comparator.comparing(TrimMaterial::getMaterialId)).forEach(material -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("materialId", material.getMaterialId());
            entry.addProperty("color", material.getColor());
            entry.addProperty("itemName", material.getItemName());
            materials.add(entry);
        });
        JsonObject root = new JsonObject();
        root.add("patterns", patterns);
        root.add("materials", materials);
        return new OutputFile(path(), JsonWriter.write(root, true));
    }
}
