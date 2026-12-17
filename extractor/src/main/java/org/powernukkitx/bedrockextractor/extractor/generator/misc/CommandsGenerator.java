package org.powernukkitx.bedrockextractor.extractor.generator.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Writes the public command list and its enums from the server docs, both sorted by name.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
public final class CommandsGenerator implements Generator {
    static final String SOURCE = "docs/command_modules/mojang-commands.json";

    @Override
    public String path() {
        return "gamedata/commands.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        Path file = context.serverDir().resolve(SOURCE);
        JsonObject root = JsonInput.readObject(file);
        JsonObject json = new JsonObject();
        json.add("commands", sortedByName(root, "commands", file));
        json.add("command_enums", sortedByName(root, "command_enums", file));
        return new OutputFile(path(), JsonWriter.write(json, true));
    }

    private static JsonArray sortedByName(JsonObject root, String key, Path file) throws IOException {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonArray()) {
            throw new IOException("Expected " + key + " array in " + file);
        }
        List<JsonObject> entries = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (!entry.isJsonObject() || !entry.getAsJsonObject().has("name")) {
                throw new IOException("Expected named objects in " + key + " of " + file);
            }
            entries.add(entry.getAsJsonObject());
        }
        entries.sort(Comparator.comparing(entry -> entry.get("name").getAsString()));
        JsonArray sorted = new JsonArray();
        entries.forEach(sorted::add);
        return sorted;
    }
}
