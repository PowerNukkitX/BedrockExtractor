package org.powernukkitx.bedrockextractor.extractor.generator.misc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Reads a JSON object from a server file.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
final class JsonInput {
    private JsonInput() {
    }

    static JsonObject readObject(Path file) throws IOException {
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException("Expected a JSON object in " + file, e);
        }
    }
}
