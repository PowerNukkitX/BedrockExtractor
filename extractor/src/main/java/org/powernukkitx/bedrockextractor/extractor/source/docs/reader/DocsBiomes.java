package org.powernukkitx.bedrockextractor.extractor.source.docs.reader;

import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;

import java.nio.file.Path;
import java.util.List;

/**
 * Reads biome ids from mojang-biomes.json.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class DocsBiomes {
    static final String FILE = "mojang-biomes.json";

    private DocsBiomes() {
    }

    public static List<DocBiome> load(Path modulesDir) {
        return ModuleReader.map(ModuleReader.array(ModuleReader.read(modulesDir, FILE), "data_items", FILE), FILE,
                item -> new DocBiome(item.get("name").getAsString(), item.get("id").getAsInt()));
    }
}
