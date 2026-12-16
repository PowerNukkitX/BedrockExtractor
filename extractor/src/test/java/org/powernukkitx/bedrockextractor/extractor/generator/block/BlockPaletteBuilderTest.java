package org.powernukkitx.bedrockextractor.extractor.generator.block;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemGroup;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocProperty;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.PropertyType;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsBlocks;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks block palette expansion ordering, type mapping, docs filtering and fixture resolution.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BlockPaletteBuilderTest {
    private static final int VERSION = 18168865;

    @Test
    void ordersBlocksByUnsignedNameHashAcrossSignBoundary() {
        Map<String, Map<String, List<Object>>> blocks = new LinkedHashMap<>();
        blocks.put("minecraft:dandelion", Map.of());
        blocks.put("minecraft:shroomlight", Map.of());
        blocks.put("minecraft:border_block", Map.of());
        blocks.put("minecraft:cyan_terracotta", Map.of());

        BlockPalette palette = BlockPaletteBuilder.build(List.of(), dumpOf(blocks), VERSION);
        List<String> names = palette.states().stream().map(BlockState::name).toList();

        assertEquals(List.of(
                "minecraft:cyan_terracotta",
                "minecraft:border_block",
                "minecraft:shroomlight",
                "minecraft:dandelion"
        ), names);
        palette.states().forEach(state -> assertEquals(VERSION, state.version()));
    }

    @Test
    void nestsStatesBySortedPropertyNameWithLastVaryingFastestAndKeepsScriptValueOrder() {
        Map<String, List<Object>> scriptStates = new LinkedHashMap<>();
        scriptStates.put("z_dir", List.of("south", "west", "north"));
        scriptStates.put("a_flag", List.of(false, true));
        scriptStates.put("m_level", List.of(2, 0));

        DocBlock doc = new DocBlock("minecraft:test_block", List.of(
                new DocProperty("z_dir", PropertyType.STRING, List.of("north", "south", "west")),
                new DocProperty("m_level", PropertyType.INT, List.of(0, 1, 2)),
                new DocProperty("a_flag", PropertyType.BOOL, List.of(false, true))
        ));

        BlockPalette palette = BlockPaletteBuilder.build(
                List.of(doc),
                dumpOf(Map.of("minecraft:test_block", scriptStates)),
                VERSION);

        List<BlockState> states = palette.states();
        assertEquals(12, states.size());

        List<NbtMap> expected = new ArrayList<>();
        for (byte flag : new byte[]{0, 1}) {
            for (int level : new int[]{2, 0}) {
                for (String dir : List.of("south", "west", "north")) {
                    expected.add(NbtMap.builder()
                            .putByte("a_flag", flag)
                            .putInt("m_level", level)
                            .putString("z_dir", dir)
                            .build());
                }
            }
        }
        assertEquals(expected, states.stream().map(BlockState::states).toList());

        NbtMap first = states.getFirst().states();
        assertInstanceOf(Byte.class, first.get("a_flag"));
        assertInstanceOf(Integer.class, first.get("m_level"));
        assertInstanceOf(String.class, first.get("z_dir"));
        assertEquals((byte) 0, first.get("a_flag"));
        assertEquals((byte) 1, states.get(6).states().get("a_flag"));
        assertEquals(List.of("a_flag", "m_level", "z_dir"), List.copyOf(first.keySet()));
    }

    @Test
    void prefersDocsPropertyListOverExtraScriptStates() {
        Map<String, List<Object>> scriptStates = new LinkedHashMap<>();
        scriptStates.put("facing_direction", List.of(0, 1));
        scriptStates.put("legacy_variant", List.of("oak", "spruce"));
        scriptStates.put("single_alias", List.of("only"));

        DocBlock doc = new DocBlock("minecraft:custom_button", List.of(
                new DocProperty("facing_direction", PropertyType.INT, List.of(0, 1, 2, 3, 4, 5))
        ));

        BlockPalette palette = BlockPaletteBuilder.build(
                List.of(doc),
                dumpOf(Map.of("minecraft:custom_button", scriptStates)),
                VERSION);

        assertEquals(2, palette.states().size());
        assertEquals(List.of(
                NbtMap.builder().putInt("facing_direction", 0).build(),
                NbtMap.builder().putInt("facing_direction", 1).build()
        ), palette.states().stream().map(BlockState::states).toList());
    }

    @Test
    void keepsOnlyMultiValueStatesForUndocumentedHiddenBlocks() {
        Map<String, List<Object>> hiddenStates = new LinkedHashMap<>();
        hiddenStates.put("direction", List.of(0, 1, 2));
        hiddenStates.put("legacy_tag", List.of("fixed"));
        hiddenStates.put("active", List.of(false, true));

        Map<String, Map<String, List<Object>>> blocks = new LinkedHashMap<>();
        blocks.put("minecraft:hidden_block", hiddenStates);
        blocks.put("minecraft:stateless_hidden", Map.of("single", List.of(0)));

        BlockPalette palette = BlockPaletteBuilder.build(List.of(), dumpOf(blocks), VERSION);

        List<BlockState> hidden = palette.states().stream()
                .filter(s -> s.name().equals("minecraft:hidden_block"))
                .toList();
        assertEquals(6, hidden.size());
        hidden.forEach(state -> assertEquals(List.of("active", "direction"), List.copyOf(state.states().keySet())));

        List<BlockState> stateless = palette.states().stream()
                .filter(s -> s.name().equals("minecraft:stateless_hidden"))
                .toList();
        assertEquals(1, stateless.size());
        assertEquals(NbtMap.EMPTY, stateless.getFirst().states());
    }

    @Test
    void throwsWhenDocumentedPropertyIsMissingOrEmptyInScript() {
        DocBlock doc = new DocBlock("minecraft:wheat", List.of(
                new DocProperty("growth", PropertyType.INT, List.of(0, 1))
        ));

        IllegalArgumentException missing = assertThrows(IllegalArgumentException.class, () ->
                BlockPaletteBuilder.build(List.of(doc), dumpOf(Map.of("minecraft:wheat", Map.of())), VERSION));
        assertTrue(missing.getMessage().contains("minecraft:wheat"));
        assertTrue(missing.getMessage().contains("growth"));

        IllegalArgumentException empty = assertThrows(IllegalArgumentException.class, () ->
                BlockPaletteBuilder.build(
                        List.of(doc),
                        dumpOf(Map.of("minecraft:wheat", Map.of("growth", List.of()))),
                        VERSION));
        assertTrue(empty.getMessage().contains("minecraft:wheat"));
        assertTrue(empty.getMessage().contains("growth"));
    }

    @Test
    void throwsOnUnsupportedStateValueType() {
        DocBlock doc = new DocBlock("minecraft:weird", List.of(
                new DocProperty("weight", PropertyType.INT, List.of(1))
        ));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                BlockPaletteBuilder.build(
                        List.of(doc),
                        dumpOf(Map.of("minecraft:weird", Map.of("weight", List.of(1.5d)))),
                        VERSION));
        assertTrue(error.getMessage().contains("minecraft:weird"));
        assertTrue(error.getMessage().contains("weight"));
    }

    @Test
    void expandsRealScriptDumpChalkboardAndAir() throws IOException {
        ScriptDump dump = loadScriptDump();
        BlockPalette palette = BlockPaletteBuilder.build(List.of(), dump, VERSION);

        List<BlockState> chalkboard = palette.states().stream()
                .filter(state -> state.name().equals("minecraft:chalkboard"))
                .toList();
        assertEquals(16, chalkboard.size());

        List<BlockState> air = palette.states().stream()
                .filter(state -> state.name().equals("minecraft:air"))
                .toList();
        assertEquals(1, air.size());
        assertEquals(NbtMap.EMPTY, air.getFirst().states());
    }

    @Test
    void resolvesCreativeBlockRuntimeIdsFromCaptureFixture() throws IOException, URISyntaxException {
        ScriptDump dump = loadScriptDump();
        List<DocBlock> docs = new ArrayList<>(loadDocBlocks());
        // creaking_heart and sculk_sensor have multi value legacy states in the script dump
        docs.add(new DocBlock("minecraft:creaking_heart", List.of(
                new DocProperty("creaking_heart_state", PropertyType.STRING, List.of("uprooted", "dormant", "awake")),
                new DocProperty("natural", PropertyType.BOOL, List.of(false, true)),
                new DocProperty("pillar_axis", PropertyType.STRING, List.of("y", "x", "z"))
        )));
        docs.add(new DocBlock("minecraft:sculk_sensor", List.of(
                new DocProperty("sculk_sensor_phase", PropertyType.INT, List.of(0, 1, 2))
        )));

        BlockPalette palette = BlockPaletteBuilder.build(docs, dump, VERSION);
        PacketCapture capture = loadCapture();
        CreativeContentPacket creative = capture.creativeContent();

        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (CreativeItemGroup group : creative.getGroups()) {
            ItemData icon = group.getIcon();
            if (icon != null && icon.getBlockDefinition() != null && icon.getBlockDefinition().getRuntimeId() != 0) {
                checked++;
                int id = icon.getBlockDefinition().getRuntimeId();
                if (palette.byHash(id) == null) {
                    missing.add("group " + icon.getDefinition().getIdentifier() + " " + id);
                }
            }
        }
        for (CreativeItemData data : creative.getContents()) {
            ItemData item = data.getItem();
            if (item != null && item.getBlockDefinition() != null && item.getBlockDefinition().getRuntimeId() != 0) {
                checked++;
                int id = item.getBlockDefinition().getRuntimeId();
                if (palette.byHash(id) == null) {
                    missing.add("item " + item.getDefinition().getIdentifier() + " " + id);
                }
            }
        }
        assertTrue(checked > 0);
        assertEquals(List.of(), missing, "Unresolved creative block runtime ids");
    }

    private static List<DocBlock> loadDocBlocks() throws URISyntaxException {
        URL resource = BlockPaletteBuilderTest.class.getResource("/docs/mojang-blocks.json");
        assertNotNull(resource);
        return DocsBlocks.load(Path.of(resource.toURI()).getParent());
    }

    private static ScriptDump dumpOf(Map<String, Map<String, List<Object>>> blocks) {
        return new ScriptDump(blocks, Map.of(), Map.of());
    }

    private static ScriptDump loadScriptDump() throws IOException {
        try (InputStream in = BlockPaletteBuilderTest.class.getResourceAsStream("/script/dump.json")) {
            assertNotNull(in);
            return ScriptDump.fromJson(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static PacketCapture loadCapture() throws IOException {
        try (InputStream in = BlockPaletteBuilderTest.class.getResourceAsStream("/network/capture.bin")) {
            assertNotNull(in);
            return PacketCapture.fromFixture(in.readAllBytes());
        }
    }
}
