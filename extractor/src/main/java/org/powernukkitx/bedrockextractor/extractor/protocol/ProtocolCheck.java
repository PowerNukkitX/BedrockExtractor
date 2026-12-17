package org.powernukkitx.bedrockextractor.extractor.protocol;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Compares official schemas with an independently collected server reflection dump.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
final class ProtocolCheck {
    private static final Set<String> UNSPECIFIED_TYPES = Set.of("object", "integer", "number", "unknown");
    private final JsonArray differences = new JsonArray();
    private final JsonObject coverage = new JsonObject();
    private int comparedFields;
    private int comparedTypes;
    private int uncheckedTypes;

    JsonObject run(ProtocolSchemas schemas, Path dump, String build) throws IOException {
        compare("packets", schemas.packets, byName(dump.resolve("packets"), "fields", true), true, false);
        compare("structs", schemas.structs, byName(dump.resolve("types"), "fields", false), false, false);
        compare("enums", schemas.enums, byName(dump.resolve("enums"), "values", false), false, true);

        JsonObject report = new JsonObject();
        report.addProperty("runtimeBuild", build);
        report.addProperty("protocol", schemas.protocol);
        report.addProperty("status", differences.isEmpty() ? "matched" : "differences");
        report.add("coverage", coverage);
        report.addProperty("fieldsCompared", comparedFields);
        report.addProperty("fieldTypesCompared", comparedTypes);
        report.addProperty("fieldTypesNotCompared", uncheckedTypes);
        report.add("differences", differences);
        return report;
    }

    private void compare(String category, Map<String, JsonObject> source, Map<String, JsonObject> runtime,
                         boolean packet, boolean enumeration) throws IOException {
        JsonArray schemaOnly = new JsonArray();
        JsonArray runtimeOnly = new JsonArray();
        int matched = 0;
        for (var entry : source.entrySet()) {
            String name = entry.getKey();
            JsonObject schema = entry.getValue();
            JsonObject actual = runtime.get(name);
            if (actual == null) {
                schemaOnly.add(name);
                if (packet) {
                    difference(category, name, "presence", new JsonPrimitive(true), new JsonPrimitive(false));
                }
                continue;
            }
            matched++;
            if (packet) {
                equal(category, name, "id", schema.get("id"), actual.get("id"));
            }
            if (enumeration) {
                compareMembers(category, name, members(schema), members(actual));
            } else if (schema.has("fields")) {
                compareFields(category, name, schema.getAsJsonArray("fields"), actual.getAsJsonArray("fields"));
            } else {
                matched--;
                schemaOnly.add(name);
                runtimeOnly.add(name);
            }
        }

        for (String name : runtime.keySet()) {
            if (!source.containsKey(name)) {
                runtimeOnly.add(name);
                if (packet) {
                    difference(category, name, "presence", new JsonPrimitive(false), new JsonPrimitive(true));
                }
            }
        }

        JsonObject counts = new JsonObject();
        counts.addProperty("schemaCount", source.size());
        counts.addProperty("runtimeCount", runtime.size());
        counts.addProperty("compared", matched);
        counts.add("schemaOnly", schemaOnly);
        counts.add("runtimeOnly", runtimeOnly);
        coverage.add(category, counts);
    }

