package org.powernukkitx.bedrockextractor.extractor.source.script;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    @Test
    void missingOptionalKeysReturnEmptyCollections() {
        ScriptDump dump = ScriptDump.fromJson(JSON);
        assertEquals(Map.of(), dump.enchantments());
        assertEquals(List.of(), dump.effects());
        assertEquals(Map.of(), dump.blockColors());
    }

    @Test
    void threeArgumentConstructorInitializesOptionalCollectionsEmpty() {
        ScriptDump dump = new ScriptDump(
                Map.of("minecraft:air", Map.of()),
                Map.of("minecraft:air", List.of()),
                Map.of("minecraft:stick", List.of("wood")));
        assertEquals(Map.of(), dump.enchantments());
        assertEquals(List.of(), dump.effects());
        assertEquals(Map.of(), dump.blockColors());
        assertThrows(UnsupportedOperationException.class, () -> dump.enchantments().put("mending", 1));
        assertThrows(UnsupportedOperationException.class, () -> dump.effects().add("speed"));
        assertThrows(UnsupportedOperationException.class, () -> dump.blockColors().clear());
    }

    @Test
    void parsesOptionalEnchantmentsEffectsAndBlockColors() {
        String json = """
                {
                  "blocks": {},
                  "blockTags": {},
                  "itemTags": {},
                  "enchantments": {"sharpness": 5.0, "mending": 1},
                  "effects": ["speed", "haste"],
                  "blockColors": {
                    "minecraft:lever": {
                      "defaults": {"open_bit": false, "power": 0, "facing": "north"},
                      "entries": [
                        [{"open_bit": true}, [255, 128, 0, 255]],
                        [{}, [0, 0, 0, 0]]
                      ]
                    }
                  }
                }
                """;

        ScriptDump dump = ScriptDump.fromJson(json);

        assertEquals(List.of("sharpness", "mending"), List.copyOf(dump.enchantments().keySet()));
        assertEquals(5, dump.enchantments().get("sharpness"));
        assertEquals(1, dump.enchantments().get("mending"));
        assertEquals(List.of("speed", "haste"), dump.effects());

        ScriptDump.BlockColors lever = dump.blockColors().get("minecraft:lever");
        assertEquals(Map.of("open_bit", false, "power", 0, "facing", "north"), lever.defaults());
        assertEquals(2, lever.entries().size());
        assertEquals(Map.of("open_bit", true), lever.entries().get(0).getKey());
        assertEquals(new ScriptDump.Color(255, 128, 0, 255), lever.entries().get(0).getValue());
        assertEquals(Map.of(), lever.entries().get(1).getKey());
        assertEquals(new ScriptDump.Color(0, 0, 0, 0), lever.entries().get(1).getValue());

        assertThrows(UnsupportedOperationException.class, () -> dump.enchantments().put("x", 1));
        assertThrows(UnsupportedOperationException.class, () -> dump.effects().add("x"));
        assertThrows(UnsupportedOperationException.class, () -> dump.blockColors().clear());
        assertThrows(UnsupportedOperationException.class, () -> lever.defaults().put("x", 1));
        assertThrows(UnsupportedOperationException.class, () -> lever.entries().clear());
        assertThrows(UnsupportedOperationException.class, () -> lever.entries().getFirst().getKey().put("x", 1));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"enchantments\":[]}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"enchantments\":null}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"enchantments\":{\"a\":\"1\"}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"enchantments\":{\"a\":1.5}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"enchantments\":{\"a\":true}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"enchantments\":{\"a\":null}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"enchantments\":{\"a\":99999999999999999999}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"effects\":{}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"effects\":null}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"effects\":[1]}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"effects\":[true]}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"effects\":[null]}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"effects\":[{}]}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":[]}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":[]}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"entries\":[]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":[],\"entries\":[]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{}}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":{}}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[{}]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{}]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[1,2,3,4],5]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[[],[1,2,3,4]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{\"k\":1.5},[1,2,3,4]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},{}]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[1,2,3]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[1,2,3,4,5]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[-1,0,0,255]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[0,256,0,255]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[0,0,1.5,255]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[\"0\",0,0,255]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[0,0,0,true]]]}}}",
            "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{},\"blockColors\":{\"a\":{\"defaults\":{},\"entries\":[[{},[0,0,0,null]]]}}}"
    })
    void rejectsMalformedOptionalSections(String json) {
        assertThrows(IllegalStateException.class, () -> ScriptDump.fromJson(json));
    }

    @Test
    void blockColorsMatchesStatesDefaultsFirstEntryAndWildcard() {
        ScriptDump.Color first = new ScriptDump.Color(10, 20, 30, 255);
        ScriptDump.Color second = new ScriptDump.Color(40, 50, 60, 255);
        ScriptDump.Color fallback = new ScriptDump.Color(70, 80, 90, 255);

        ScriptDump.BlockColors selective = new ScriptDump.BlockColors(
                Map.of("color", "white", "lit", false),
                List.of(
                        Map.entry(Map.of("color", "red", "lit", false), first),
                        Map.entry(Map.of("color", "red"), second)
                ));

        assertEquals(first, selective.colorOf(Map.of("color", "red", "lit", false)));
        assertEquals(first, selective.colorOf(Map.of("color", "red")));
        assertEquals(second, selective.colorOf(Map.of("color", "red", "lit", true)));
        assertNull(selective.colorOf(Map.of("color", "blue", "lit", false)));
        assertNull(selective.colorOf(Map.of()));

        ScriptDump.BlockColors unknownKey = new ScriptDump.BlockColors(
                Map.of(),
                List.of(Map.entry(Map.of("missing_prop", 1), first)));
        assertNull(unknownKey.colorOf(Map.of("other_prop", 1)));

        ScriptDump.BlockColors withWildcard = new ScriptDump.BlockColors(
                Map.of("color", "white"),
                List.of(
                        Map.entry(Map.of("color", "red"), first),
                        Map.entry(Map.of(), fallback),
                        Map.entry(Map.of("color", "blue"), second)
                ));
        assertEquals(first, withWildcard.colorOf(Map.of("color", "red")));
        assertEquals(fallback, withWildcard.colorOf(Map.of("color", "blue")));
        assertEquals(fallback, withWildcard.colorOf(Map.of()));
        assertEquals(fallback, withWildcard.colorOf(Map.of("extra", 42)));
    }
}
