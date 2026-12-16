package org.powernukkitx.bedrockextractor.extractor.source.docs.reader;

import java.nio.file.Path;
import java.util.List;

/**
 * Reads item identifiers from mojang-items.json.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class DocsItems {
    static final String FILE = "mojang-items.json";

    private DocsItems() {
    }

    public static List<String> load(Path modulesDir) {
        return ModuleReader.map(ModuleReader.array(ModuleReader.read(modulesDir, FILE), "data_items", FILE), FILE,
                item -> item.get("name").getAsString());
    }
}
