package org.powernukkitx.bedrockextractor.extractor.generator.block;

import org.cloudburstmc.nbt.NbtMap;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.StateHash;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.generator.Generators;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump.BlockColors;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump.Color;

import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks block map color output order, state hash keying, byte boolean conversion and missing color errors.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
class BlockColorGeneratorTest {
    private static final String OUTPUT_PATH = "gamedata/block_color.json";
    private static final int VERSION = 18168865;

    private final BlockColorGenerator generator = new BlockColorGenerator();

    @Test
    void registeredInGeneratorsWithExactPath() {
        assertEquals(OUTPUT_PATH, generator.path());

        List<Generator> matches = Generators.all().stream()
                .filter(BlockColorGenerator.class::isInstance)
                .toList();
        assertEquals(1, matches.size());
        assertEquals(OUTPUT_PATH, matches.getFirst().path());
    }

    @Test
    void writesExactColorsInPaletteOrderAndMatchesByteBooleans() throws IOException {
        BlockState leverOpen = new BlockState(
                "minecraft:lever",
                NbtMap.builder().putByte("open_bit", (byte) 1).putString("lever_direction", "up_east_west").build(),
                VERSION);
        BlockState stone = new BlockState("minecraft:stone", NbtMap.EMPTY, VERSION);
        BlockState leverClosed = new BlockState(
                "minecraft:lever",
                NbtMap.builder().putByte("open_bit", (byte) 0).putString("lever_direction", "down_east_west").build(),
                VERSION);
        BlockState wheat = new BlockState(
                "minecraft:wheat",
                NbtMap.builder().putInt("growth", 3).build(),
                VERSION);
        BlockPalette palette = new BlockPalette(List.of(leverOpen, stone, leverClosed, wheat));

        Map<String, BlockColors> blockColors = new LinkedHashMap<>();
        blockColors.put("minecraft:stone", new BlockColors(
                Map.of(),
                List.of(Map.entry(Map.of(), new Color(112, 112, 112, 255)))));
        blockColors.put("minecraft:lever", new BlockColors(
                Map.of("open_bit", false, "lever_direction", "down_east_west"),
                List.of(
                        Map.entry(Map.of("open_bit", true), new Color(255, 0, 0, 255)),
                        Map.entry(Map.of("open_bit", false), new Color(0, 0, 0, 0)))));
        blockColors.put("minecraft:wheat", new BlockColors(
                Map.of("growth", 0, "stage", "young"),
                List.of(Map.entry(Map.of("growth", 3, "stage", "young"), new Color(0, 124, 0, 255)))));

        ScriptDump dump = new ScriptDump(Map.of(), Map.of(), Map.of(), Map.of(), List.of(), blockColors);
        OutputFile file = generator.generate(context(dump, palette));

        String expected = """
                {
                  "%d": {
                    "r": 255,
                    "g": 0,
                    "b": 0,
                    "a": 255
                  },
                  "%d": {
                    "r": 112,
                    "g": 112,
                    "b": 112,
                    "a": 255
                  },
                  "%d": {
                    "r": 0,
                    "g": 0,
                    "b": 0,
                    "a": 0
                  },
                  "%d": {
                    "r": 0,
                    "g": 124,
                    "b": 0,
                    "a": 255
                  }
                }
                """.formatted(
                StateHash.of(leverOpen),
                StateHash.of(stone),
                StateHash.of(leverClosed),
                StateHash.of(wheat));
        assertEquals(OUTPUT_PATH, file.path());
        assertArrayEquals(expected.getBytes(UTF_8), file.content());
    }

    @Test
    void throwsIoExceptionWhenPaletteScriptOrBlockColorsAreMissing() {
        BlockState stone = new BlockState("minecraft:stone", NbtMap.EMPTY, VERSION);
        BlockPalette palette = new BlockPalette(List.of(stone));
        Map<String, BlockColors> colors = Map.of(
                "minecraft:stone",
                new BlockColors(Map.of(), List.of(Map.entry(Map.of(), new Color(112, 112, 112, 255)))));
        ScriptDump populated = new ScriptDump(Map.of(), Map.of(), Map.of(), Map.of(), List.of(), colors);
        ScriptDump emptyColors = new ScriptDump(Map.of(), Map.of(), Map.of());

        assertThrows(IOException.class, () -> generator.generate(context(populated, null)));
        assertThrows(IOException.class, () -> generator.generate(context(null, palette)));
        assertThrows(IOException.class, () -> generator.generate(context(emptyColors, palette)));
    }

    @Test
    void throwsIoExceptionWhenBlockIsNotInBlockColors() {
        BlockState stone = new BlockState("minecraft:stone", NbtMap.EMPTY, VERSION);
        BlockState dirt = new BlockState("minecraft:dirt", NbtMap.EMPTY, VERSION);
        BlockPalette palette = new BlockPalette(List.of(stone, dirt));
        ScriptDump dump = new ScriptDump(
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(),
                Map.of("minecraft:stone", new BlockColors(
                        Map.of(), List.of(Map.entry(Map.of(), new Color(112, 112, 112, 255))))));

        assertThrows(IOException.class, () -> generator.generate(context(dump, palette)));
    }

    @Test
    void throwsIoExceptionWhenStateMatchesNoColorEntry() {
        BlockState leverOpen = new BlockState(
                "minecraft:lever",
                NbtMap.builder().putByte("open_bit", (byte) 1).build(),
                VERSION);
        BlockPalette palette = new BlockPalette(List.of(leverOpen));
        ScriptDump dump = new ScriptDump(
                Map.of(), Map.of(), Map.of(), Map.of(), List.of(),
                Map.of("minecraft:lever", new BlockColors(
                        Map.of("open_bit", false),
                        List.of(Map.entry(Map.of("open_bit", false), new Color(0, 0, 0, 0))))));

        assertThrows(IOException.class, () -> generator.generate(context(dump, palette)));
    }

    private static GeneratorContext context(ScriptDump script, BlockPalette palette) {
        return new GeneratorContext(
                new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
                2259, null, List.of(), List.of(), List.of(), script, null, palette);
    }
}
