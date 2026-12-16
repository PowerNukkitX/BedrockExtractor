package org.powernukkitx.bedrockextractor.extractor.bds;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks edits to server properties and the order of appended keys.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BdsPropertiesTest {
    @Test
    void updatesInPlaceAndAppendsInMapOrder(@TempDir Path temp) throws IOException {
        Path file = temp.resolve("server.properties");
        Files.writeString(file, """
                # server-name=example
                server-name=old

                server-portv6=19133
                # Port
                server-port=19132
                """);
        var values = new LinkedHashMap<String, String>();
        values.put("server-port", "20000");
        values.put("view-distance", "12");
        values.put("server-name", "name=world");
        values.put("allow-list", "true");
        BdsProperties.apply(file, values);
        assertEquals("""
                # server-name=example
                server-name=name=world

                server-portv6=19133
                # Port
                server-port=20000
                view-distance=12
                allow-list=true
                """, Files.readString(file));
    }
}
