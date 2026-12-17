package org.powernukkitx.bedrockextractor.extractor.generator.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes every enchantment the script API knows with its max level, sorted by id.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
public final class EnchantmentsGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/enchantments.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        if (context.script() == null || context.script().enchantments().isEmpty()) {
            throw new IOException("No enchantments in the script dump for " + path());
        }
        JsonArray json = new JsonArray();
        for (Map.Entry<String, Integer> enchantment : new TreeMap<>(context.script().enchantments()).entrySet()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", enchantment.getKey());
            entry.addProperty("max_level", enchantment.getValue());
            json.add(entry);
        }
        return new OutputFile(path(), JsonWriter.write(json, true));
    }
}
