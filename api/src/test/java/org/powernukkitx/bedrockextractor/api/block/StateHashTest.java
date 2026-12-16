package org.powernukkitx.bedrockextractor.api.block;

import org.cloudburstmc.nbt.NbtMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Checks 32 bit FNV 1a block state hashing for key sorting, version exclusion and exact values.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class StateHashTest {
    private static final int VERSION = 18168865;

    @Test
    void hashesReferenceEntries() {
        BlockState cyanTerracotta = new BlockState("minecraft:cyan_terracotta", NbtMap.EMPTY, VERSION);
        assertEquals(973836165, StateHash.of(cyanTerracotta));

        BlockState blueCandle = new BlockState(
                "minecraft:blue_candle",
                NbtMap.builder()
                        .putInt("candles", 0)
                        .putByte("lit", (byte) 0)
                        .build(),
                VERSION);
        assertEquals(1088625327, StateHash.of(blueCandle));

        BlockState darkOakStairs = new BlockState(
                "minecraft:dark_oak_stairs",
                NbtMap.builder()
                        .putString("minecraft:corner", "none")
                        .putByte("upside_down_bit", (byte) 1)
                        .putInt("weirdo_direction", 1)
                        .build(),
                VERSION);
        assertEquals(-1184931665, StateHash.of(darkOakStairs));
    }

    @Test
    void sortsStateKeysAndIgnoresVersion() {
        NbtMap unsorted = NbtMap.builder()
                .putInt("weirdo_direction", 1)
                .putByte("upside_down_bit", (byte) 1)
                .putString("minecraft:corner", "none")
                .build();
        assertEquals(-1184931665, StateHash.of(new BlockState("minecraft:dark_oak_stairs", unsorted, 0)));
        assertEquals(-1184931665, StateHash.of(new BlockState("minecraft:dark_oak_stairs", unsorted, VERSION)));
        assertEquals(-1184931665, StateHash.of(new BlockState("minecraft:dark_oak_stairs", unsorted, 999999)));
    }

    @Test
    void hashesUnknownBlockNormally() {
        int hash = StateHash.of(new BlockState("minecraft:unknown", NbtMap.EMPTY, VERSION));
        assertEquals(147887818, hash);
        assertNotEquals(-2, hash);
    }
}
