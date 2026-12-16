package org.powernukkitx.bedrockextractor.api.block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every block state in runtime id order. The index of a state is its runtime id when hashed ids are off.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BlockPalette {
    private final List<BlockState> states;
    private final Map<BlockState, Integer> indices = new HashMap<>();
    private final Map<Integer, BlockState> byHash = new HashMap<>();

    public BlockPalette(List<BlockState> states) {
        this.states = List.copyOf(states);
        for (int i = 0; i < this.states.size(); i++) {
            BlockState state = this.states.get(i);
            if (indices.put(state, i) != null) {
                throw new IllegalArgumentException("Duplicate block state " + state);
            }
            BlockState clash = byHash.put(StateHash.of(state), state);
            if (clash != null) {
                throw new IllegalArgumentException("Hash collision between " + clash + " and " + state);
            }
        }
    }

    public List<BlockState> states() {
        return states;
    }

    public int indexOf(BlockState state) {
        Integer index = indices.get(state);
        return index == null ? -1 : index;
    }

    public BlockState byHash(int hash) {
        return byHash.get(hash);
    }
}
