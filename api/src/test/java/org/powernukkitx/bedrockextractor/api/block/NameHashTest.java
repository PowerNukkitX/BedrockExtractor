package org.powernukkitx.bedrockextractor.api.block;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks 64 bit FNV 1 block name hashing against known values and edge cases.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class NameHashTest {
    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    @ParameterizedTest
    @CsvSource({
            "minecraft:cyan_terracotta, 35106087384923613",
            "minecraft:blue_candle, 36472373684339712",
            "minecraft:dark_oak_stairs, -9162173152165236537",
            "minecraft:border_block, 9220677212754942632",
            "minecraft:shroomlight, -9214928382665985948",
            "minecraft:dandelion, -10704698014402798"
    })
    void hashesKnownBlockNames(String name, long expected) {
        assertEquals(expected, NameHash.of(name));
    }

    @Test
    void returnsOffsetBasisForEmptyName() {
        assertEquals(FNV_OFFSET, NameHash.of(""));
    }

    @Test
    void usesUnsignedUtf8BytesAndFnv1Order() {
        String name = "minecraft:test_é";
        long expected = FNV_OFFSET;
        long fnv1a = FNV_OFFSET;
        long signedByte = FNV_OFFSET;
        for (byte b : name.getBytes(StandardCharsets.UTF_8)) {
            expected = (expected * FNV_PRIME) ^ (b & 0xffL);
            fnv1a = (fnv1a ^ (b & 0xffL)) * FNV_PRIME;
            signedByte = (signedByte * FNV_PRIME) ^ b;
        }
        long actual = NameHash.of(name);
        assertEquals(expected, actual);
        assertNotEquals(fnv1a, actual);
        assertNotEquals(signedByte, actual);
    }

    @Test
    void crossesSignBoundaryInUnsignedOrder() {
        long border = NameHash.of("minecraft:border_block");
        long shroomlight = NameHash.of("minecraft:shroomlight");
        assertTrue(border > 0);
        assertTrue(shroomlight < 0);
        assertTrue(Long.compareUnsigned(border, shroomlight) < 0);
    }
}
