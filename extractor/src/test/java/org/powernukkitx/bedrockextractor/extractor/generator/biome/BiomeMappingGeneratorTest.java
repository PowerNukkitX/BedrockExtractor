package org.powernukkitx.bedrockextractor.extractor.generator.biome;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks Java to Bedrock biome mapping sorting, many to one ids, missing trailing newline and errors.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BiomeMappingGeneratorTest {
    private final BiomeMappingGenerator generator = new BiomeMappingGenerator();

    @Test
    void bundledTableHasSixtyFiveEntries() throws IOException {
        JsonObject table = loadBundledTable();
        assertEquals(65, table.size());
    }

    @Test
    void generatesSortedMappingsWithManyToOneIdsAndNoTrailingNewline() throws IOException {
        Map<String, String> table = new TreeMap<>();
        loadBundledTable().entrySet().forEach(e -> table.put(e.getKey(), e.getValue().getAsString()));

        Map<String, Integer> bedrockIds = new LinkedHashMap<>();
        bedrockIds.put("minecraft:mesa", 37);
        bedrockIds.put("minecraft:the_end", 9);
        bedrockIds.put("minecraft:river", 7);
        bedrockIds.put("minecraft:pale_garden", 193);
        int nextId = 1000;
        for (String bedrockName : table.values()) {
            bedrockIds.putIfAbsent(bedrockName, nextId++);
        }

        List<DocBiome> docs = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : bedrockIds.entrySet()) {
            // strip prefix on one entry to confirm normalization
            String name = entry.getKey().equals("minecraft:mesa") ? "mesa" : entry.getKey();
            docs.add(new DocBiome(name, entry.getValue()));
        }

        OutputFile file = generator.generate(context(docs));
        assertEquals("mappings/biomes.json", generator.path());
        assertEquals("mappings/biomes.json", file.path());

        byte[] content = file.content();
        assertNotEquals('\n', content[content.length - 1]);
        assertEquals('}', content[content.length - 1]);

        String text = new String(content, UTF_8);
        assertFalse(text.endsWith("\n"));

        JsonObject parsed = JsonParser.parseString(text).getAsJsonObject();
        assertEquals(65, parsed.size());

        List<String> keys = new ArrayList<>(parsed.keySet());
        List<String> sortedKeys = new ArrayList<>(keys);
        sortedKeys.sort(Comparator.naturalOrder());
        assertEquals(sortedKeys, keys);

        assertEquals(37, bedrockId(parsed, "minecraft:badlands"));
        assertEquals(193, bedrockId(parsed, "minecraft:pale_garden"));

        for (String endBiome : List.of(
                "minecraft:end_barrens",
                "minecraft:end_highlands",
                "minecraft:end_midlands",
                "minecraft:small_end_islands",
                "minecraft:the_end")) {
            assertEquals(9, bedrockId(parsed, endBiome), endBiome);
        }
        assertEquals(7, bedrockId(parsed, "minecraft:river"));
        assertEquals(7, bedrockId(parsed, "minecraft:the_void"));

        StringBuilder expected = new StringBuilder("{\n");
        int index = 0;
        for (Map.Entry<String, String> entry : table.entrySet()) {
            expected.append("  \"").append(entry.getKey()).append("\": {\n")
                    .append("    \"bedrock_id\": ").append(bedrockIds.get(entry.getValue())).append("\n")
                    .append("  }");
            if (++index < table.size()) {
                expected.append(',');
            }
            expected.append('\n');
        }
        expected.append('}');
        assertArrayEquals(expected.toString().getBytes(UTF_8), content);
    }

    @Test
    void throwsIoExceptionNamingBothJavaAndBedrockBiomesWhenMissing() throws IOException {
        Map<String, String> table = new TreeMap<>();
        loadBundledTable().entrySet().forEach(e -> table.put(e.getKey(), e.getValue().getAsString()));

        List<DocBiome> docs = new ArrayList<>();
        int id = 0;
        for (String bedrockName : table.values().stream().distinct().toList()) {
            if (!bedrockName.equals("minecraft:mesa")) {
                docs.add(new DocBiome(bedrockName, id++));
            }
        }

        IOException error = assertThrows(IOException.class, () -> generator.generate(context(docs)));
        assertNotNull(error.getMessage());
        assertTrue(error.getMessage().contains("minecraft:mesa"), error::getMessage);
        assertTrue(error.getMessage().contains("minecraft:badlands"), error::getMessage);
    }

    private static int bedrockId(JsonObject root, String javaName) {
        JsonObject entry = root.getAsJsonObject(javaName);
        assertNotNull(entry, javaName);
        assertEquals(List.of("bedrock_id"), List.copyOf(entry.keySet()));
        return entry.get("bedrock_id").getAsInt();
    }

    private static JsonObject loadBundledTable() throws IOException {
        try (InputStream in = BiomeMappingGenerator.class.getResourceAsStream(BiomeMappingGenerator.NAMES)) {
            assertNotNull(in);
            JsonElement parsed = JsonParser.parseReader(new InputStreamReader(in, UTF_8));
            return parsed.getAsJsonObject();
        }
    }

    private static GeneratorContext context(List<DocBiome> biomes) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, null, List.of(), biomes, List.of(), null, null, null);
    }
}
