package org.powernukkitx.bedrockextractor.api.output;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;

import java.nio.charset.StandardCharsets;

/**
 * Pretty output uses a 2 space indent and ends with a newline, compact output has no whitespace at all.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class JsonWriter {
    private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Gson COMPACT = new GsonBuilder().disableHtmlEscaping().create();

    private JsonWriter() {
    }

    public static byte[] write(JsonElement json, boolean pretty) {
        String text = pretty ? PRETTY.toJson(json) + "\n" : COMPACT.toJson(json);
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
