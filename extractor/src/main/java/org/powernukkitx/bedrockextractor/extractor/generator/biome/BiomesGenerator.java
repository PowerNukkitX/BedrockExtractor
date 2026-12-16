package org.powernukkitx.bedrockextractor.extractor.generator.biome;

import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Writes biome names to numeric ids, ordered by id. Ids only come from the docs, the biome packet leaves them out for vanilla.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BiomesGenerator implements Generator {
    public static final String PATH = "gamedata/biomes.json";

    @Override
    public String path() {
        return PATH;
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        List<DocBiome> biomes = new ArrayList<>(context.docBiomes());
        if (biomes.isEmpty()) {
            throw new IOException("No documented biomes for " + PATH);
        }
        biomes.sort(Comparator.comparingInt(DocBiome::numericId));
        Set<Integer> ids = new HashSet<>();
        JsonObject json = new JsonObject();
        for (DocBiome biome : biomes) {
            String name = namespaced(biome.id());
            if (!ids.add(biome.numericId()) || json.has(name)) {
                throw new IOException("Duplicate biome " + name + " " + biome.numericId());
            }
            json.addProperty(name, biome.numericId());
        }
        return new OutputFile(PATH, JsonWriter.write(json, true));
    }

    static String namespaced(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
}
