package org.powernukkitx.bedrockextractor.verification;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.nbt.NbtUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.NameHash;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.Manifest;
import org.powernukkitx.bedrockextractor.api.output.NbtWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies every output invariant on valid release trees and targeted single rule mutations.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class InvariantsTest {
    private static final String BDS_VERSION = "1.26.71.1";
    private static final int PROTOCOL = 2225;
    private static final int BLOCK_VERSION = 18168865;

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

    private static final Set<String> ALL_CHECKS = Set.of(
            MANIFEST_HASHES,
            FILES_NON_EMPTY,
            PALETTE_HASHES,
            PALETTE_ORDER,
            ITEM_PALETTE_UNIQUE,
            CREATIVE_ITEMS_KNOWN,
            RECIPE_ITEMS_KNOWN,
            TAGS_KNOWN,
            BIOMES_CONSISTENT,
            SOUND_IDS_UNIQUE
    );

    @TempDir
    Path temp;

    @Test
    void validOutputTreePassesEveryInvariant() throws IOException {
        Path out = new OutputTree().write(temp.resolve("valid"));
        assertAllPassed(Invariants.run(out));
    }

    @Test
    void manifestHashMismatchFailsOnlyManifestHashes() throws IOException {
        Path out = new OutputTree().write(temp.resolve("hash-mismatch"));
        Path trimData = out.resolve("gamedata/trim_data.json");
        Files.writeString(trimData, Files.readString(trimData, StandardCharsets.UTF_8) + " ", StandardCharsets.UTF_8);

        assertOnlyFailure(Invariants.run(out), MANIFEST_HASHES);
    }

    @Test
    void unlistedDataFileFailsOnlyManifestHashes() throws IOException {
        Path out = new OutputTree().write(temp.resolve("unlisted-file"));
        Files.writeString(out.resolve("gamedata/extra.json"), "{}\n", StandardCharsets.UTF_8);

        assertOnlyFailure(Invariants.run(out), MANIFEST_HASHES);
    }

    @Test
    void missingManifestEntryFailsManifestHashes() throws IOException {
        Path out = new OutputTree().write(temp.resolve("missing-file"));
        Files.delete(out.resolve("gamedata/trim_data.json"));

        Map<String, CheckResult> byName = indexResults(Invariants.run(out));
        CheckResult result = byName.get(MANIFEST_HASHES);
        assertFalse(result.passed());
        assertNotNull(result.detail());
        assertFalse(result.detail().isBlank());
    }

    @Test
    void emptyListedFileFailsOnlyFilesNonEmpty() throws IOException {
        OutputTree tree = new OutputTree();
        tree.trimDataBytes = new byte[0];
        Path out = tree.write(temp.resolve("empty-file"));

        assertOnlyFailure(Invariants.run(out), FILES_NON_EMPTY);
    }

    @Test
    void wrongBlockNetworkIdFailsOnlyPaletteHashes() throws IOException {
        OutputTree tree = new OutputTree();
        NbtMap brokenDirt = NbtMap.builder()
                .putInt("network_id", StateHash.of(tree.dirtState) ^ 1)
                .putLong("name_hash", NameHash.of(tree.dirtState.name()))
                .putString("name", tree.dirtState.name())
                .putInt("version", tree.dirtState.version())
                .putCompound("states", tree.dirtState.states())
                .build();
        tree.paletteEntries.set(3, brokenDirt);
        Path out = tree.write(temp.resolve("wrong-network-id"));

        assertOnlyFailure(Invariants.run(out), PALETTE_HASHES);
    }

    @Test
    void wrongBlockNameHashFailsOnlyPaletteHashes() throws IOException {
        OutputTree tree = new OutputTree();
        // dirt is the last group so incrementing its unsigned name hash preserves strict ascending group order
        NbtMap brokenDirt = NbtMap.builder()
                .putInt("network_id", StateHash.of(tree.dirtState))
                .putLong("name_hash", NameHash.of(tree.dirtState.name()) + 1L)
                .putString("name", tree.dirtState.name())
                .putInt("version", tree.dirtState.version())
                .putCompound("states", tree.dirtState.states())
                .build();
        tree.paletteEntries.set(3, brokenDirt);
        Path out = tree.write(temp.resolve("wrong-name-hash"));

        assertOnlyFailure(Invariants.run(out), PALETTE_HASHES);
    }

    @Test
    void nonContiguousBlockNameFailsOnlyPaletteOrder() throws IOException {
        OutputTree tree = new OutputTree();
        NbtMap stairs0 = tree.paletteEntries.get(0);
        NbtMap stairs1 = tree.paletteEntries.get(1);
        NbtMap stone = tree.paletteEntries.get(2);
        NbtMap dirt = tree.paletteEntries.get(3);
        tree.paletteEntries = new ArrayList<>(List.of(stairs0, stone, stairs1, dirt));
        Path out = tree.write(temp.resolve("non-contiguous"));

        assertOnlyFailure(Invariants.run(out), PALETTE_ORDER);
    }

    @Test
    void descendingUnsignedNameHashFailsOnlyPaletteOrder() throws IOException {
        OutputTree tree = new OutputTree();
        NbtMap stairs0 = tree.paletteEntries.get(0);
        NbtMap stairs1 = tree.paletteEntries.get(1);
        NbtMap stone = tree.paletteEntries.get(2);
        NbtMap dirt = tree.paletteEntries.get(3);
        tree.paletteEntries = new ArrayList<>(List.of(stairs0, stairs1, dirt, stone));
        Path out = tree.write(temp.resolve("descending-name-hash"));

        assertOnlyFailure(Invariants.run(out), PALETTE_ORDER);
    }

    @Test
    void unsortedBlockStateKeysFailsOnlyPaletteOrder() throws IOException {
        OutputTree tree = new OutputTree();
        NbtMap unsortedStates = NbtMap.builder()
                .putInt("z_prop", 0)
                .putByte("a_prop", (byte) 0)
                .build();
        // StateHash sorts state keys internally so network_id stays valid while the compound key order is wrong
        NbtMap unsortedStairs = NbtMap.builder()
                .putInt("network_id", StateHash.of(tree.stairsState0))
                .putLong("name_hash", NameHash.of(tree.stairsState0.name()))
                .putString("name", tree.stairsState0.name())
                .putInt("version", tree.stairsState0.version())
                .putCompound("states", unsortedStates)
                .build();
        tree.paletteEntries.set(0, unsortedStairs);
        Path out = tree.write(temp.resolve("unsorted-states"));

        assertOnlyFailure(Invariants.run(out), PALETTE_ORDER);
    }

    @Test
    void duplicateBlockNetworkIdFailsOnlyPaletteOrder() throws IOException {
        OutputTree tree = new OutputTree();
        tree.paletteEntries.add(tree.paletteEntries.get(3));
        Path out = tree.write(temp.resolve("duplicate-network-id"));

        assertOnlyFailure(Invariants.run(out), PALETTE_ORDER);
    }

    @Test
    void duplicateItemNameFailsOnlyItemPaletteUnique() throws IOException {
        OutputTree tree = new OutputTree();
        tree.items.add(itemEntry("minecraft:stone", 999));
        Path out = tree.write(temp.resolve("duplicate-item-name"));

        assertOnlyFailure(Invariants.run(out), ITEM_PALETTE_UNIQUE);
    }

    @Test
    void duplicateItemIdFailsOnlyItemPaletteUnique() throws IOException {
        OutputTree tree = new OutputTree();
        tree.items.add(itemEntry("minecraft:extra_item", 1));
        Path out = tree.write(temp.resolve("duplicate-item-id"));

        assertOnlyFailure(Invariants.run(out), ITEM_PALETTE_UNIQUE);
    }

    @Test
    void unknownCreativeItemIdFailsOnlyCreativeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        JsonObject badItem = new JsonObject();
        badItem.addProperty("id", "minecraft:unknown_creative_item");
        badItem.addProperty("group_index", 0);
        tree.creativeItems.add(badItem);
        Path out = tree.write(temp.resolve("unknown-creative-item"));

        assertOnlyFailure(Invariants.run(out), CREATIVE_ITEMS_KNOWN);
    }

    @Test
    void unknownCreativeGroupIconIdFailsOnlyCreativeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        JsonObject icon = new JsonObject();
        icon.addProperty("id", "minecraft:unknown_icon_item");
        tree.creativeGroups.get(1).getAsJsonObject().add("icon", icon);
        Path out = tree.write(temp.resolve("unknown-creative-icon"));

        assertOnlyFailure(Invariants.run(out), CREATIVE_ITEMS_KNOWN);
    }

    @Test
    void mismatchedCreativeBlockStateB64FailsOnlyCreativeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        NbtMap mismatchedStone = NbtMap.builder()
                .putInt("network_id", StateHash.of(tree.stoneState))
                .putLong("name_hash", NameHash.of(tree.stoneState.name()))
                .putString("name", tree.stoneState.name())
                .putInt("version", BLOCK_VERSION + 1)
                .putCompound("states", tree.stoneState.states())
                .build();
        tree.creativeItems.get(0).getAsJsonObject().addProperty("block_state_b64", encodeLittleEndian(mismatchedStone));
        Path out = tree.write(temp.resolve("mismatched-creative-block-state"));

        assertOnlyFailure(Invariants.run(out), CREATIVE_ITEMS_KNOWN);
    }

    @Test
    void unknownCreativeBlockStateNetworkIdFailsOnlyCreativeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        BlockState unknownState = new BlockState("minecraft:unknown_block", NbtMap.EMPTY, BLOCK_VERSION);
        tree.creativeItems.get(0).getAsJsonObject()
                .addProperty("block_state_b64", encodeLittleEndian(paletteEntry(unknownState)));
        Path out = tree.write(temp.resolve("unknown-creative-block-id"));

        assertOnlyFailure(Invariants.run(out), CREATIVE_ITEMS_KNOWN);
    }

    @Test
    void invalidCreativeGroupIndexFailsOnlyCreativeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        tree.creativeItems.get(0).getAsJsonObject().addProperty("group_index", 5);
        Path out = tree.write(temp.resolve("invalid-group-index"));

        assertOnlyFailure(Invariants.run(out), CREATIVE_ITEMS_KNOWN);
    }

    @Test
    void unknownShapedRecipeInputFailsOnlyRecipeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        tree.recipes.get(0).getAsJsonObject()
                .getAsJsonObject("input")
                .getAsJsonObject("A")
                .addProperty("itemId", "minecraft:unknown_shaped_input");
        Path out = tree.write(temp.resolve("unknown-shaped-input"));

        assertOnlyFailure(Invariants.run(out), RECIPE_ITEMS_KNOWN);
    }

    @Test
    void unknownShapelessRecipeInputFailsOnlyRecipeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        tree.recipes.get(1).getAsJsonObject()
                .getAsJsonArray("input")
                .get(0).getAsJsonObject()
                .addProperty("itemId", "minecraft:unknown_shapeless_input");
        Path out = tree.write(temp.resolve("unknown-shapeless-input"));

        assertOnlyFailure(Invariants.run(out), RECIPE_ITEMS_KNOWN);
    }

    @Test
    void unknownRecipeOutputFailsOnlyRecipeItemsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        tree.recipes.get(0).getAsJsonObject()
                .getAsJsonArray("output")
                .get(0).getAsJsonObject()
                .addProperty("id", "minecraft:unknown_recipe_output");
        Path out = tree.write(temp.resolve("unknown-recipe-output"));

        assertOnlyFailure(Invariants.run(out), RECIPE_ITEMS_KNOWN);
    }

    @Test
    void unknownBlockTagMemberFailsOnlyTagsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        tree.blockTags.getAsJsonArray("minecraft:stone_tag").add("minecraft:unknown_tagged_block");
        Path out = tree.write(temp.resolve("unknown-block-tag"));

        assertOnlyFailure(Invariants.run(out), TAGS_KNOWN);
    }

    @Test
    void unknownItemTagMemberFailsOnlyTagsKnown() throws IOException {
        OutputTree tree = new OutputTree();
        tree.itemTags.getAsJsonArray("minecraft:stick_tag").add("minecraft:unknown_tagged_item");
        Path out = tree.write(temp.resolve("unknown-item-tag"));

        assertOnlyFailure(Invariants.run(out), TAGS_KNOWN);
    }

    @Test
    void duplicateBiomeIdFailsOnlyBiomesConsistent() throws IOException {
        OutputTree tree = new OutputTree();
        tree.biomes.put("minecraft:ocean", 1);
        tree.biomes.put("minecraft:plains", 1);
        tree.biomeMappings.put("minecraft:ocean", 1);
        tree.biomeMappings.put("minecraft:plains", 1);
        Path out = tree.write(temp.resolve("duplicate-biome-id"));

        assertOnlyFailure(Invariants.run(out), BIOMES_CONSISTENT);
    }

    @Test
    void biomeOnlyInBiomesJsonFailsOnlyBiomesConsistent() throws IOException {
        OutputTree tree = new OutputTree();
        tree.biomes.put("minecraft:desert", 2);
        Path out = tree.write(temp.resolve("extra-biomes-json"));

        assertOnlyFailure(Invariants.run(out), BIOMES_CONSISTENT);
    }

    @Test
    void biomeOnlyInBiomeDefinitionsNbtFailsOnlyBiomesConsistent() throws IOException {
        OutputTree tree = new OutputTree();
        tree.biomeDefinitionNames.add("minecraft:desert");
        Path out = tree.write(temp.resolve("extra-biome-definitions"));

        assertOnlyFailure(Invariants.run(out), BIOMES_CONSISTENT);
    }

    @Test
    void unknownBiomeMappingIdFailsOnlyBiomesConsistent() throws IOException {
        OutputTree tree = new OutputTree();
        tree.biomeMappings.put("minecraft:plains", 999);
        Path out = tree.write(temp.resolve("unknown-biome-mapping"));

        assertOnlyFailure(Invariants.run(out), BIOMES_CONSISTENT);
    }

    @Test
    void duplicateSoundIdFailsOnlySoundIdsUnique() throws IOException {
        OutputTree tree = new OutputTree();
        tree.sounds.put("break", 0);
        Path out = tree.write(temp.resolve("duplicate-sound-id"));

        assertOnlyFailure(Invariants.run(out), SOUND_IDS_UNIQUE);
    }

    private static void assertAllPassed(List<CheckResult> results) {
        Map<String, CheckResult> byName = indexResults(results);
        List<String> failed = byName.values().stream()
                .filter(result -> !result.passed())
                .map(result -> result.name() + " (" + result.detail() + ")")
                .toList();
        assertEquals(List.of(), failed);
    }

    private static CheckResult assertOnlyFailure(List<CheckResult> results, String expectedFailed) {
        Map<String, CheckResult> byName = indexResults(results);
        List<String> failedNames = results.stream()
                .filter(result -> !result.passed())
                .map(CheckResult::name)
                .toList();
        assertEquals(List.of(expectedFailed), failedNames, () -> "Unexpected check results: " + results);
        CheckResult failed = byName.get(expectedFailed);
        assertFalse(failed.passed());
        assertNotNull(failed.detail());
        assertFalse(failed.detail().isBlank());
        return failed;
    }

    private static Map<String, CheckResult> indexResults(List<CheckResult> results) {
        assertEquals(ALL_CHECKS.size(), results.size(), () -> "Unexpected check count: " + results);
        Map<String, CheckResult> byName = results.stream()
                .collect(Collectors.toMap(CheckResult::name, Function.identity()));
        assertEquals(ALL_CHECKS, byName.keySet());
        return byName;
    }

    private static NbtMap paletteEntry(BlockState state) {
        return NbtMap.builder()
                .putInt("network_id", StateHash.of(state))
                .putLong("name_hash", NameHash.of(state.name()))
                .putString("name", state.name())
                .putInt("version", state.version())
                .putCompound("states", state.states())
                .build();
    }

    private static JsonObject itemEntry(String name, int id) {
        JsonObject entry = new JsonObject();
        entry.addProperty("name", name);
        entry.addProperty("id", id);
        entry.addProperty("version", 2);
        entry.addProperty("component_based", false);
        return entry;
    }

    private static String encodeLittleEndian(NbtMap tag) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (NBTOutputStream out = NbtUtils.createWriterLE(bytes)) {
            out.writeTag(tag);
        }
        return Base64.getEncoder().encodeToString(bytes.toByteArray());
    }

    /**
     * Mutable release tree builder that writes valid files and a matching manifest.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private static final class OutputTree {
        final BlockState stairsState0 = new BlockState(
                "minecraft:oak_stairs",
                NbtMap.builder().putByte("a_prop", (byte) 0).putInt("z_prop", 0).build(),
                BLOCK_VERSION
        );
        final BlockState stairsState1 = new BlockState(
                "minecraft:oak_stairs",
                NbtMap.builder().putByte("a_prop", (byte) 0).putInt("z_prop", 1).build(),
                BLOCK_VERSION
        );
        final BlockState stoneState = new BlockState("minecraft:stone", NbtMap.EMPTY, BLOCK_VERSION);
        final BlockState dirtState = new BlockState("minecraft:dirt", NbtMap.EMPTY, BLOCK_VERSION);

        List<NbtMap> paletteEntries = new ArrayList<>();
        JsonArray items = new JsonArray();
        JsonArray creativeGroups = new JsonArray();
        JsonArray creativeItems = new JsonArray();
        JsonArray recipes = new JsonArray();
        JsonObject blockTags = new JsonObject();
        JsonObject itemTags = new JsonObject();
        Map<String, Integer> biomes = new LinkedHashMap<>();
        List<String> biomeDefinitionNames = new ArrayList<>();
        Map<String, Integer> biomeMappings = new LinkedHashMap<>();
        Map<String, Integer> sounds = new LinkedHashMap<>();
        byte[] trimDataBytes;

        OutputTree() throws IOException {
            // unsigned NameHash order crosses the signed boundary from stone (positive) to dirt (negative)
            NbtMap stoneEntry = paletteEntry(stoneState);
            paletteEntries.add(paletteEntry(stairsState0));
            paletteEntries.add(paletteEntry(stairsState1));
            paletteEntries.add(stoneEntry);
            paletteEntries.add(paletteEntry(dirtState));

            items.add(itemEntry("minecraft:dirt", 3));
            items.add(itemEntry("minecraft:oak_stairs", 53));
            items.add(itemEntry("minecraft:stick", 280));
            items.add(itemEntry("minecraft:stone", 1));

            String stoneB64 = encodeLittleEndian(stoneEntry);
            JsonObject stoneGroupIcon = new JsonObject();
            stoneGroupIcon.addProperty("id", "minecraft:stone");
            stoneGroupIcon.addProperty("block_state_b64", stoneB64);
            JsonObject group0 = new JsonObject();
            group0.addProperty("creative_category", 1);
            group0.addProperty("name", "itemGroup.name.stone");
            group0.add("icon", stoneGroupIcon);
            creativeGroups.add(group0);

            JsonObject emptyIcon = new JsonObject();
            emptyIcon.addProperty("id", "minecraft:empty");
            JsonObject group1 = new JsonObject();
            group1.addProperty("creative_category", 2);
            group1.addProperty("name", "");
            group1.add("icon", emptyIcon);
            creativeGroups.add(group1);

            JsonObject creativeStone = new JsonObject();
            creativeStone.addProperty("id", "minecraft:stone");
            creativeStone.addProperty("block_state_b64", stoneB64);
            creativeStone.addProperty("group_index", 0);
            creativeItems.add(creativeStone);

            JsonObject creativeStick = new JsonObject();
            creativeStick.addProperty("id", "minecraft:stick");
            creativeStick.addProperty("group_index", 1);
            creativeItems.add(creativeStick);

            recipes.add(shapedRecipe("minecraft:stone_to_stick", "minecraft:stone", "minecraft:stick"));
            recipes.add(shapelessRecipe("minecraft:dirt_to_stick", "minecraft:dirt", "minecraft:stick"));
            JsonObject multi = new JsonObject();
            multi.addProperty("type", 2);
            multi.addProperty("uuid", "00000000-0000-0000-0000-000000000003");
            multi.addProperty("netId", 3);
            recipes.add(multi);

            JsonArray stoneTag = new JsonArray();
            stoneTag.add("minecraft:stone");
            stoneTag.add("minecraft:dirt");
            blockTags.add("minecraft:stone_tag", stoneTag);

            JsonArray stickTag = new JsonArray();
            stickTag.add("minecraft:stick");
            stickTag.add("minecraft:stone");
            itemTags.add("minecraft:stick_tag", stickTag);

            biomes.put("minecraft:ocean", 0);
            biomes.put("minecraft:plains", 1);
            biomeDefinitionNames.add("minecraft:ocean");
            biomeDefinitionNames.add("minecraft:plains");
            biomeMappings.put("minecraft:ocean", 0);
            biomeMappings.put("minecraft:plains", 1);

            sounds.put("ambient", 0);
            sounds.put("break", 1);

            JsonObject trim = new JsonObject();
            trim.add("patterns", new JsonArray());
            trim.add("materials", new JsonArray());
            trimDataBytes = JsonWriter.write(trim, true);
        }

        Path write(Path root) throws IOException {
            List<OutputFile> files = new ArrayList<>();
            files.add(new OutputFile("gamedata/block_palette.nbt", NbtWriter.writeGzip(NbtMap.builder()
                    .putList("blocks", NbtType.COMPOUND, new NbtList<>(NbtType.COMPOUND, paletteEntries))
                    .build())));

            JsonObject itemPalette = new JsonObject();
            itemPalette.add("items", items);
            files.add(new OutputFile("gamedata/item_palette.json", JsonWriter.write(itemPalette, true)));

            JsonObject creative = new JsonObject();
            creative.add("groups", creativeGroups);
            creative.add("items", creativeItems);
            files.add(new OutputFile("gamedata/creative_items.json", JsonWriter.write(creative, true)));

            JsonObject recipesRoot = new JsonObject();
            recipesRoot.addProperty("version", PROTOCOL);
            recipesRoot.add("recipes", recipes);
            recipesRoot.add("potionMixes", new JsonArray());
            recipesRoot.add("containerMixes", new JsonArray());
            files.add(new OutputFile("gamedata/recipes.json", JsonWriter.write(recipesRoot, true)));

            files.add(new OutputFile("gamedata/block_tags.json", JsonWriter.write(blockTags, true)));
            files.add(new OutputFile("gamedata/item_tags.json", JsonWriter.write(itemTags, true)));

            JsonObject biomesJson = new JsonObject();
            biomes.forEach(biomesJson::addProperty);
            files.add(new OutputFile("gamedata/biomes.json", JsonWriter.write(biomesJson, true)));

            files.add(new OutputFile("gamedata/biome_definitions.nbt", NbtWriter.writeGzip(biomeDefinitionsNbt())));
            files.add(new OutputFile("gamedata/trim_data.json", trimDataBytes));

            JsonObject biomeMappingJson = new JsonObject();
            biomeMappings.forEach((name, id) -> {
                JsonObject value = new JsonObject();
                value.addProperty("bedrock_id", id);
                biomeMappingJson.add(name, value);
            });
            files.add(new OutputFile("mappings/biomes.json", JsonWriter.write(biomeMappingJson, true)));

            JsonObject soundJson = new JsonObject();
            sounds.forEach(soundJson::addProperty);
            files.add(new OutputFile("mappings/level_sound_id_map.json", JsonWriter.writeIndented(soundJson, 4)));

            for (OutputFile file : files) {
                Path target = root.resolve(file.path());
                Files.createDirectories(target.getParent());
                Files.write(target, file.content());
            }
            Manifest manifest = Manifest.of(BDS_VERSION, PROTOCOL, files, List.of());
            Files.write(root.resolve("manifest.json"), manifest.toJson());
            return root;
        }

        private NbtMap biomeDefinitionsNbt() {
            List<NbtMap> entries = new ArrayList<>(biomeDefinitionNames.size());
            for (int i = 0; i < biomeDefinitionNames.size(); i++) {
                NbtMap data = NbtMap.builder()
                        .putShort("id", (short) -1)
                        .putFloat("temperature", 0.5f)
                        .putFloat("downfall", 0.5f)
                        .putFloat("foliageSnow", 0.0f)
                        .putFloat("depth", 0.1f)
                        .putFloat("scale", 0.2f)
                        .putInt("mapWaterColorARGB", 0xFF3F76E4)
                        .putBoolean("rain", true)
                        .build();
                entries.add(NbtMap.builder()
                        .putShort("index", (short) i)
                        .putCompound("data", data)
                        .build());
            }
            return NbtMap.builder()
                    .putList("biomeStringList", NbtType.STRING, biomeDefinitionNames)
                    .putList("biomeData", NbtType.COMPOUND, entries)
                    .build();
        }

        private static JsonObject shapedRecipe(String id, String inputItem, String outputItem) {
            JsonObject descriptor = new JsonObject();
            descriptor.addProperty("type", "name");
            descriptor.addProperty("count", 1);
            descriptor.addProperty("itemId", inputItem);
            descriptor.addProperty("auxValue", -1);

            JsonObject tagDescriptor = new JsonObject();
            tagDescriptor.addProperty("type", "item_tag");
            tagDescriptor.addProperty("count", 1);
            tagDescriptor.addProperty("itemTag", "minecraft:planks");

            JsonObject input = new JsonObject();
            input.add("A", descriptor);
            input.add("B", tagDescriptor);

            JsonObject out = new JsonObject();
            out.addProperty("id", outputItem);
            out.addProperty("count", 1);
            JsonArray outputs = new JsonArray();
            outputs.add(out);

            JsonArray shape = new JsonArray();
            shape.add("AB");

            JsonObject recipe = new JsonObject();
            recipe.addProperty("id", id);
            recipe.addProperty("type", 0);
            recipe.add("input", input);
            recipe.add("output", outputs);
            recipe.add("shape", shape);
            recipe.addProperty("block", "crafting_table");
            recipe.addProperty("uuid", "00000000-0000-0000-0000-000000000001");
            recipe.addProperty("netId", 1);
            recipe.addProperty("priority", 0);
            recipe.addProperty("width", 2);
            recipe.addProperty("height", 1);
            return recipe;
        }

        private static JsonObject shapelessRecipe(String id, String inputItem, String outputItem) {
            JsonObject descriptor = new JsonObject();
            descriptor.addProperty("type", "name");
            descriptor.addProperty("count", 1);
            descriptor.addProperty("itemId", inputItem);
            descriptor.addProperty("auxValue", -1);
            JsonArray inputs = new JsonArray();
            inputs.add(descriptor);

            JsonObject out = new JsonObject();
            out.addProperty("id", outputItem);
            out.addProperty("count", 1);
            JsonArray outputs = new JsonArray();
            outputs.add(out);

            JsonObject recipe = new JsonObject();
            recipe.addProperty("id", id);
            recipe.addProperty("type", 1);
            recipe.add("input", inputs);
            recipe.add("output", outputs);
            recipe.addProperty("block", "crafting_table");
            recipe.addProperty("uuid", "00000000-0000-0000-0000-000000000002");
            recipe.addProperty("netId", 2);
            recipe.addProperty("priority", 0);
            return recipe;
        }
    }
}
