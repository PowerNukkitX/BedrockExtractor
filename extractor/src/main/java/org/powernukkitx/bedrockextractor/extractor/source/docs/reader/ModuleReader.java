package org.powernukkitx.bedrockextractor.extractor.source.docs.reader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Shared parsing for the vanilla data documentation modules. Every failure names the module file.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
final class ModuleReader {
    private ModuleReader() {
    }

    static JsonObject read(Path modulesDir, String fileName) {
        Path file = modulesDir.resolve(fileName);
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Could not read " + fileName + ": " + e.getMessage(), e);
        }
    }

    static <T> List<T> map(JsonArray array, String fileName, Function<JsonObject, T> mapper) {
        List<T> result = new ArrayList<>(array.size());
        for (JsonElement element : array) {
            try {
                result.add(mapper.apply(element.getAsJsonObject()));
            } catch (IllegalStateException e) {
                throw e.getMessage() != null && e.getMessage().contains(fileName) ? e : new IllegalStateException(fileName + ": " + e.getMessage(), e);
            } catch (RuntimeException e) {
                throw new IllegalStateException(fileName + ": malformed entry " + element, e);
            }
        }
        return result;
    }

    static JsonArray array(JsonObject root, String key, String fileName) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonArray()) {
            throw new IllegalStateException(fileName + ": missing array '" + key + "'");
        }
        return element.getAsJsonArray();
    }
}
