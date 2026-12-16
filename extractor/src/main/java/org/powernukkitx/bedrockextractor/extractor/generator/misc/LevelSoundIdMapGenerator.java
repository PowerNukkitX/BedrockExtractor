package org.powernukkitx.bedrockextractor.extractor.generator.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Maps level sound names to their numeric protocol IDs.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class LevelSoundIdMapGenerator implements Generator {
    @Override
    public String path() {
        return "mappings/level_sound_id_map.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        Path file = context.serverDir().resolve("docs/json_schemas/protocol/LevelSoundEvent.json");
        JsonObject schema = JsonInput.readObject(file);
        if (!(schema.get("enum") instanceof JsonArray names) || !(schema.get("x-enum-binary-value") instanceof JsonArray ids)) {
            throw new IOException("Expected enum and x-enum-binary-value arrays in " + file);
        }
        if (names.size() != ids.size()) {
            throw new IOException("Different lengths for enum and x-enum-binary-value in " + file);
        }

        SortedMap<String, Integer> sounds = new TreeMap<>();
        Set<Integer> seenIds = new HashSet<>();
        for (int i = 0; i < names.size(); i++) {
            if (!(names.get(i) instanceof JsonPrimitive key) || !key.isString()) {
                throw new IOException("Invalid sound name at index " + i + " in " + file);
            }
            if (!(ids.get(i) instanceof JsonPrimitive value) || !value.isNumber()) {
                throw new IOException("Invalid sound ID at index " + i + " in " + file);
            }
            String name = key.getAsString();
            int id;
            try {
                id = Integer.parseInt(value.getAsString());
            } catch (NumberFormatException e) {
                throw new IOException("Invalid sound ID at index " + i + " in " + file, e);
            }
            if (sounds.put(name, id) != null) {
                throw new IOException("Duplicate sound name " + name + " in " + file);
            }
            if (!seenIds.add(id)) {
                throw new IOException("Duplicate sound ID " + id + " in " + file);
            }
        }
        sounds.remove("undefined");
        JsonObject result = new JsonObject();
        sounds.forEach(result::addProperty);
        return new OutputFile(path(), JsonWriter.writeIndented(result, 4));
    }
}
