package org.powernukkitx.bedrockextractor.extractor.source.script;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks parsing and validation of the JSON the dump script posts.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class ScriptDumpTest {
    static final String JSON = """
            {"blocks":{"minecraft:air":{},"minecraft:wheat":{"growth":[0,1,2,3,4,5,6,7]},"minecraft:torch":{"torch_facing_direction":["unknown","west"]},"minecraft:lever":{"open_bit":[false,true]}},\
            "blockTags":{"minecraft:oak_log":["minecraft:is_axe_item_destructible","wood","log","oak"],"minecraft:air":[]},\
            "itemTags":{"minecraft:stick":[],"minecraft:oak_planks":["minecraft:planks","[weird] tag"]}}""";

    @Test
    void keepsOrderAndExactTypes() {
        ScriptDump dump = ScriptDump.fromJson(JSON);

        assertEquals(List.of("minecraft:air", "minecraft:wheat", "minecraft:torch", "minecraft:lever"), List.copyOf(dump.blockStateValues().keySet()));
        assertEquals(Map.of(), dump.blockStateValues().get("minecraft:air"));
        List<Object> growth = dump.blockStateValues().get("minecraft:wheat").get("growth");
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), growth);
        growth.forEach(value -> assertInstanceOf(Integer.class, value));
        assertEquals(List.of("unknown", "west"), dump.blockStateValues().get("minecraft:torch").get("torch_facing_direction"));
        List<Object> open = dump.blockStateValues().get("minecraft:lever").get("open_bit");
        assertEquals(List.of(false, true), open);
        open.forEach(value -> assertInstanceOf(Boolean.class, value));
        assertEquals(List.of("minecraft:is_axe_item_destructible", "wood", "log", "oak"), dump.blockTags().get("minecraft:oak_log"));
        assertEquals(List.of(), dump.blockTags().get("minecraft:air"));
        assertEquals(List.of("minecraft:stick", "minecraft:oak_planks"), List.copyOf(dump.itemTags().keySet()));
        assertEquals(List.of("minecraft:planks", "[weird] tag"), dump.itemTags().get("minecraft:oak_planks"));
    }

    @Test
    void isDeeplyImmutable() {
        ScriptDump dump = ScriptDump.fromJson(JSON);
        assertThrows(UnsupportedOperationException.class, () -> dump.blockStateValues().put("x", Map.of()));
        assertThrows(UnsupportedOperationException.class, () -> dump.blockStateValues().get("minecraft:wheat").put("x", List.of()));
        assertThrows(UnsupportedOperationException.class, () -> dump.blockStateValues().get("minecraft:wheat").get("growth").add(9));
        assertThrows(UnsupportedOperationException.class, () -> dump.blockTags().get("minecraft:oak_log").add("x"));
        assertThrows(UnsupportedOperationException.class, () -> dump.itemTags().clear());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "{\"blocks\":{",
            "[]",
            "{\"blocks\":{},\"blockTags\":{}}",
            "{\"blocks\":{},\"itemTags\":{}}",
            "{\"blockTags\":{},\"itemTags\":{}}",
            "{\"blocks\":[],\"blockTags\":{},\"itemTags\":{}}",
            "{\"blocks\":{\"a\":{\"s\":[1.5]}},\"blockTags\":{},\"itemTags\":{}}",
            "{\"blocks\":{\"a\":{\"s\":[null]}},\"blockTags\":{},\"itemTags\":{}}",
            "{\"blocks\":{\"a\":{\"s\":[{}]}},\"blockTags\":{},\"itemTags\":{}}",
            "{\"blocks\":{\"a\":{\"s\":3}},\"blockTags\":{},\"itemTags\":{}}",
            "{\"blocks\":{},\"blockTags\":{\"a\":\"log\"},\"itemTags\":{}}"
    })
    void rejectsBrokenDumps(String json) {
        assertThrows(IllegalStateException.class, () -> ScriptDump.fromJson(json));
    }

    @Test
    void wholeNumbersWrittenAsDecimalsStayIntegers() {
        ScriptDump dump = ScriptDump.fromJson("{\"blocks\":{\"a\":{\"s\":[2.0]}},\"blockTags\":{},\"itemTags\":{}}");
        assertEquals(List.of(2), dump.blockStateValues().get("a").get("s"));
        assertInstanceOf(Integer.class, dump.blockStateValues().get("a").get("s").getFirst());
    }
}
