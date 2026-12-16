package org.powernukkitx.bedrockextractor.extractor.generator.biome;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Maps Java Edition biome names to Bedrock numeric ids.
 * The name table is bundled since the game never exposes Java names, only the ids come from the server.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BiomeMappingGenerator implements Generator {
    public static final String PATH = "mappings/biomes.json";
    static final String NAMES = "/biome_java_names.json";

    @Override
    public String path() {
        return PATH;
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        Map<String, Integer> ids = new HashMap<>();
        for (DocBiome biome : context.docBiomes()) {
            ids.put(BiomesGenerator.namespaced(biome.id()), biome.numericId());
        }
        Map<String, String> names = new TreeMap<>();
        for (Map.Entry<String, JsonElement> entry : names().entrySet()) {
            names.put(entry.getKey(), entry.getValue().getAsString());
        }
        JsonObject json = new JsonObject();
        for (Map.Entry<String, String> entry : names.entrySet()) {
            Integer id = ids.get(entry.getValue());
            if (id == null) {
                throw new IOException("Biome " + entry.getValue() + " for " + entry.getKey() + " is not documented");
            }
            JsonObject value = new JsonObject();
            value.addProperty("bedrock_id", id);
            json.add(entry.getKey(), value);
        }
        // this file has no trailing newline
        byte[] pretty = JsonWriter.write(json, true);
        return new OutputFile(PATH, Arrays.copyOf(pretty, pretty.length - 1));
    }

    private static JsonObject names() throws IOException {
        try (InputStream in = BiomeMappingGenerator.class.getResourceAsStream(NAMES)) {
            if (in == null) {
                throw new IOException("Missing resource " + NAMES);
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
