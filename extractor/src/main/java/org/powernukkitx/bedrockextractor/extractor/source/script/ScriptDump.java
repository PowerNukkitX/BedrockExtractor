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
 * Block state values, block tags and item tags dumped by the behavior pack script.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record ScriptDump(
        Map<String, Map<String, List<Object>>> blockStateValues,
        Map<String, List<String>> blockTags,
        Map<String, List<String>> itemTags
) {
    public ScriptDump {
        blockStateValues = copyBlockStateValues(blockStateValues);
        blockTags = copyTagMap(blockTags);
        itemTags = copyTagMap(itemTags);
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
        return new ScriptDump(blocks, blockTags, itemTags);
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
