package org.powernukkitx.bedrockextractor.extractor.generator.tag;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks block and item tag inversion, namespace prefixing, code point sorting and duplicate merging.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class TagsGeneratorTest {
    @Test
    void generatesExactBlockTagsWithPrefixSortingAndDeduplication() throws IOException {
        Map<String, List<String>> blockTags = new LinkedHashMap<>();
        blockTags.put("minecraft:beehive", List.of("wood", "minecraft:is_axe_item_destructible", "wood"));
        blockTags.put("minecraft:bee_nest", List.of("minecraft:wood", "is_axe_item_destructible"));
        blockTags.put("minecraft:wheat", List.of("crop", "custom:grain"));
        blockTags.put("minecraft:carrots", List.of("minecraft:crop"));
        blockTags.put("minecraft:air", List.of());

        TagsGenerator generator = TagsGenerator.blocks();
        OutputFile file = generator.generate(context(new ScriptDump(Map.of(), blockTags, Map.of())));

        String expected = """
                {
                  "custom:grain": [
                    "minecraft:wheat"
                  ],
                  "minecraft:crop": [
                    "minecraft:carrots",
                    "minecraft:wheat"
                  ],
                  "minecraft:is_axe_item_destructible": [
                    "minecraft:bee_nest",
                    "minecraft:beehive"
                  ],
                  "minecraft:wood": [
                    "minecraft:bee_nest",
                    "minecraft:beehive"
                  ]
                }
                """;
        assertEquals("gamedata/block_tags.json", generator.path());
        assertEquals("gamedata/block_tags.json", file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void generatesExactItemTagsSortedByCodePoint() throws IOException {
        Map<String, List<String>> itemTags = new LinkedHashMap<>();
        itemTags.put("minecraft:music_disc_5", List.of("music_disc"));
        itemTags.put("minecraft:music_disc_13", List.of("minecraft:music_disc", "music_disc"));
        itemTags.put("minecraft:music_disc_11", List.of("music_disc"));
        itemTags.put("minecraft:coal", List.of("coals", "minecraft:transformable_items"));
        itemTags.put("minecraft:charcoal", List.of("coals"));
        itemTags.put("minecraft:netherite_upgrade_smithing_template", List.of("minecraft:transform_templates"));
        itemTags.put("minecraft:stick", List.of());

        TagsGenerator generator = TagsGenerator.items();
        OutputFile file = generator.generate(context(new ScriptDump(Map.of(), Map.of(), itemTags)));

        String expected = """
                {
                  "minecraft:coals": [
                    "minecraft:charcoal",
                    "minecraft:coal"
                  ],
                  "minecraft:music_disc": [
                    "minecraft:music_disc_11",
                    "minecraft:music_disc_13",
                    "minecraft:music_disc_5"
                  ],
                  "minecraft:transform_templates": [
                    "minecraft:netherite_upgrade_smithing_template"
                  ],
                  "minecraft:transformable_items": [
                    "minecraft:coal"
                  ]
                }
                """;
        assertEquals("gamedata/item_tags.json", generator.path());
        assertEquals("gamedata/item_tags.json", file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionWhenScriptDumpIsMissing() {
        assertThrows(IOException.class, () -> TagsGenerator.blocks().generate(context(null)));
        assertThrows(IOException.class, () -> TagsGenerator.items().generate(context(null)));
    }

    @Test
    void generatesSortedNonEmptyTablesFromRealScriptDump() throws IOException {
        ScriptDump dump = loadScriptDump();
        assertValidTagTable(TagsGenerator.blocks().generate(context(dump)).content());
        assertValidTagTable(TagsGenerator.items().generate(context(dump)).content());
    }

    private static void assertValidTagTable(byte[] content) {
        JsonObject root = JsonParser.parseString(new String(content, UTF_8)).getAsJsonObject();
        assertFalse(root.isEmpty());

        List<String> keys = new ArrayList<>(root.keySet());
        List<String> sortedKeys = new ArrayList<>(keys);
        sortedKeys.sort(Comparator.naturalOrder());
        assertEquals(sortedKeys, keys);

        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            assertTrue(entry.getKey().indexOf(':') > 0, entry.getKey());
            JsonArray array = entry.getValue().getAsJsonArray();
            assertFalse(array.isEmpty(), entry.getKey());
            List<String> members = new ArrayList<>(array.size());
            for (JsonElement member : array) {
                members.add(member.getAsString());
            }
            List<String> sortedUnique = members.stream().distinct().sorted().toList();
            assertEquals(sortedUnique, members, entry.getKey());
        }
    }

    private static ScriptDump loadScriptDump() throws IOException {
        try (InputStream in = TagsGeneratorTest.class.getResourceAsStream("/script/dump.json")) {
            assertNotNull(in);
            return ScriptDump.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static GeneratorContext context(ScriptDump script) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, null, List.of(), List.of(), List.of(), script, null, null);
    }
}
