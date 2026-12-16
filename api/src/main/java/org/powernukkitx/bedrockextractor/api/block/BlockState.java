package org.powernukkitx.bedrockextractor.api.block;

import org.cloudburstmc.nbt.NbtMap;

/**
 * One block state, its identifier plus the state values, stamped with the block state version.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record BlockState(String name, NbtMap states, int version) {
}
