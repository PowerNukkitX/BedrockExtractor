package org.powernukkitx.bedrockextractor.extractor.generator.script;

import com.google.gson.JsonArray;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.TreeSet;

/**
 * Writes every effect id the script API knows, sorted.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
public final class EffectsGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/effects.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        if (context.script() == null || context.script().effects().isEmpty()) {
            throw new IOException("No effects in the script dump for " + path());
        }
        JsonArray json = new JsonArray();
        new TreeSet<>(context.script().effects()).forEach(json::add);
        return new OutputFile(path(), JsonWriter.write(json, true));
    }
}
