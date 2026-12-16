package org.powernukkitx.bedrockextractor.api.output;

import com.google.gson.FormattingStyle;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;

import java.nio.charset.StandardCharsets;

/**
 * Pretty output defaults to a 2 space indent and ends with a newline. Compact output adds no whitespace.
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
        return pretty ? writeIndented(json, 2) : COMPACT.toJson(json).getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] writeIndented(JsonElement json, int indent) {
        if (indent < 1) {
            throw new IllegalArgumentException("Indent must be positive");
        }
        Gson gson = indent == 2 ? PRETTY : PRETTY.newBuilder()
                .setFormattingStyle(FormattingStyle.PRETTY.withIndent(" ".repeat(indent)))
                .create();
        return (gson.toJson(json) + "\n").getBytes(StandardCharsets.UTF_8);
    }
}
