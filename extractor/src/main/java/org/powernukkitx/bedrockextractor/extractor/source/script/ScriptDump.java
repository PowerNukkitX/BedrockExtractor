package org.powernukkitx.bedrockextractor.extractor.source.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Block state values, tags, enchantments, effects and block map colors dumped by the behavior pack script.
 * Enchantments, effects and colors are optional in the JSON and come back empty when missing.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record ScriptDump(
        Map<String, Map<String, List<Object>>> blockStateValues,
        Map<String, List<String>> blockTags,
        Map<String, List<String>> itemTags,
        Map<String, Integer> enchantments,
        List<String> effects,
        Map<String, BlockColors> blockColors
) {
    public ScriptDump {
        blockStateValues = copyBlockStateValues(blockStateValues);
        blockTags = copyTagMap(blockTags);
        itemTags = copyTagMap(itemTags);
        enchantments = Collections.unmodifiableMap(new LinkedHashMap<>(enchantments));
        effects = List.copyOf(effects);
        blockColors = Collections.unmodifiableMap(new LinkedHashMap<>(blockColors));
    }

    public ScriptDump(
            Map<String, Map<String, List<Object>>> blockStateValues,
            Map<String, List<String>> blockTags,
            Map<String, List<String>> itemTags
    ) {
        this(blockStateValues, blockTags, itemTags, Map.of(), List.of(), Map.of());
    }

    /**
     * RGBA map color with every channel in 0 to 255.
     */
    public record Color(int red, int green, int blue, int alpha) {
    }

    /**
     * Map colors of one block. An entry applies to a state when each of its values matches the state,
     * or matches the block default for a property the state does not have. The first matching entry wins.
     */
    public record BlockColors(Map<String, Object> defaults, List<Map.Entry<Map<String, Object>, Color>> entries) {
        public BlockColors {
            defaults = Collections.unmodifiableMap(new LinkedHashMap<>(defaults));
            entries = entries.stream()
                    .map(entry -> Map.entry(Collections.unmodifiableMap(new LinkedHashMap<>(entry.getKey())), entry.getValue()))
                    .toList();
        }

        public Color colorOf(Map<String, Object> states) {
            for (Map.Entry<Map<String, Object>, Color> entry : entries) {
                if (matches(entry.getKey(), states)) {
                    return entry.getValue();
                }
            }
            return null;
        }

        private boolean matches(Map<String, Object> entryStates, Map<String, Object> states) {
            for (Map.Entry<String, Object> state : entryStates.entrySet()) {
                Object expected = states.containsKey(state.getKey()) ? states.get(state.getKey()) : defaults.get(state.getKey());
                if (!state.getValue().equals(expected)) {
                    return false;
                }
            }
            return true;
        }
    }

    public static ScriptDump fromJson(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalStateException("Script dump JSON is empty");
        }
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (JsonParseException e) {
            throw new IllegalStateException("Malformed script dump JSON", e);
        }
        if (!parsed.isJsonObject()) {
            throw new IllegalStateException("Script dump root must be a JSON object");
        }
        JsonObject root = parsed.getAsJsonObject();
        JsonObject blocksObject = requireObject(root, "blocks");
        JsonObject blockTagsObject = requireObject(root, "blockTags");
        JsonObject itemTagsObject = requireObject(root, "itemTags");

        Map<String, Map<String, List<Object>>> blocks = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> blockEntry : blocksObject.entrySet()) {
            String blockId = blockEntry.getKey();
            if (!blockEntry.getValue().isJsonObject()) {
                throw new IllegalStateException("Block entry '" + blockId + "' must be a JSON object");
            }
            JsonObject statesObject = blockEntry.getValue().getAsJsonObject();
            Map<String, List<Object>> states = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> stateEntry : statesObject.entrySet()) {
                String stateName = stateEntry.getKey();
                if (!stateEntry.getValue().isJsonArray()) {
                    throw new IllegalStateException("State '" + stateName + "' of '" + blockId + "' must be a JSON array");
                }
                JsonArray valuesArray = stateEntry.getValue().getAsJsonArray();
                List<Object> values = new ArrayList<>(valuesArray.size());
                for (JsonElement element : valuesArray) {
                    values.add(parseStateValue(blockId, stateName, element));
                }
                states.put(stateName, List.copyOf(values));
            }
            blocks.put(blockId, Collections.unmodifiableMap(states));
        }

        Map<String, List<String>> blockTags = parseTagMap("blockTags", blockTagsObject);
        Map<String, List<String>> itemTags = parseTagMap("itemTags", itemTagsObject);
        return new ScriptDump(blocks, blockTags, itemTags,
                parseEnchantments(root.get("enchantments")),
                parseEffects(root.get("effects")),
                parseBlockColors(root.get("blockColors")));
    }

    private static Map<String, Integer> parseEnchantments(JsonElement element) {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (element == null) {
            return result;
        }
        if (!element.isJsonObject()) {
            throw new IllegalStateException("enchantments must be a JSON object");
        }
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            result.put(entry.getKey(), parseInt(entry.getValue(), "enchantments." + entry.getKey()));
        }
        return result;
    }

    private static List<String> parseEffects(JsonElement element) {
        List<String> result = new ArrayList<>();
        if (element == null) {
            return result;
        }
        if (!element.isJsonArray()) {
            throw new IllegalStateException("effects must be a JSON array");
        }
        for (JsonElement entry : element.getAsJsonArray()) {
            if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                throw new IllegalStateException("Non string effect " + entry);
            }
            result.add(entry.getAsString());
        }
        return result;
    }

    private static Map<String, BlockColors> parseBlockColors(JsonElement element) {
        Map<String, BlockColors> result = new LinkedHashMap<>();
        if (element == null) {
            return result;
        }
        if (!element.isJsonObject()) {
            throw new IllegalStateException("blockColors must be a JSON object");
        }
        for (Map.Entry<String, JsonElement> block : element.getAsJsonObject().entrySet()) {
            String id = block.getKey();
            if (!block.getValue().isJsonObject()) {
                throw new IllegalStateException("blockColors." + id + " must be a JSON object");
            }
            JsonObject colors = block.getValue().getAsJsonObject();
            Map<String, Object> defaults = parseStates(id, requireObject(colors, "defaults"));
            JsonElement entriesElement = colors.get("entries");
            if (entriesElement == null || !entriesElement.isJsonArray()) {
                throw new IllegalStateException("blockColors." + id + ".entries must be a JSON array");
            }
            List<Map.Entry<Map<String, Object>, Color>> entries = new ArrayList<>();
            for (JsonElement entry : entriesElement.getAsJsonArray()) {
                if (!entry.isJsonArray() || entry.getAsJsonArray().size() != 2 || !entry.getAsJsonArray().get(0).isJsonObject()) {
                    throw new IllegalStateException("blockColors." + id + " entries must be [states, rgba] pairs");
                }
                JsonArray pair = entry.getAsJsonArray();
                entries.add(Map.entry(parseStates(id, pair.get(0).getAsJsonObject()), parseColor(id, pair.get(1))));
            }
            result.put(id, new BlockColors(defaults, entries));
        }
        return result;
    }

    private static Map<String, Object> parseStates(String blockId, JsonObject object) {
        Map<String, Object> states = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> state : object.entrySet()) {
            states.put(state.getKey(), parseStateValue(blockId, state.getKey(), state.getValue()));
        }
        return states;
    }

    private static Color parseColor(String blockId, JsonElement element) {
        if (!element.isJsonArray() || element.getAsJsonArray().size() != 4) {
            throw new IllegalStateException("blockColors." + blockId + " color must be an [r, g, b, a] array");
        }
        int[] channels = new int[4];
        for (int i = 0; i < 4; i++) {
            channels[i] = parseInt(element.getAsJsonArray().get(i), "blockColors." + blockId);
            if (channels[i] < 0 || channels[i] > 255) {
                throw new IllegalStateException("blockColors." + blockId + " channel out of range " + channels[i]);
            }
        }
        return new Color(channels[0], channels[1], channels[2], channels[3]);
    }

    private static int parseInt(JsonElement element, String where) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalStateException("Expected integer at " + where);
        }
        try {
            return element.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException e) {
            throw new IllegalStateException("Expected integer at " + where, e);
        }
    }

    private static JsonObject requireObject(JsonObject root, String key) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonObject()) {
            throw new IllegalStateException("Missing or non object top level key '" + key + "'");
        }
        return element.getAsJsonObject();
    }

    private static Object parseStateValue(String blockId, String stateName, JsonElement element) {
        if (!element.isJsonPrimitive()) {
            throw new IllegalStateException("Invalid state value in '" + blockId + "." + stateName + "'");
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        if (primitive.isString()) {
            return primitive.getAsString();
        }
        if (primitive.isNumber()) {
            try {
                BigDecimal decimal = primitive.getAsBigDecimal();
                return decimal.intValueExact();
            } catch (NumberFormatException | ArithmeticException e) {
                throw new IllegalStateException("Non integer state value in '" + blockId + "." + stateName + "'", e);
            }
        }
        throw new IllegalStateException("Unsupported state value in '" + blockId + "." + stateName + "'");
    }

    private static Map<String, List<String>> parseTagMap(String section, JsonObject object) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String id = entry.getKey();
            if (!entry.getValue().isJsonArray()) {
                throw new IllegalStateException("Tag list '" + id + "' in '" + section + "' must be a JSON array");
            }
            JsonArray array = entry.getValue().getAsJsonArray();
            List<String> tags = new ArrayList<>(array.size());
            for (JsonElement element : array) {
                if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
                    throw new IllegalStateException("Non string tag in '" + section + "." + id + "'");
                }
                tags.add(element.getAsString());
            }
            result.put(id, List.copyOf(tags));
        }
        return Collections.unmodifiableMap(result);
    }

    private static Map<String, Map<String, List<Object>>> copyBlockStateValues(
            Map<String, Map<String, List<Object>>> source
    ) {
        Map<String, Map<String, List<Object>>> blocks = new LinkedHashMap<>(source.size());
        for (Map.Entry<String, Map<String, List<Object>>> blockEntry : source.entrySet()) {
            Map<String, List<Object>> states = new LinkedHashMap<>(blockEntry.getValue().size());
            for (Map.Entry<String, List<Object>> stateEntry : blockEntry.getValue().entrySet()) {
                states.put(stateEntry.getKey(), List.copyOf(stateEntry.getValue()));
            }
            blocks.put(blockEntry.getKey(), Collections.unmodifiableMap(states));
        }
        return Collections.unmodifiableMap(blocks);
    }

    private static Map<String, List<String>> copyTagMap(Map<String, List<String>> source) {
        Map<String, List<String>> copy = new LinkedHashMap<>(source.size());
        for (Map.Entry<String, List<String>> entry : source.entrySet()) {
            copy.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }
}
