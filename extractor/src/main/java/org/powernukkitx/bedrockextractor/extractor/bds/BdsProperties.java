package org.powernukkitx.bedrockextractor.extractor.bds;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Edits server.properties in place, keeping its comments and order.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BdsProperties {
    private BdsProperties() {
    }

    public static void apply(Path serverProperties, Map<String, String> values) throws IOException {
        Map<String, String> pending = new LinkedHashMap<>(values);
        List<String> lines = new ArrayList<>();
        for (String line : Files.readAllLines(serverProperties, StandardCharsets.UTF_8)) {
            int separator = line.indexOf('=');
            String trimmed = line.stripLeading();
            if (separator > 0 && !trimmed.startsWith("#")) {
                String key = line.substring(0, separator).strip();
                if (pending.containsKey(key)) {
                    lines.add(key + "=" + pending.remove(key));
                    continue;
                }
            }
            lines.add(line);
        }
        pending.forEach((key, value) -> lines.add(key + "=" + value));
        Files.write(serverProperties, lines, StandardCharsets.UTF_8);
    }
}
