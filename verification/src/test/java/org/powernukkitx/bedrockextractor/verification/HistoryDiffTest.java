package org.powernukkitx.bedrockextractor.verification;

import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks that removed entries between two releases fail unless the allowlist names them.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
class HistoryDiffTest {
    private static final String PALETTE = "gamedata/block_palette.nbt";
    private static final String ITEMS = "gamedata/item_palette.json";
    private static final String RECIPES = "gamedata/recipes.json";
    private static final String BIOMES = "gamedata/biomes.json";

    @TempDir
    Path temp;

    @Test
    void identicalReleasesPass() throws IOException {
        Path previous = release("previous", Map.of("minecraft:stone", List.of(1), "minecraft:dirt", List.of(2)),
                List.of("minecraft:stick", "minecraft:apple"), List.of("minecraft:torch"), List.of("minecraft:plains"));
        Path out = release("out", Map.of("minecraft:stone", List.of(1), "minecraft:dirt", List.of(2)),
                List.of("minecraft:stick", "minecraft:apple"), List.of("minecraft:torch"), List.of("minecraft:plains"));

        assertEquals(List.of(
                CheckResult.pass("history " + PALETTE),
                CheckResult.pass("history " + ITEMS),
                CheckResult.pass("history " + RECIPES),
                CheckResult.pass("history " + BIOMES)), HistoryDiff.run(previous, out, null));
    }

    @Test
    void additionsPass() throws IOException {
        Path previous = release("previous", Map.of("minecraft:stone", List.of(1)),
                List.of("minecraft:stick"), List.of("minecraft:torch"), List.of("minecraft:plains"));
        Path out = release("out", Map.of("minecraft:stone", List.of(1, 3), "minecraft:calcite", List.of(4)),
                List.of("minecraft:stick", "minecraft:icicle"), List.of("minecraft:torch", "minecraft:lantern"),
                List.of("minecraft:plains", "minecraft:ice_caves"));

        assertEquals(List.of(true, true, true, true), passed(HistoryDiff.run(previous, out, null)));
    }

    @Test
    void removedItemFails() throws IOException {
        Path previous = release("previous", Map.of("minecraft:stone", List.of(1)),
                List.of("minecraft:stick", "minecraft:apple"), List.of(), List.of());
        Path out = release("out", Map.of("minecraft:stone", List.of(1)),
                List.of("minecraft:stick"), List.of(), List.of());

        List<CheckResult> results = HistoryDiff.run(previous, out, null);

        assertEquals(CheckResult.fail("history " + ITEMS, "minecraft:apple"), results.get(1));
        assertEquals(List.of(true, false, true, true), passed(results));
    }

    @Test
    void removedItemPassesWhenAllowlisted() throws IOException {
        Path previous = release("previous", Map.of(), List.of("minecraft:stick", "minecraft:apple"), List.of(), List.of());
        Path out = release("out", Map.of(), List.of("minecraft:stick"), List.of(), List.of());
        Path allowlist = write(temp.resolve("allow.json"), "{\"removed\": {\"" + ITEMS + "\": [\"minecraft:apple\"]}}");

        assertEquals(List.of(true, true, true, true), passed(HistoryDiff.run(previous, out, allowlist)));
    }

    @Test
    void allowlistForAnotherFileDoesNotCount() throws IOException {
        Path previous = release("previous", Map.of(), List.of("minecraft:apple"), List.of(), List.of());
        Path out = release("out", Map.of(), List.of(), List.of(), List.of());
        Path allowlist = write(temp.resolve("allow.json"), "{\"removed\": {\"" + RECIPES + "\": [\"minecraft:apple\"]}}");

        assertEquals(CheckResult.fail("history " + ITEMS, "minecraft:apple"), HistoryDiff.run(previous, out, allowlist).get(1));
    }

    @Test
    void removedBlockAndStateAreBothReported() throws IOException {
        Path previous = release("previous", Map.of("minecraft:stone", List.of(10, 11), "minecraft:old_block", List.of(-5)),
                List.of(), List.of(), List.of());
        Path out = release("out", Map.of("minecraft:stone", List.of(10)), List.of(), List.of(), List.of());

        assertEquals(CheckResult.fail("history " + PALETTE, "-5, 11, minecraft:old_block"),
                HistoryDiff.run(previous, out, null).get(0));
    }

    @Test
    void removedStatePassesWhenItsIdIsAllowlisted() throws IOException {
        Path previous = release("previous", Map.of("minecraft:stone", List.of(10, 11)), List.of(), List.of(), List.of());
        Path out = release("out", Map.of("minecraft:stone", List.of(10)), List.of(), List.of(), List.of());
        Path allowlist = write(temp.resolve("allow.json"), "{\"removed\": {\"" + PALETTE + "\": [\"11\"]}}");

        assertEquals(CheckResult.pass("history " + PALETTE), HistoryDiff.run(previous, out, allowlist).get(0));
    }

