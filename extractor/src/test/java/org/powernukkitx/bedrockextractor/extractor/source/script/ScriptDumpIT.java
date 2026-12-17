package org.powernukkitx.bedrockextractor.extractor.source.script;

import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the script dump against a copy of a live server and records the result as the test fixture.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
@Tag("live")
@Timeout(420)
class ScriptDumpIT {
    private static final Path FIXTURE = Path.of("src/test/resources/script/dump.json");

    @TempDir
    Path temp;

    @Test
    void dumpsPerBlockStateRanges() throws Exception {
        String configured = System.getProperty("bds.dir");
        assertNotNull(configured, "Set -Dbds.dir to an installed server directory");
        Path server = temp.resolve("srv");
        copyTree(Path.of(configured), server);

        ScriptDump dump = ScriptDumpRunner.run(server, "extractor", Duration.ofMinutes(5));

        Map<String, Map<String, List<Object>>> blocks = dump.blockStateValues();
        assertTrue(blocks.size() > 1500, "only " + blocks.size() + " blocks");
        assertEquals(Map.of(), blocks.get("minecraft:air"));
        assertEquals(range(8), blocks.get("minecraft:wheat").get("growth"));
        assertEquals(range(16), blocks.get("minecraft:chalkboard").get("direction"));
        assertEquals(range(6), blocks.get("minecraft:activator_rail").get("rail_direction"));
        assertEquals(range(10), blocks.get("minecraft:rail").get("rail_direction"));
        assertEquals(range(3), blocks.get("minecraft:cocoa").get("age"));
        assertEquals(range(6), blocks.get("minecraft:chorus_flower").get("age"));
        assertEquals(List.of("south", "west", "north", "east"),
                blocks.get("minecraft:deprecated_anvil").get("minecraft:cardinal_direction"));

        assertEquals(4, dump.enchantments().get("protection"));
        assertTrue(dump.effects().contains("minecraft:speed"));
        assertEquals(new ScriptDump.Color(112, 112, 112, 255), dump.blockColors().get("minecraft:stone").colorOf(Map.of()));
        for (String block : blocks.keySet()) {
            assertTrue(dump.blockColors().containsKey(block), "no colors for " + block);
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("blocks", blocks);
        root.put("blockTags", dump.blockTags());
        root.put("itemTags", dump.itemTags());
        root.put("enchantments", dump.enchantments());
        root.put("effects", dump.effects());
        root.put("blockColors", colorsJson(dump.blockColors()));
        String json = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root) + "\n";
        assertEquals(dump, ScriptDump.fromJson(json));
        Files.writeString(FIXTURE, json, StandardCharsets.UTF_8);
    }

    private static Map<String, Object> colorsJson(Map<String, ScriptDump.BlockColors> colors) {
        Map<String, Object> json = new LinkedHashMap<>();
        colors.forEach((block, blockColors) -> {
            List<Object> entries = blockColors.entries().stream()
                    .map(entry -> (Object) List.of(entry.getKey(), List.of(
                            entry.getValue().red(), entry.getValue().green(), entry.getValue().blue(), entry.getValue().alpha())))
                    .toList();
            Map<String, Object> blockJson = new LinkedHashMap<>();
            blockJson.put("defaults", blockColors.defaults());
            blockJson.put("entries", entries);
            json.put(block, blockJson);
        });
        return json;
    }

    private static List<Object> range(int size) {
        return IntStream.range(0, size).mapToObj(i -> (Object) i).toList();
    }

    private static void copyTree(Path source, Path target) throws IOException {
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path path : (Iterable<Path>) walk::iterator) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.copy(path, destination, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
        }
    }
}
