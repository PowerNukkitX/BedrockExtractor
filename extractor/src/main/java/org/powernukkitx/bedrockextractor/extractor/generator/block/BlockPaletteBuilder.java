package org.powernukkitx.bedrockextractor.extractor.generator.block;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.block.NameHash;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocProperty;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Expands every block the script dump reports into its full state list.
 * Blocks go in unsigned name hash order. Inside a block the properties are nested by name, the last one varies fastest.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BlockPaletteBuilder {
    private BlockPaletteBuilder() {
    }

    public static BlockPalette build(List<DocBlock> docBlocks, ScriptDump script, int version) {
        Map<String, DocBlock> documented = new HashMap<>();
        for (DocBlock block : docBlocks) {
            documented.put(block.id(), block);
        }
        List<String> names = new ArrayList<>(script.blockStateValues().keySet());
        Comparator<String> byHash = (a, b) -> Long.compareUnsigned(NameHash.of(a), NameHash.of(b));
        names.sort(byHash.thenComparing(Comparator.naturalOrder()));

        List<BlockState> states = new ArrayList<>();
        for (String name : names) {
            Map<String, List<Object>> properties = properties(name, script.blockStateValues().get(name), documented.get(name));
            expand(name, version, List.copyOf(properties.entrySet()), 0, NbtMap.builder(), states);
        }
        return new BlockPalette(states);
    }

    // the script also reports legacy states that only pick another block, the docs list the real ones.
    // hidden blocks have no docs entry, there a single possible value means the state is not real
    private static Map<String, List<Object>> properties(String name, Map<String, List<Object>> reported, DocBlock doc) {
        Map<String, List<Object>> properties = new TreeMap<>();
        if (doc == null) {
            reported.forEach((key, values) -> {
                if (values.size() > 1) {
                    properties.put(key, values);
                }
            });
            return properties;
        }
        for (DocProperty property : doc.properties()) {
            List<Object> values = reported.get(property.name());
            if (values == null || values.isEmpty()) {
                throw new IllegalArgumentException("Block " + name + " has no script values for " + property.name());
            }
            properties.put(property.name(), values);
        }
        return properties;
    }

    private static void expand(String name, int version, List<Map.Entry<String, List<Object>>> properties, int depth,
                               NbtMapBuilder current, List<BlockState> out) {
        if (depth == properties.size()) {
            out.add(new BlockState(name, current.build(), version));
            return;
        }
        Map.Entry<String, List<Object>> property = properties.get(depth);
        for (Object value : property.getValue()) {
            NbtMapBuilder next = NbtMap.builder();
            next.putAll(current);
            put(next, name, property.getKey(), value);
            expand(name, version, properties, depth + 1, next, out);
        }
    }

    private static void put(NbtMapBuilder builder, String block, String key, Object value) {
        switch (value) {
            case Boolean bool -> builder.putByte(key, (byte) (bool ? 1 : 0));
            case Integer integer -> builder.putInt(key, integer);
            case String string -> builder.putString(key, string);
            default -> throw new IllegalArgumentException("Unsupported value " + value + " for " + block + " " + key);
        }
    }
}
