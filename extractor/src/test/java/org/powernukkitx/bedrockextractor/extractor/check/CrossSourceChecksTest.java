package org.powernukkitx.bedrockextractor.extractor.check;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeDefinitionData;
import org.cloudburstmc.protocol.bedrock.data.biome.BiomeDefinitions;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.SimpleItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemCategory;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemGroup;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemVersion;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.generator.block.BlockPaletteBuilder;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocProperty;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.PropertyType;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsBiomes;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsBlocks;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsItems;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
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
 * Verifies every cross source check on synthetic contexts and real capture fixtures.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class CrossSourceChecksTest {
    private static final int PROTOCOL = Bedrock_v2225.CODEC.getProtocolVersion();
    private static final int BLOCK_VERSION = 18168865;
    private static final BdsRelease RELEASE = new BdsRelease(
            "1.26.71.1",
            URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")
    );

    private static final String DOCS_BLOCKS_IN_SCRIPT = "docs-blocks-in-script";
    private static final String STARTGAME_BLOCKS_IN_PALETTE = "startgame-blocks-in-palette";
    private static final String CREATIVE_BLOCKS_IN_PALETTE = "creative-blocks-in-palette";
    private static final String DOCS_ITEMS_IN_REGISTRY = "docs-items-in-registry";
    private static final String BIOMES_DOCS_MATCH_PACKET = "biomes-docs-match-packet";

    private static final Set<String> ALL_CHECKS = Set.of(
            DOCS_BLOCKS_IN_SCRIPT,
            STARTGAME_BLOCKS_IN_PALETTE,
            CREATIVE_BLOCKS_IN_PALETTE,
            DOCS_ITEMS_IN_REGISTRY,
            BIOMES_DOCS_MATCH_PACKET
    );

    @Test
    void validContextPassesEveryCheck() {
        List<CheckResult> results = CrossSourceChecks.run(new SyntheticContext().build());
        assertAllPassed(results);
    }

    @Test
    void docsBlockMissingFromScriptFailsOnlyDocsBlocksInScript() {
        SyntheticContext fixture = new SyntheticContext();
        fixture.docBlocks.add(new DocBlock("minecraft:ghost_block", List.of()));

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), DOCS_BLOCKS_IN_SCRIPT);
        assertTrue(failure.detail().contains("minecraft:ghost_block"), failure::detail);
    }

    @Test
    void startGameBlockMissingFromPaletteFailsOnlyStartGameBlocksInPalette() {
        SyntheticContext fixture = new SyntheticContext();
        fixture.startGame.getBlockProperties().add(new BlockPropertyData("minecraft:missing_palette_block", NbtMap.EMPTY));

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), STARTGAME_BLOCKS_IN_PALETTE);
        assertTrue(failure.detail().contains("minecraft:missing_palette_block"), failure::detail);
    }

    @Test
    void creativeItemUnresolvedBlockFailsOnlyCreativeBlocksInPalette() {
        SyntheticContext fixture = new SyntheticContext();
        fixture.creativeContent.getContents().add(new CreativeItemData(
                itemData(fixture.stoneItem, 777777),
                99,
                0
        ));

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), CREATIVE_BLOCKS_IN_PALETTE);
        assertTrue(failure.detail().contains("777777"), failure::detail);
    }

    @Test
    void creativeGroupIconUnresolvedBlockFailsOnlyCreativeBlocksInPalette() {
        SyntheticContext fixture = new SyntheticContext();
        fixture.creativeContent.getGroups().add(new CreativeItemGroup(
                CreativeItemCategory.CONSTRUCTION,
                "itemGroup.name.broken",
                itemData(fixture.stoneItem, 888888)
        ));

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), CREATIVE_BLOCKS_IN_PALETTE);
        assertTrue(failure.detail().contains("888888"), failure::detail);
    }

    @Test
    void docsItemMissingFromRegistryFailsOnlyDocsItemsInRegistry() {
        SyntheticContext fixture = new SyntheticContext();
        fixture.docItems.add("minecraft:missing_registry_item");

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), DOCS_ITEMS_IN_REGISTRY);
        assertTrue(failure.detail().contains("minecraft:missing_registry_item"), failure::detail);
    }

    @Test
    void biomeOnlyInDocsFailsOnlyBiomesDocsMatchPacket() {
        SyntheticContext fixture = new SyntheticContext();
        fixture.docBiomes.add(new DocBiome("minecraft:desert", 2));

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), BIOMES_DOCS_MATCH_PACKET);
        assertTrue(failure.detail().contains("minecraft:desert"), failure::detail);
    }

    @Test
    void biomeOnlyInPacketFailsOnlyBiomesDocsMatchPacket() {
        SyntheticContext fixture = new SyntheticContext();
        fixture.packetBiomes.put("minecraft:desert", dummyBiome());

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), BIOMES_DOCS_MATCH_PACKET);
        assertTrue(failure.detail().contains("minecraft:desert"), failure::detail);
    }

    @Test
    void failureDetailListsAtMostTenOffendingValuesAndTotalCount() {
        SyntheticContext fixture = new SyntheticContext();
        List<String> sentinels = List.of(
                "minecraft:missing_alpha",
                "minecraft:missing_bravo",
                "minecraft:missing_charlie",
                "minecraft:missing_delta",
                "minecraft:missing_echo",
                "minecraft:missing_foxtrot",
                "minecraft:missing_golf",
                "minecraft:missing_hotel",
                "minecraft:missing_india",
                "minecraft:missing_juliet",
                "minecraft:missing_kilo",
                "minecraft:missing_lima"
        );
        for (String name : sentinels) {
            fixture.docBlocks.add(new DocBlock(name, List.of()));
        }

        CheckResult failure = assertOnlyFailure(CrossSourceChecks.run(fixture.build()), DOCS_BLOCKS_IN_SCRIPT);
        assertTrue(failure.detail().contains("12"), failure::detail);
        long shown = sentinels.stream().filter(name -> failure.detail().contains(name)).count();
        assertTrue(shown > 0 && shown <= 10, () -> "Expected between 1 and 10 values, got " + shown + " in: " + failure.detail());
    }

    @Test
    void realFixturesPassEveryRuleThatSubsetDocsAllow() throws IOException, URISyntaxException {
        Path docsDir = docsDirectory();
        ScriptDump dump = loadScriptDump();
        PacketCapture capture = loadCapture();

        List<DocBlock> docBlocks = new ArrayList<>(DocsBlocks.load(docsDir));
        // creaking_heart and sculk_sensor carry legacy states in the dump that only docs filter out
        docBlocks.add(new DocBlock("minecraft:creaking_heart", List.of(
                new DocProperty("creaking_heart_state", PropertyType.STRING, List.of("uprooted", "dormant", "awake")),
                new DocProperty("natural", PropertyType.BOOL, List.of(false, true)),
                new DocProperty("pillar_axis", PropertyType.STRING, List.of("y", "x", "z"))
        )));
        docBlocks.add(new DocBlock("minecraft:sculk_sensor", List.of(
                new DocProperty("sculk_sensor_phase", PropertyType.INT, List.of(0, 1, 2))
        )));
        List<String> docItems = DocsItems.load(docsDir);
        List<DocBiome> subsetDocBiomes = DocsBiomes.load(docsDir);
        BlockPalette palette = BlockPaletteBuilder.build(docBlocks, dump, BLOCK_VERSION);

        GeneratorContext subsetBiomeContext = new GeneratorContext(
                RELEASE,
                capture.protocolVersion(),
                null,
                docBlocks,
                subsetDocBiomes,
                docItems,
                dump,
                capture,
                palette
        );
        // mojang-biomes.json in test resources is a 4 biome subset while capture.bin has the full server list
        CheckResult biomeFailure = assertOnlyFailure(CrossSourceChecks.run(subsetBiomeContext), BIOMES_DOCS_MATCH_PACKET);
        int missingBiomes = capture.biomeDefinitions().getBiomes().getDefinitions().size() - subsetDocBiomes.size();
        assertTrue(biomeFailure.detail().contains(Integer.toString(missingBiomes)), biomeFailure::detail);

        List<DocBiome> fullBiomes = new ArrayList<>();
        int nextId = 0;
        for (String name : capture.biomeDefinitions().getBiomes().getDefinitions().keySet()) {
            fullBiomes.add(new DocBiome(name, nextId++));
        }
        GeneratorContext fullBiomeContext = new GeneratorContext(
                RELEASE,
                capture.protocolVersion(),
                null,
                docBlocks,
                fullBiomes,
                docItems,
                dump,
                capture,
                palette
        );
        assertAllPassed(CrossSourceChecks.run(fullBiomeContext));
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

    private static Path docsDirectory() throws URISyntaxException {
        URL resource = CrossSourceChecksTest.class.getResource("/docs/mojang-blocks.json");
        assertNotNull(resource);
        return Path.of(resource.toURI()).getParent();
    }

    private static ScriptDump loadScriptDump() throws IOException {
        try (InputStream in = CrossSourceChecksTest.class.getResourceAsStream("/script/dump.json")) {
            assertNotNull(in);
            return ScriptDump.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static PacketCapture loadCapture() throws IOException {
        try (InputStream in = CrossSourceChecksTest.class.getResourceAsStream("/network/capture.bin")) {
            assertNotNull(in);
            return PacketCapture.fromFixture(in.readAllBytes());
        }
    }

    private static ItemData itemData(SimpleItemDefinition item, int blockRuntimeId) {
        BlockDefinition block = blockRuntimeId == 0 ? null : () -> blockRuntimeId;
        return ItemData.builder()
                .definition(item)
                .blockDefinition(block)
                .count(1)
                .build();
    }

    private static BiomeDefinitionData dummyBiome() {
        return new BiomeDefinitionData(
                null,
                0.5f, 0.5f,
                0.0f, 0.1f, 0.2f,
                new Color(0xFF3F76E4, true),
                true,
                List.of("overworld"),
                null
        );
    }

    /**
     * Mutable synthetic inputs that pass every cross source check until a test breaks one rule.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private static final class SyntheticContext {
        final List<DocBlock> docBlocks = new ArrayList<>();
        final List<DocBiome> docBiomes = new ArrayList<>();
        final List<String> docItems = new ArrayList<>();
        final Map<String, Map<String, List<Object>>> scriptBlocks = new LinkedHashMap<>();
        final StartGamePacket startGame = new StartGamePacket();
        final ItemComponentPacket itemRegistry = new ItemComponentPacket();
        final CreativeContentPacket creativeContent = new CreativeContentPacket();
        final Map<String, BiomeDefinitionData> packetBiomes = new LinkedHashMap<>();
        final SimpleItemDefinition stoneItem;
        final SimpleItemDefinition stairsItem;
        final SimpleItemDefinition stickItem;
        final BlockPalette palette;

        SyntheticContext() {
            docBlocks.add(new DocBlock("minecraft:stone", List.of()));
            docBlocks.add(new DocBlock("minecraft:oak_stairs", List.of(
                    new DocProperty("facing_direction", PropertyType.INT, List.of(0, 1))
            )));

            scriptBlocks.put("minecraft:stone", Map.of());
            scriptBlocks.put("minecraft:oak_stairs", Map.of("facing_direction", List.of(0, 1)));
            scriptBlocks.put("minecraft:air", Map.of());

            palette = BlockPaletteBuilder.build(docBlocks, new ScriptDump(scriptBlocks, Map.of(), Map.of()), BLOCK_VERSION);

            int stoneHash = StateHash.of(new BlockState("minecraft:stone", NbtMap.EMPTY, BLOCK_VERSION));
            int stairsHash = StateHash.of(new BlockState(
                    "minecraft:oak_stairs",
                    NbtMap.builder().putInt("facing_direction", 0).build(),
                    BLOCK_VERSION
            ));

            startGame.getBlockProperties().add(new BlockPropertyData("minecraft:stone", NbtMap.EMPTY));
            startGame.getBlockProperties().add(new BlockPropertyData("minecraft:oak_stairs", NbtMap.EMPTY));

            stoneItem = new SimpleItemDefinition("minecraft:stone", 1, ItemVersion.NONE, false, NbtMap.EMPTY);
            stairsItem = new SimpleItemDefinition("minecraft:oak_stairs", 2, ItemVersion.NONE, false, NbtMap.EMPTY);
            stickItem = new SimpleItemDefinition("minecraft:stick", 3, ItemVersion.NONE, false, NbtMap.EMPTY);
            itemRegistry.getItems().add(stoneItem);
            itemRegistry.getItems().add(stairsItem);
            itemRegistry.getItems().add(stickItem);

            docItems.add("minecraft:stone");
            docItems.add("minecraft:stick");

            creativeContent.getGroups().add(new CreativeItemGroup(
                    CreativeItemCategory.CONSTRUCTION,
                    "itemGroup.name.stone",
                    itemData(stoneItem, stoneHash)
            ));
            creativeContent.getGroups().add(new CreativeItemGroup(
                    CreativeItemCategory.ITEMS,
                    "",
                    ItemData.builder()
                            .definition(stickItem)
                            .blockDefinition(() -> 0)
                            .count(1)
                            .build()
            ));
            creativeContent.getContents().add(new CreativeItemData(itemData(stoneItem, stoneHash), 1, 0));
            creativeContent.getContents().add(new CreativeItemData(itemData(stairsItem, stairsHash), 2, 0));
            creativeContent.getContents().add(new CreativeItemData(itemData(stickItem, 0), 3, 1));

            docBiomes.add(new DocBiome("minecraft:ocean", 0));
            docBiomes.add(new DocBiome("minecraft:plains", 1));
            packetBiomes.put("minecraft:ocean", dummyBiome());
            packetBiomes.put("minecraft:plains", dummyBiome());
        }

        GeneratorContext build() {
            BiomeDefinitionListPacket biomes = new BiomeDefinitionListPacket();
            biomes.setBiomes(new BiomeDefinitions(new LinkedHashMap<>(packetBiomes)));

            PacketCapture capture = PacketCapture.builder(PROTOCOL)
                    .accept(startGame)
                    .accept(itemRegistry)
                    .accept(creativeContent)
                    .accept(new CraftingDataPacket())
                    .accept(biomes)
                    .accept(new AvailableEntityIdentifiersPacket())
                    .accept(new TrimDataPacket())
                    .accept(new VoxelShapesPacket())
                    .accept(new JigsawStructureDataPacket())
                    .accept(new AvailableCommandsPacket())
                    .build();

            return new GeneratorContext(
                    RELEASE,
                    PROTOCOL,
                    null,
                    docBlocks,
                    docBiomes,
                    docItems,
                    new ScriptDump(scriptBlocks, Map.of(), Map.of()),
                    capture,
                    palette
            );
        }
    }
}