    private void compareFields(String category, String name, JsonArray schema, JsonArray runtime) {
        equal(category, name, "fieldOrder", fieldNames(schema), fieldNames(runtime));
        Map<String, JsonObject> runtimeFields = new TreeMap<>();
        for (JsonElement element : runtime) {
            JsonObject field = element.getAsJsonObject();
            runtimeFields.put(ProtocolSchemas.string(field, "name"), field);
        }
        for (JsonElement element : schema) {
            JsonObject field = element.getAsJsonObject();
            String fieldName = ProtocolSchemas.string(field, "name");
            JsonObject other = runtimeFields.get(fieldName);
            if (other == null) {
                continue;
            }
            comparedFields++;
            String path = "fields." + fieldName + ".";
            equal(category, name, path + "optional", optional(field), optional(other));
            JsonElement expected = comparableType(field);
            JsonElement actual = other.get("type");
            if (expected != null && actual != null && actual.isJsonPrimitive()) {
                comparedTypes++;
                equal(category, name, path + "type", expected, actual);
                equal(category, name, path + "enum", field.get("enum"), other.get("enum"));
                equal(category, name, path + "value", field.get("value"), other.get("value"));
                if (field.has("length")) {
                    equal(category, name, path + "length", field.get("length"), other.get("repeat"));
                }
                equal(category, name, path + "repeated", new JsonPrimitive(field.has("items")),
                        new JsonPrimitive(other.has("repeat")));
            } else {
                uncheckedTypes++;
            }
        }
    }

    private static JsonElement comparableType(JsonObject field) {
        String type = ProtocolSchemas.string(field, "type");
        if (type == null || UNSPECIFIED_TYPES.contains(type) || field.has("fields")
                || field.has("variants") || field.has("values") || field.has("byteOrder")) {
            return null;
        }
        if (field.has("items")) {
            JsonObject item = field.getAsJsonObject("items");
            return item.has("items") ? null : comparableType(item);
        }
        return new JsonPrimitive(type);
    }

    private static JsonPrimitive optional(JsonObject field) {
        return new JsonPrimitive(field.has("optional") && field.get("optional").getAsBoolean());
    }

    private static JsonArray fieldNames(JsonArray fields) {
        JsonArray names = new JsonArray();
        for (JsonElement element : fields) {
            names.add(element.getAsJsonObject().get("name"));
        }
        return names;
    }

    private static JsonObject members(JsonObject enumeration) throws IOException {
        JsonObject members = new JsonObject();
        for (JsonElement value : enumeration.getAsJsonArray("values")) {
            JsonObject member = value.getAsJsonObject();
            String name = ProtocolSchemas.string(member, "name");
            if (members.has(name)) {
                throw new IOException("Duplicate enum member " + name + " in " + enumeration.get("name"));
            }
            members.add(name, member.get("value"));
        }
        return members;
    }

    private void compareMembers(String category, String name, JsonObject schema, JsonObject runtime) {
        Set<String> names = new TreeSet<>(schema.keySet());
        names.addAll(runtime.keySet());
        for (String member : names) {
            equal(category, name, "values." + member, schema.get(member), runtime.get(member));
        }
    }

    private static Map<String, JsonObject> byName(Path directory, String array, boolean packet) throws IOException {
        Map<String, JsonObject> result = new TreeMap<>();
        Set<Integer> ids = new HashSet<>();
        for (JsonObject schema : ProtocolSchemas.read(directory).values()) {
            String name = ProtocolSchemas.string(schema, "name");
            if (name == null || name.isBlank() || result.putIfAbsent(name, schema) != null) {
                throw new IOException("Missing or duplicate dump name " + name + " in " + directory);
            }
            if (!schema.has(array) || !schema.get(array).isJsonArray()) {
                throw new IOException("Missing dump " + array + " for " + name);
            }
            if (packet && (!schema.has("id") || !ids.add(schema.get("id").getAsInt()))) {
                throw new IOException("Missing or duplicate dump packet ID for " + name);
            }
        }
        return result;
    }

    private void equal(String category, String name, String path, JsonElement schema, JsonElement runtime) {
        if (!Objects.equals(schema, runtime)) {
            difference(category, name, path, schema, runtime);
        }
    }

    private void difference(String category, String name, String path, JsonElement schema, JsonElement runtime) {
        JsonObject difference = new JsonObject();
        difference.addProperty("kind", category);
        difference.addProperty("name", name);
        difference.addProperty("path", path);
        if (schema != null) {
            difference.add("schema", schema);
        }
        if (runtime != null) {
            difference.add("runtime", runtime);
        }
        differences.add(difference);
    }
}
