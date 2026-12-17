package org.powernukkitx.bedrockextractor.extractor.generator.block;

import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Writes the map color of every palette state, keyed by network id in palette order.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
public final class BlockColorGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/block_color.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        if (context.palette() == null || context.script() == null || context.script().blockColors().isEmpty()) {
            throw new IOException("No palette or block colors for " + path());
        }
        JsonObject json = new JsonObject();
        for (BlockState state : context.palette().states()) {
            ScriptDump.BlockColors colors = context.script().blockColors().get(state.name());
            ScriptDump.Color color = colors == null ? null : colors.colorOf(scriptStates(state));
            if (color == null) {
                throw new IOException("No map color for " + state.name() + " " + state.states());
            }
            JsonObject entry = new JsonObject();
            entry.addProperty("r", color.red());
            entry.addProperty("g", color.green());
            entry.addProperty("b", color.blue());
            entry.addProperty("a", color.alpha());
            json.add(Integer.toString(StateHash.of(state)), entry);
        }
        return new OutputFile(path(), JsonWriter.write(json, true));
    }

    // the palette keeps booleans as bytes, the script dump as booleans
    private static Map<String, Object> scriptStates(BlockState state) {
        Map<String, Object> states = new LinkedHashMap<>();
        state.states().forEach((key, value) -> states.put(key, value instanceof Byte b ? b != 0 : value));
        return states;
    }
}
