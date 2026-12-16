package org.powernukkitx.bedrockextractor.verification;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.cloudburstmc.nbt.NbtMap;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Checks that a new output directory does not silently drop blocks, states, items, recipes or biomes from a previous release.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class HistoryDiff {
    private static final String PREFIX = "history ";
    private static final String NO_PREVIOUS_FILE = "no previous file";
    private static final String MISSING = "missing";

    private HistoryDiff() {
    }

    public static List<CheckResult> run(Path previous, Path out, Path allowlist) throws IOException {
        Objects.requireNonNull(previous, "previous");
        Objects.requireNonNull(out, "out");
        Map<String, Set<String>> allowed = allowlist == null ? Map.of() : readAllowlist(allowlist);

        return List.of(
                diffFile(previous, out, DataFiles.BLOCK_PALETTE, allowed, HistoryDiff::readBlockKeys),
                diffFile(previous, out, DataFiles.ITEM_PALETTE, allowed, HistoryDiff::readItemNames),
                diffFile(previous, out, DataFiles.RECIPES, allowed, HistoryDiff::readRecipeIds),
                diffFile(previous, out, DataFiles.BIOMES, allowed, HistoryDiff::readBiomeNames)
        );
    }

    private static CheckResult diffFile(Path previous, Path out, String filePath,
                                        Map<String, Set<String>> allowed, KeyReader reader) throws IOException {
        String name = PREFIX + filePath;
        Path prevFile = previous.resolve(filePath);
        if (!Files.isRegularFile(prevFile)) {
            return new CheckResult(name, true, NO_PREVIOUS_FILE);
        }
        Path outFile = out.resolve(filePath);
        if (!Files.isRegularFile(outFile)) {
            return CheckResult.fail(name, MISSING);
        }
        Set<String> removed = diffKeys(reader.keys(prevFile), reader.keys(outFile));
        Set<String> allowlisted = allowed.getOrDefault(filePath, Set.of());
        Set<String> unallowed = new TreeSet<>();
        for (String key : removed) {
            if (!allowlisted.contains(key)) {
                unallowed.add(key);
            }
        }
        if (unallowed.isEmpty()) {
            return CheckResult.pass(name);
        }
        return CheckResult.fail(name, String.join(", ", unallowed));
    }

    private static Set<String> readBlockKeys(Path file) throws IOException {
        List<NbtMap> entries = DataFiles.readBlockPaletteEntries(file);
        Set<String> keys = new HashSet<>(entries.size() * 2);
        for (int i = 0; i < entries.size(); i++) {
            NbtMap entry = entries.get(i);
            Object rawName = entry.get("name");
            Object rawNetworkId = entry.get("network_id");
            if (!(rawName instanceof String name) || !(rawNetworkId instanceof Integer networkId)) {
                throw new IOException("Invalid block palette entry at index " + i + " in " + file);
            }
            keys.add(name);
            keys.add(Integer.toString(networkId));
        }
        return keys;
    }

    private static Set<String> readItemNames(Path file) throws IOException {
        JsonObject root = DataFiles.readJsonObject(file);
        JsonArray items = DataFiles.requireArray(root, "items", file.toString());
        Set<String> names = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            JsonElement elem = items.get(i);
            if (!(elem instanceof JsonObject entry)) {
                throw new IOException("Expected item object at index " + i + " in " + file);
            }
            names.add(DataFiles.requireString(entry.get("name"), "items[" + i + "].name"));
        }
        return names;
    }

    private static Set<String> readRecipeIds(Path file) throws IOException {
        JsonObject root = DataFiles.readJsonObject(file);
        JsonArray recipes = DataFiles.requireArray(root, "recipes", file.toString());
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < recipes.size(); i++) {
            JsonElement elem = recipes.get(i);
            if (!(elem instanceof JsonObject recipe)) {
                throw new IOException("Expected recipe object at index " + i + " in " + file);
            }
            JsonElement idElem = recipe.get("id");
            if (idElem == null || idElem.isJsonNull()) {
                continue;
            }
            ids.add(DataFiles.requireString(idElem, "recipes[" + i + "].id"));
        }
        return ids;
    }

    private static Set<String> readBiomeNames(Path file) throws IOException {
        return new HashSet<>(DataFiles.readJsonObject(file).keySet());
    }

    private static Set<String> diffKeys(Set<String> previousKeys, Set<String> outKeys) {
        Set<String> removed = new TreeSet<>();
        for (String key : previousKeys) {
            if (!outKeys.contains(key)) {
                removed.add(key);
            }
        }
        return removed;
    }

    private static Map<String, Set<String>> readAllowlist(Path allowlist) throws IOException {
        JsonObject root = DataFiles.readJsonObject(allowlist);
        JsonElement removedElem = root.get("removed");
        if (removedElem == null || removedElem.isJsonNull()) {
            return Map.of();
        }
        if (!(removedElem instanceof JsonObject removedObj)) {
            throw new IOException("Expected removed object in " + allowlist);
        }
        Map<String, Set<String>> result = new HashMap<>();
        for (Map.Entry<String, JsonElement> entry : removedObj.entrySet()) {
            if (!(entry.getValue() instanceof JsonArray keys)) {
                throw new IOException("Expected key array for " + entry.getKey() + " in " + allowlist);
            }
            Set<String> set = new HashSet<>();
            for (int i = 0; i < keys.size(); i++) {
                set.add(DataFiles.requireString(keys.get(i), entry.getKey() + "[" + i + "]"));
            }
            result.put(entry.getKey(), set);
        }
        return result;
    }

    /**
     * Reads the tracked keys from one output file.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    @FunctionalInterface
    private interface KeyReader {
        Set<String> keys(Path file) throws IOException;
    }
}