    @Test
    void removedRecipeAndBiomeFail() throws IOException {
        Path previous = release("previous", Map.of(), List.of(), List.of("minecraft:torch", "minecraft:barrel"),
                List.of("minecraft:plains", "minecraft:hell"));
        Path out = release("out", Map.of(), List.of(), List.of("minecraft:torch"), List.of("minecraft:plains"));

        List<CheckResult> results = HistoryDiff.run(previous, out, null);

        assertEquals(CheckResult.fail("history " + RECIPES, "minecraft:barrel"), results.get(2));
        assertEquals(CheckResult.fail("history " + BIOMES, "minecraft:hell"), results.get(3));
    }

    @Test
    void recipesWithoutIdAreIgnored() throws IOException {
        Path previous = release("previous", Map.of(), List.of(), List.of(), List.of());
        write(previous.resolve(RECIPES), "{\"recipes\": [{\"type\": 2, \"uuid\": \"x\"}]}\n");
        Path out = release("out", Map.of(), List.of(), List.of(), List.of());

        assertEquals(CheckResult.pass("history " + RECIPES), HistoryDiff.run(previous, out, null).get(2));
    }

    @Test
    void missingPreviousFilePasses() throws IOException {
        Path previous = release("previous", Map.of(), List.of(), List.of(), List.of());
        Files.delete(previous.resolve(BIOMES));
        Path out = release("out", Map.of(), List.of(), List.of(), List.of());

        assertEquals(new CheckResult("history " + BIOMES, true, "no previous file"), HistoryDiff.run(previous, out, null).get(3));
    }

    @Test
    void fileMissingFromNewOutputFails() throws IOException {
        Path previous = release("previous", Map.of(), List.of("minecraft:stick"), List.of(), List.of());
        Path out = release("out", Map.of(), List.of("minecraft:stick"), List.of(), List.of());
        Files.delete(out.resolve(ITEMS));

        assertEquals(CheckResult.fail("history " + ITEMS, "missing"), HistoryDiff.run(previous, out, null).get(1));
    }

    @Test
    void allowlistWithoutRemovedKeyIsEmpty() throws IOException {
        Path previous = release("previous", Map.of(), List.of("minecraft:apple"), List.of(), List.of());
        Path out = release("out", Map.of(), List.of(), List.of(), List.of());
        Path allowlist = write(temp.resolve("allow.json"), "{}");

        assertEquals(CheckResult.fail("history " + ITEMS, "minecraft:apple"), HistoryDiff.run(previous, out, allowlist).get(1));
    }

    private Path release(String name, Map<String, List<Integer>> blocks, List<String> items, List<String> recipes,
                         List<String> biomes) throws IOException {
        Path root = temp.resolve(name);
        Files.createDirectories(root.resolve("gamedata"));

        List<NbtMap> entries = new ArrayList<>();
        blocks.forEach((block, ids) -> ids.forEach(id -> entries.add(NbtMap.builder()
                .putInt("network_id", id)
                .putLong("name_hash", 0L)
                .putString("name", block)
                .putInt("version", 1)
                .putCompound("states", NbtMap.EMPTY)
                .build())));
        NbtMap palette = NbtMap.builder().putList("blocks", NbtType.COMPOUND, new NbtList<>(NbtType.COMPOUND, entries)).build();
        Files.write(root.resolve(PALETTE), NbtWriter.writeGzip(palette));

        StringBuilder itemJson = new StringBuilder("{\"items\": [");
        for (int i = 0; i < items.size(); i++) {
            itemJson.append(i == 0 ? "" : ", ")
                    .append("{\"name\": \"").append(items.get(i)).append("\", \"id\": ").append(i + 1)
                    .append(", \"version\": 2, \"component_based\": false}");
        }
        write(root.resolve(ITEMS), itemJson.append("]}\n").toString());

        StringBuilder recipeJson = new StringBuilder("{\"version\": 1, \"recipes\": [");
        for (int i = 0; i < recipes.size(); i++) {
            recipeJson.append(i == 0 ? "" : ", ").append("{\"id\": \"").append(recipes.get(i)).append("\", \"type\": 0}");
        }
        write(root.resolve(RECIPES), recipeJson.append("], \"potionMixes\": [], \"containerMixes\": []}\n").toString());

        StringBuilder biomeJson = new StringBuilder("{");
        for (int i = 0; i < biomes.size(); i++) {
            biomeJson.append(i == 0 ? "" : ", ").append('"').append(biomes.get(i)).append("\": ").append(i);
        }
        write(root.resolve(BIOMES), biomeJson.append("}\n").toString());
        return root;
    }

    private static Path write(Path path, String content) throws IOException {
        Files.writeString(path, content, StandardCharsets.UTF_8);
        return path;
    }

    private static List<Boolean> passed(List<CheckResult> results) {
        return results.stream().map(CheckResult::passed).toList();
    }
}
