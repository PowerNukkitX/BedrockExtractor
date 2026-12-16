package org.powernukkitx.bedrockextractor.api.block;

import java.nio.charset.StandardCharsets;

/**
 * The 64 bit hash the game keys block names by. Plain FNV 1 (multiply, then xor), not FNV 1a like {@link StateHash}.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class NameHash {
    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;

    private NameHash() {
    }

    public static long of(String name) {
        long hash = FNV_OFFSET;
        for (byte b : name.getBytes(StandardCharsets.UTF_8)) {
            hash *= FNV_PRIME;
            hash ^= b & 0xffL;
        }
        return hash;
    }
}
