package org.powernukkitx.bedrockextractor.extractor.generator.misc;

import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Writes the server's disconnection messages in their original order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class DisconnectionErrorMessagingGenerator implements Generator {
    @Override
    public String path() {
        return "gamedata/disconnection_error_messaging.json";
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        Path file = context.serverDir().resolve("definitions/disconnection_errors/disconnection_error_messaging.json");
        JsonObject root = JsonInput.readObject(file);
        if (!root.has("FallbackStrings") || !root.has("Themes")) {
            throw new IOException("Expected FallbackStrings and Themes in " + file);
        }
        return new OutputFile(path(), JsonWriter.write(root, true));
    }
}
