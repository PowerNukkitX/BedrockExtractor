package org.powernukkitx.bedrockextractor.verification;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.NameHash;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Checks structural and cross file invariants on a generated output directory.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class Invariants {
    private static final String MANIFEST_HASHES = "manifest-hashes";
    private static final String FILES_NON_EMPTY = "files-non-empty";
    private static final String PALETTE_HASHES = "palette-hashes";
    private static final String PALETTE_ORDER = "palette-order";
    private static final String ITEM_PALETTE_UNIQUE = "item-palette-unique";
    private static final String CREATIVE_ITEMS_KNOWN = "creative-items-known";
    private static final String RECIPE_ITEMS_KNOWN = "recipe-items-known";
    private static final String TAGS_KNOWN = "tags-known";
    private static final String BIOMES_CONSISTENT = "biomes-consistent";
    private static final String SOUND_IDS_UNIQUE = "sound-ids-unique";
    private static final String EMPTY_ITEM = "minecraft:empty";

    private Invariants() {
    }

    public static List<CheckResult> run(Path out) throws IOException {
        Objects.requireNonNull(out, "out");
        Path root = out.toAbsolutePath().normalize();

        Loaded<Map<String, String>> manifest = load(() -> loadManifestHashes(root));
        Loaded<PaletteData> palette = load(() -> loadBlockPalette(root));
        Loaded<ItemPaletteData> items = load(() -> loadItemPalette(root));

        return List.of(
                manifestHashes(root, manifest),
                filesNonEmpty(root, manifest),
                paletteHashes(palette),
                paletteOrder(palette),
                itemPaletteUnique(items),
                creativeItemsKnown(root, palette, items),
                recipeItemsKnown(root, items),
                tagsKnown(root, palette, items),
                biomesConsistent(root),
                soundIdsUnique(root)
        );
    }

    private static CheckResult manifestHashes(Path root, Loaded<Map<String, String>> manifest) {
        if (!Files.isDirectory(root)) {
            return CheckResult.fail(MANIFEST_HASHES, "Output directory does not exist " + root);
        }
        if (manifest.error() != null) {
            return CheckResult.fail(MANIFEST_HASHES, manifest.error());
        }
        Map<String, String> hashes = manifest.value();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, String> entry : hashes.entrySet()) {
            String relPath = entry.getKey();
            Path file = resolveContained(root, relPath);
            if (file == null || !Files.isRegularFile(file)) {
                problems.add("missing " + relPath);
                continue;
            }
            try {
                String actual = sha256(Files.readAllBytes(file));
                if (!actual.equals(entry.getValue())) {
                    problems.add("hash mismatch " + relPath);
                }
            } catch (IOException e) {
                problems.add("unreadable " + relPath);
            }
        }
        try (Stream<Path> walk = Files.walk(root)) {
            List<String> actualFiles = walk.filter(Files::isRegularFile)
                    .map(path -> root.relativize(path).toString().replace('\\', '/'))
                    .sorted()
                    .toList();
            for (String relPath : actualFiles) {
                if (!DataFiles.MANIFEST.equals(relPath) && !hashes.containsKey(relPath)) {
                    problems.add("unlisted " + relPath);
                }
            }
        } catch (IOException e) {
            return CheckResult.fail(MANIFEST_HASHES, e.getMessage());
        }
        return problems.isEmpty()
                ? CheckResult.pass(MANIFEST_HASHES)
                : CheckResult.fail(MANIFEST_HASHES, DataFiles.formatOffending(problems, "manifest hash issues"));
    }

    private static CheckResult filesNonEmpty(Path root, Loaded<Map<String, String>> manifest) {
        if (manifest.error() != null) {
            return CheckResult.fail(FILES_NON_EMPTY, manifest.error());
        }
        List<String> problems = new ArrayList<>();
        for (String relPath : manifest.value().keySet()) {
            Path file = resolveContained(root, relPath);
            if (file == null || !Files.isRegularFile(file)) {
                problems.add("missing " + relPath);
                continue;
            }
            try {
                if (Files.size(file) == 0) {
                    problems.add(relPath);
                }
            } catch (IOException e) {
                problems.add("unreadable " + relPath);
            }
        }
        return problems.isEmpty()
                ? CheckResult.pass(FILES_NON_EMPTY)
                : CheckResult.fail(FILES_NON_EMPTY, DataFiles.formatOffending(problems, "empty or missing files"));
    }

    private static CheckResult paletteHashes(Loaded<PaletteData> palette) {
        if (palette.error() != null) {
            return CheckResult.fail(PALETTE_HASHES, palette.error());
        }
        List<String> problems = new ArrayList<>();
        List<NbtMap> entries = palette.value().entries();
        for (int i = 0; i < entries.size(); i++) {
            NbtMap entry = entries.get(i);
            Object rawName = entry.get("name");
            Object rawStates = entry.get("states");
            Object rawNetworkId = entry.get("network_id");
            Object rawNameHash = entry.get("name_hash");
            Object rawVersion = entry.get("version");
            if (!(rawName instanceof String name) || !(rawStates instanceof NbtMap states)
                    || !(rawNetworkId instanceof Integer networkId) || !(rawNameHash instanceof Long nameHash)
                    || !(rawVersion instanceof Integer version)) {
                problems.add("invalid entry at index " + i);
                continue;
            }
            int expectedNetworkId = StateHash.of(new BlockState(name, states, version));
            if (networkId != expectedNetworkId) {
                problems.add(name + " network_id " + networkId + " != " + expectedNetworkId);
            }
            long expectedNameHash = NameHash.of(name);
            if (nameHash != expectedNameHash) {
                problems.add(name + " name_hash " + nameHash + " != " + expectedNameHash);
            }
        }
        return problems.isEmpty()
                ? CheckResult.pass(PALETTE_HASHES)
                : CheckResult.fail(PALETTE_HASHES, DataFiles.formatOffending(problems, "palette hash mismatches"));
    }

    private static CheckResult paletteOrder(Loaded<PaletteData> palette) {
        if (palette.error() != null) {
            return CheckResult.fail(PALETTE_ORDER, palette.error());
        }
        List<String> problems = new ArrayList<>();
        Set<String> finishedNames = new HashSet<>();
        Set<Integer> seenNetworkIds = new HashSet<>();
        String currentName = null;
        long currentGroupHash = 0L;
        boolean hasGroup = false;

        List<NbtMap> entries = palette.value().entries();
        for (int i = 0; i < entries.size(); i++) {
            NbtMap entry = entries.get(i);
            Object rawName = entry.get("name");
            Object rawStates = entry.get("states");
            Object rawNetworkId = entry.get("network_id");
            Object rawNameHash = entry.get("name_hash");
            if (!(rawName instanceof String name) || !(rawStates instanceof NbtMap states)
                    || !(rawNetworkId instanceof Integer networkId) || !(rawNameHash instanceof Long nameHash)) {
                problems.add("invalid entry at index " + i);
                continue;
            }
            if (currentName == null || !currentName.equals(name)) {
                if (currentName != null) {
                    finishedNames.add(currentName);
                }
                if (finishedNames.contains(name)) {
                    problems.add("non contiguous " + name);
                } else if (hasGroup && Long.compareUnsigned(nameHash, currentGroupHash) <= 0) {
                    problems.add("name_hash out of order at " + name);
                }
                currentName = name;
                currentGroupHash = nameHash;
                hasGroup = true;
            } else if (nameHash != currentGroupHash) {
                problems.add("inconsistent name_hash within " + name);
            }

            if (!areKeysSorted(states)) {
                problems.add("unsorted states on " + name);
            }
            if (!seenNetworkIds.add(networkId)) {
                problems.add("duplicate network_id " + networkId);
            }
        }
        return problems.isEmpty()
                ? CheckResult.pass(PALETTE_ORDER)
                : CheckResult.fail(PALETTE_ORDER, DataFiles.formatOffending(problems, "palette order issues"));
    }

    private static CheckResult itemPaletteUnique(Loaded<ItemPaletteData> items) {
        if (items.error() != null) {
            return CheckResult.fail(ITEM_PALETTE_UNIQUE, items.error());
        }
        List<String> problems = items.value().duplicateIssues();
        return problems.isEmpty()
                ? CheckResult.pass(ITEM_PALETTE_UNIQUE)
                : CheckResult.fail(ITEM_PALETTE_UNIQUE, DataFiles.formatOffending(problems, "duplicate item entries"));
    }

    private static CheckResult creativeItemsKnown(Path root, Loaded<PaletteData> palette, Loaded<ItemPaletteData> items) {
        if (palette.error() != null) {
            return CheckResult.fail(CREATIVE_ITEMS_KNOWN, palette.error());
        }
        if (items.error() != null) {
            return CheckResult.fail(CREATIVE_ITEMS_KNOWN, items.error());
        }
        JsonObject creative;
        try {
            creative = DataFiles.readJsonObject(root.resolve(DataFiles.CREATIVE_ITEMS));
        } catch (IOException e) {
            return CheckResult.fail(CREATIVE_ITEMS_KNOWN, e.getMessage());
        }
        JsonArray groups;
        JsonArray entries;
        try {
            groups = DataFiles.requireArray(creative, "groups", DataFiles.CREATIVE_ITEMS);
            entries = DataFiles.requireArray(creative, "items", DataFiles.CREATIVE_ITEMS);
        } catch (IOException e) {
            return CheckResult.fail(CREATIVE_ITEMS_KNOWN, e.getMessage());
        }

        Set<String> itemNames = items.value().names();
        Map<Integer, NbtMap> paletteByNetworkId = palette.value().byNetworkId();
        List<String> problems = new ArrayList<>();

        for (int i = 0; i < groups.size(); i++) {
            JsonElement elem = groups.get(i);
            if (!(elem instanceof JsonObject group)) {
                problems.add("invalid group at index " + i);
                continue;
            }
            JsonElement iconElem = group.get("icon");
            if (!(iconElem instanceof JsonObject icon)) {
                problems.add("missing icon on group " + i);
                continue;
            }
            checkCreativeItem(icon, "group " + i + " icon", itemNames, paletteByNetworkId, problems);
        }

        for (int i = 0; i < entries.size(); i++) {
            JsonElement elem = entries.get(i);
            if (!(elem instanceof JsonObject item)) {
                problems.add("invalid item at index " + i);
                continue;
            }
            checkCreativeItem(item, "item " + i, itemNames, paletteByNetworkId, problems);
            try {
                int groupIndex = DataFiles.requireInt(item.get("group_index"), "group_index");
                if (groupIndex < 0 || groupIndex >= groups.size()) {
                    problems.add("invalid group_index " + groupIndex + " on item " + i);
                }
            } catch (IOException e) {
                problems.add("invalid group_index on item " + i);
            }
        }

        return problems.isEmpty()
                ? CheckResult.pass(CREATIVE_ITEMS_KNOWN)
                : CheckResult.fail(CREATIVE_ITEMS_KNOWN, DataFiles.formatOffending(problems, "creative item issues"));
    }

    private static void checkCreativeItem(JsonObject item, String label, Set<String> itemNames,
                                          Map<Integer, NbtMap> paletteByNetworkId, List<String> problems) {
        String id;
        try {
            id = DataFiles.requireString(item.get("id"), label + " id");
        } catch (IOException e) {
            problems.add("missing id on " + label);
            return;
        }
        if (!EMPTY_ITEM.equals(id) && !itemNames.contains(id)) {
            problems.add("unknown id " + id);
        }
        JsonElement b64Elem = item.get("block_state_b64");
        if (b64Elem == null || b64Elem.isJsonNull()) {
            return;
        }
        String encoded;
        try {
            encoded = DataFiles.requireString(b64Elem, label + " block_state_b64");
        } catch (IOException e) {
            problems.add("invalid block_state_b64 on " + label);
            return;
        }
        NbtMap decoded;
        try {
            decoded = DataFiles.decodeBase64NbtLE(encoded);
        } catch (IOException e) {
            problems.add("unreadable block_state_b64 on " + label);
            return;
        }
        Object rawNetworkId = decoded.get("network_id");
        if (!(rawNetworkId instanceof Integer networkId)) {
            problems.add("missing network_id in block_state_b64 on " + label);
            return;
        }
        NbtMap expected = paletteByNetworkId.get(networkId);
        if (expected == null || !decoded.equals(expected)) {
            problems.add("block_state_b64 mismatch for network_id " + networkId + " on " + label);
        }
    }

    private static CheckResult recipeItemsKnown(Path root, Loaded<ItemPaletteData> items) {
        if (items.error() != null) {
            return CheckResult.fail(RECIPE_ITEMS_KNOWN, items.error());
        }
        JsonObject recipesRoot;
        try {
            recipesRoot = DataFiles.readJsonObject(root.resolve(DataFiles.RECIPES));
        } catch (IOException e) {
            return CheckResult.fail(RECIPE_ITEMS_KNOWN, e.getMessage());
        }
        JsonArray recipes;
        try {
            recipes = DataFiles.requireArray(recipesRoot, "recipes", DataFiles.RECIPES);
        } catch (IOException e) {
            return CheckResult.fail(RECIPE_ITEMS_KNOWN, e.getMessage());
        }

        Set<String> itemNames = items.value().names();
        Set<String> unknown = new LinkedHashSet<>();

        for (int i = 0; i < recipes.size(); i++) {
            JsonElement elem = recipes.get(i);
            if (!(elem instanceof JsonObject recipe)) {
                unknown.add("invalid recipe at index " + i);
                continue;
            }
            JsonElement input = recipe.get("input");
            if (input instanceof JsonObject shapedInput) {
                for (JsonElement value : shapedInput.asMap().values()) {
                    checkDescriptor(value, itemNames, unknown);
                }
            } else if (input instanceof JsonArray shapelessInput) {
                for (JsonElement value : shapelessInput) {
                    checkDescriptor(value, itemNames, unknown);
                }
            }
            checkDescriptor(recipe.get("base"), itemNames, unknown);
            checkDescriptor(recipe.get("addition"), itemNames, unknown);
            checkDescriptor(recipe.get("template"), itemNames, unknown);
            if (recipe.get("unlockingRequirements") instanceof JsonObject unlocking
                    && unlocking.get("items") instanceof JsonArray unlockItems) {
                for (JsonElement value : unlockItems) {
                    checkDescriptor(value, itemNames, unknown);
                }
            }
            if (recipe.get("output") instanceof JsonArray outputs) {
                for (JsonElement outputElem : outputs) {
                    checkRecipeOutput(outputElem, itemNames, unknown);
                }
            }
            if (recipe.has("result") && !recipe.get("result").isJsonNull()) {
                checkRecipeOutput(recipe.get("result"), itemNames, unknown);
            }
        }

        checkMixes(recipesRoot.get("potionMixes"), itemNames, unknown);
        checkMixes(recipesRoot.get("containerMixes"), itemNames, unknown);

        return unknown.isEmpty()
                ? CheckResult.pass(RECIPE_ITEMS_KNOWN)
                : CheckResult.fail(RECIPE_ITEMS_KNOWN, DataFiles.formatOffending(unknown, "unknown recipe items"));
    }

    private static void checkDescriptor(JsonElement element, Set<String> itemNames, Set<String> unknown) {
        if (!(element instanceof JsonObject descriptor)) {
            return;
        }
        JsonElement itemIdElem = descriptor.get("itemId");
        if (itemIdElem == null || itemIdElem.isJsonNull()) {
            return;
        }
        try {
            String itemId = DataFiles.requireString(itemIdElem, "itemId");
            if (!itemNames.contains(itemId)) {
                unknown.add(itemId);
            }
        } catch (IOException e) {
            unknown.add("invalid itemId");
        }
    }

    private static void checkRecipeOutput(JsonElement element, Set<String> itemNames, Set<String> unknown) {
        if (!(element instanceof JsonObject output)) {
            unknown.add("invalid recipe output");
            return;
        }
        try {
            String id = DataFiles.requireString(output.get("id"), "output id");
            if (!itemNames.contains(id)) {
                unknown.add(id);
            }
        } catch (IOException e) {
            unknown.add("missing output id");
        }
    }

    private static void checkMixes(JsonElement element, Set<String> itemNames, Set<String> unknown) {
        if (!(element instanceof JsonArray mixes)) {
            return;
        }
        for (JsonElement mixElem : mixes) {
            if (!(mixElem instanceof JsonObject mix)) {
                unknown.add("invalid mix entry");
                continue;
            }
            for (String field : List.of("inputId", "reagentId", "outputId")) {
                try {
                    String id = DataFiles.requireString(mix.get(field), field);
                    if (!itemNames.contains(id)) {
                        unknown.add(id);
                    }
                } catch (IOException e) {
                    unknown.add("invalid " + field);
                }
            }
        }
    }

    private static CheckResult tagsKnown(Path root, Loaded<PaletteData> palette, Loaded<ItemPaletteData> items) {
        if (palette.error() != null) {
            return CheckResult.fail(TAGS_KNOWN, palette.error());
        }
        if (items.error() != null) {
            return CheckResult.fail(TAGS_KNOWN, items.error());
        }
        Set<String> unknown = new LinkedHashSet<>();
        try {
            checkTagFile(root.resolve(DataFiles.BLOCK_TAGS), palette.value().names(), "block", unknown);
            checkTagFile(root.resolve(DataFiles.ITEM_TAGS), items.value().names(), "item", unknown);
        } catch (IOException e) {
            return CheckResult.fail(TAGS_KNOWN, e.getMessage());
        }
        return unknown.isEmpty()
                ? CheckResult.pass(TAGS_KNOWN)
                : CheckResult.fail(TAGS_KNOWN, DataFiles.formatOffending(unknown, "unknown tag members"));
    }

    private static void checkTagFile(Path file, Set<String> known, String kind, Set<String> unknown) throws IOException {
        JsonObject root = DataFiles.readJsonObject(file);
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            if (!(entry.getValue() instanceof JsonArray members)) {
                throw new IOException("Expected array for tag " + entry.getKey() + " in " + file);
            }
            for (JsonElement memberElem : members) {
                String member = DataFiles.requireString(memberElem, kind + " tag member");
                if (!known.contains(member)) {
                    unknown.add(kind + " " + member);
                }
            }
        }
    }

    private static CheckResult biomesConsistent(Path root) {
        List<String> problems = new ArrayList<>();
        JsonObject biomesJson;
        try {
            biomesJson = DataFiles.readJsonObject(root.resolve(DataFiles.BIOMES));
        } catch (IOException e) {
            return CheckResult.fail(BIOMES_CONSISTENT, e.getMessage());
        }

        Set<String> biomeKeys = new LinkedHashSet<>();
        Set<Integer> biomeIds = new HashSet<>();
        for (Map.Entry<String, JsonElement> entry : biomesJson.entrySet()) {
            biomeKeys.add(entry.getKey());
            try {
                int id = DataFiles.requireInt(entry.getValue(), entry.getKey());
                if (!biomeIds.add(id)) {
                    problems.add("duplicate biome id " + id);
                }
            } catch (IOException e) {
                problems.add("invalid biome id for " + entry.getKey());
            }
        }

        Set<String> definitionKeys;
        try {
            definitionKeys = readBiomeDefinitionKeys(root.resolve(DataFiles.BIOME_DEFINITIONS));
        } catch (IOException e) {
            return CheckResult.fail(BIOMES_CONSISTENT, e.getMessage());
        }
        for (String key : biomeKeys) {
            if (!definitionKeys.contains(key)) {
                problems.add(key + " (biomes.json only)");
            }
        }
        for (String key : definitionKeys) {
            if (!biomeKeys.contains(key)) {
                problems.add(key + " (biome_definitions.nbt only)");
            }
        }

        JsonObject mappings;
        try {
            mappings = DataFiles.readJsonObject(root.resolve(DataFiles.BIOME_MAPPINGS));
        } catch (IOException e) {
            return CheckResult.fail(BIOMES_CONSISTENT, e.getMessage());
        }
        for (Map.Entry<String, JsonElement> entry : mappings.entrySet()) {
            if (!(entry.getValue() instanceof JsonObject mapped)) {
                problems.add("invalid mapping for " + entry.getKey());
                continue;
            }
            try {
                int bedrockId = DataFiles.requireInt(mapped.get("bedrock_id"), entry.getKey() + ".bedrock_id");
                if (!biomeIds.contains(bedrockId)) {
                    problems.add("unknown bedrock_id " + bedrockId + " for " + entry.getKey());
                }
            } catch (IOException e) {
                problems.add("invalid bedrock_id for " + entry.getKey());
            }
        }

        return problems.isEmpty()
                ? CheckResult.pass(BIOMES_CONSISTENT)
                : CheckResult.fail(BIOMES_CONSISTENT, DataFiles.formatOffending(problems, "biome consistency issues"));
    }

    private static Set<String> readBiomeDefinitionKeys(Path file) throws IOException {
        NbtMap root = DataFiles.readGzipNbt(file);
        Object rawStrings = root.get("biomeStringList");
        Object rawData = root.get("biomeData");
        if (!(rawStrings instanceof NbtList<?> stringList) || !(rawData instanceof NbtList<?> dataList)) {
            throw new IOException("Expected biomeStringList and biomeData in " + file);
        }
        List<String> strings = new ArrayList<>(stringList.size());
        for (int i = 0; i < stringList.size(); i++) {
            if (!(stringList.get(i) instanceof String value)) {
                throw new IOException("Non string entry in biomeStringList at " + i);
            }
            strings.add(value);
        }
        Set<String> keys = new LinkedHashSet<>();
        for (int i = 0; i < dataList.size(); i++) {
            if (!(dataList.get(i) instanceof NbtMap entry)) {
                throw new IOException("Non compound entry in biomeData at " + i);
            }
            Object rawIndex = entry.get("index");
            if (!(rawIndex instanceof Short index)) {
                throw new IOException("Missing short index in biomeData at " + i);
            }
            int pos = Short.toUnsignedInt(index);
            if (pos >= strings.size()) {
                throw new IOException("Out of range biomeStringList index " + pos + " in " + file);
            }
            keys.add(strings.get(pos));
        }
        return keys;
    }

    private static CheckResult soundIdsUnique(Path root) {
        JsonObject sounds;
        try {
            sounds = DataFiles.readJsonObject(root.resolve(DataFiles.LEVEL_SOUND_ID_MAP));
        } catch (IOException e) {
            return CheckResult.fail(SOUND_IDS_UNIQUE, e.getMessage());
        }
        Set<Integer> seenIds = new HashSet<>();
        List<String> problems = new ArrayList<>();
        for (Map.Entry<String, JsonElement> entry : sounds.entrySet()) {
            try {
                int id = DataFiles.requireInt(entry.getValue(), entry.getKey());
                if (!seenIds.add(id)) {
                    problems.add("duplicate id " + id + " (" + entry.getKey() + ")");
                }
            } catch (IOException e) {
                problems.add("invalid id for " + entry.getKey());
            }
        }
        return problems.isEmpty()
                ? CheckResult.pass(SOUND_IDS_UNIQUE)
                : CheckResult.fail(SOUND_IDS_UNIQUE, DataFiles.formatOffending(problems, "sound id issues"));
    }

    private static Map<String, String> loadManifestHashes(Path root) throws IOException {
        JsonObject manifest = DataFiles.readJsonObject(root.resolve(DataFiles.MANIFEST));
        JsonObject sha = DataFiles.requireObject(manifest, "sha256", DataFiles.MANIFEST);
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : sha.entrySet()) {
            result.put(entry.getKey(), DataFiles.requireString(entry.getValue(), "sha256." + entry.getKey()));
        }
        return result;
    }

    private static PaletteData loadBlockPalette(Path root) throws IOException {
        List<NbtMap> entries = DataFiles.readBlockPaletteEntries(root.resolve(DataFiles.BLOCK_PALETTE));
        Set<String> names = new HashSet<>();
        Map<Integer, NbtMap> byNetworkId = new HashMap<>(entries.size());
        for (NbtMap entry : entries) {
            if (entry.get("name") instanceof String name) {
                names.add(name);
            }
            if (entry.get("network_id") instanceof Integer networkId) {
                byNetworkId.putIfAbsent(networkId, entry);
            }
        }
        return new PaletteData(entries, names, byNetworkId);
    }

    private static ItemPaletteData loadItemPalette(Path root) throws IOException {
        JsonObject json = DataFiles.readJsonObject(root.resolve(DataFiles.ITEM_PALETTE));
        JsonArray items = DataFiles.requireArray(json, "items", DataFiles.ITEM_PALETTE);
        Set<String> names = new HashSet<>();
        Set<Integer> ids = new HashSet<>();
        List<String> duplicateIssues = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            JsonElement elem = items.get(i);
            if (!(elem instanceof JsonObject entry)) {
                throw new IOException("Expected item object at index " + i + " in " + DataFiles.ITEM_PALETTE);
            }
            String name = DataFiles.requireString(entry.get("name"), "items[" + i + "].name");
            int id = DataFiles.requireInt(entry.get("id"), "items[" + i + "].id");
            if (!names.add(name)) {
                duplicateIssues.add("duplicate name " + name);
            }
            if (!ids.add(id)) {
                duplicateIssues.add("duplicate id " + id);
            }
        }
        return new ItemPaletteData(names, duplicateIssues);
    }

    private static boolean areKeysSorted(NbtMap map) {
        String previous = null;
        for (String key : map.keySet()) {
            if (previous != null && previous.compareTo(key) >= 0) {
                return false;
            }
            previous = key;
        }
        return true;
    }

    private static Path resolveContained(Path root, String relPath) {
        if (relPath == null || relPath.isBlank()) {
            return null;
        }
        Path resolved = root.resolve(relPath).normalize();
        if (!resolved.startsWith(root) || resolved.equals(root)) {
            return null;
        }
        return resolved;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static <T> Loaded<T> load(Loader<T> loader) {
        try {
            return new Loaded<>(loader.load(), null);
        } catch (IOException e) {
            return new Loaded<>(null, e.getMessage());
        }
    }

    /**
     * Loads a shared input file once for dependent checks.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    @FunctionalInterface
    private interface Loader<T> {
        T load() throws IOException;
    }

    /**
     * Holds either a loaded value or the error message from reading it.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private record Loaded<T>(T value, String error) {
    }

    /**
     * Cached block palette entries and lookup tables.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private record PaletteData(List<NbtMap> entries, Set<String> names, Map<Integer, NbtMap> byNetworkId) {
    }

    /**
     * Cached item palette names and any duplicate findings.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private record ItemPaletteData(Set<String> names, List<String> duplicateIssues) {
    }
}
