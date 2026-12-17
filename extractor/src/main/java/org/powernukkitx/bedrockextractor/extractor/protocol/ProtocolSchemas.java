package org.powernukkitx.bedrockextractor.extractor.protocol;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Reads versioned protocol schemas and models their documented wire layout.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
final class ProtocolSchemas {
    private static final List<String> CONSTRAINTS = List.of("minimum", "maximum", "exclusiveMinimum", "exclusiveMaximum",
            "minLength", "maxLength", "minItems", "maxItems", "minProperties", "maxProperties", "pattern",
            "x-runtime-constraint-description");
    private final Map<String, JsonObject> files = new TreeMap<>();
    final Map<String, String> filenames = new TreeMap<>();
    final Map<String, JsonObject> packets = new TreeMap<>();
    final Map<String, JsonObject> structs = new TreeMap<>();
    final Map<String, JsonObject> enums = new TreeMap<>();
    final String version;
    final int protocol;

    ProtocolSchemas(Path directory) throws IOException {
        files.putAll(read(directory));
        JsonObject first = files.values().iterator().next();
        version = first.get("x-minecraft-version").getAsString();
        protocol = first.get("x-protocol-version").getAsInt();
        Set<Integer> ids = new HashSet<>();
        Set<String> titles = new HashSet<>();
        for (var source : files.entrySet()) {
            JsonObject schema = source.getValue();
            String name = schema.get("title").getAsString();
            if (!titles.add(name)) {
                throw new IOException("Duplicate schema title " + name);
            }
            if (!version.equals(schema.get("x-minecraft-version").getAsString())
                    || protocol != schema.get("x-protocol-version").getAsInt()) {
                throw new IOException("Mixed schema versions at " + name);
            }
            filenames.put(name, source.getKey());
            JsonObject doc = new JsonObject();
            doc.addProperty("name", name);
            JsonObject meta = schema.getAsJsonObject("$metaProperties");
            if (meta != null && meta.has("[cereal:packet]")) {
                int id = meta.get("[cereal:packet]").getAsInt();
                if (!ids.add(id)) {
                    throw new IOException("Duplicate packet ID " + id);
                }
                doc.addProperty("id", id);
                copy(schema, "description", doc, "description");
                JsonElement notes = meta.get("[cereal:packet_details]");
                if (notes != null && notes.isJsonPrimitive() && !notes.getAsString().isBlank()) {
                    doc.add("notes", notes);
                }
                JsonObject body = packetBody(schema, name);
                if (body != schema) {
                    doc.addProperty("payload", body.get("title").getAsString());
                }
                doc.add("fields", fields(body));
                packets.put(name, doc);
            } else if (schema.has("enum") && schema.has("x-enum-binary-value")) {
                copy(schema, "description", doc, "description");
                doc.addProperty("type", typeName(schema));
                doc.add("values", enumValues(schema));
                copy(schema, "$enumDescription", doc, "valueDescriptions");
                enums.put(name, doc);
            } else {
                copy(schema, "description", doc, "description");
                if ("object".equals(string(schema, "type")) && !schema.has("additionalProperties")) {
                    doc.add("fields", fields(schema));
                } else {
                    shape(schema).entrySet().forEach(entry -> doc.add(entry.getKey(), entry.getValue()));
                }
                structs.put(name, doc);
            }
        }
        if (packets.isEmpty()) {
            throw new IOException("No packet schemas in " + directory);
        }
    }

    private JsonObject packetBody(JsonObject schema, String name) throws IOException {
        Set<String> visited = new HashSet<>();
        while (schema.has("$ref")) {
            String file = refFile(schema.get("$ref").getAsString());
            schema = files.get(file);
            if (schema == null || !visited.add(file)) {
                throw new IOException("Missing or cyclic packet payload reference " + file + " for " + name);
            }
        }
        if (!"object".equals(string(schema, "type"))) {
            throw new IOException("Packet payload is not an object for " + name);
        }
        return schema;
    }

    private JsonArray fields(JsonObject schema) throws IOException {
        JsonArray fields = new JsonArray();
        JsonObject properties = schema.getAsJsonObject("properties");
        if (properties == null) {
            return fields;
        }
        Set<String> required = new HashSet<>();
        if (schema.has("required")) {
            schema.getAsJsonArray("required").forEach(value -> required.add(value.getAsString()));
        }
        List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(properties.entrySet());
        Set<Integer> ordinals = new HashSet<>();
        for (var entry : entries) {
            JsonObject property = entry.getValue().getAsJsonObject();
            if (property.has("x-ordinal-index") && !ordinals.add(ordinal(property))) {
                throw new IOException("Duplicate field ordinal in " + schema.get("title"));
            }
        }
        entries.sort(Comparator.comparingInt(entry -> ordinal(entry.getValue().getAsJsonObject())));
        for (var entry : entries) {
            JsonObject field = new JsonObject();
            field.addProperty("name", entry.getKey());
            JsonObject property = entry.getValue().getAsJsonObject();
            shape(property).entrySet().forEach(part -> field.add(part.getKey(), part.getValue()));
            if (!required.contains(entry.getKey())) {
                field.addProperty("optional", true);
            }
            copy(property, "description", field, "description");
            fields.add(field);
        }
        return fields;
    }

    private JsonObject shape(JsonObject schema) throws IOException {
        JsonObject model = new JsonObject();
        if (schema.has("$ref")) {
            String file = refFile(schema.get("$ref").getAsString());
            JsonObject target = files.get(file);
            String name = target == null ? file.substring(0, file.length() - 5) : target.get("title").getAsString();
            if (target != null && target.has("enum") && schema.has("x-underlying-type")) {
                model.addProperty("type", typeName(schema));
                model.addProperty("enum", name);
            } else {
                model.addProperty("type", name);
            }
        } else if (schema.has("oneOf")) {
            model.addProperty("type", "variant");
            copy(schema, "x-control-value-type", model, "tagType");
            JsonArray alternatives = new JsonArray();
            for (JsonElement value : schema.getAsJsonArray("oneOf")) {
                alternatives.add(shape(value.getAsJsonObject()));
            }
            model.add("variants", alternatives);
        } else if (schema.has("items")) {
            model.addProperty("type", "array");
            model.add("items", shape(schema.getAsJsonObject("items")));
            if (schema.has("minItems") && schema.get("minItems").equals(schema.get("maxItems"))) {
                copy(schema, "minItems", model, "length");
            }
        } else if (schema.has("additionalProperties") && schema.get("additionalProperties").isJsonObject()) {
            model.addProperty("type", "map");
            JsonObject entry = schema.getAsJsonObject("additionalProperties");
            JsonObject parts = entry.getAsJsonObject("properties");
            if (parts != null && parts.has("key") && parts.has("value")) {
                model.add("keys", shape(parts.getAsJsonObject("key")));
                model.add("values", shape(parts.getAsJsonObject("value")));
            } else {
                JsonObject keys = schema.has("propertyNames")
                        ? shape(schema.getAsJsonObject("propertyNames")) : new JsonObject();
                if (!keys.has("type")) {
                    keys.addProperty("type", "string");
                }
                model.add("keys", keys);
                model.add("values", shape(entry));
            }
        } else {
            model.addProperty("type", typeName(schema));
            if (schema.has("properties")) {
                model.add("fields", fields(schema));
            }
            if (schema.has("enum") && schema.has("x-enum-binary-value")) {
                model.add("values", enumValues(schema));
            }
        }
        if (hasOption(schema, "Big Endian")) {
            model.addProperty("byteOrder", "big");
        }
        if (hasOption(schema, "No size compression")) {
            model.addProperty("compressLength", false);
        }
        if (hasOption(schema, "Allow unknown enum values")) {
            model.addProperty("allowUnknownEnumValues", true);
        }
        copy(schema, "const", model, "value");
        copy(schema, "default", model, "default");
        JsonObject constraints = new JsonObject();
        for (String key : CONSTRAINTS) {
            copy(schema, key, constraints, key.equals("x-runtime-constraint-description") ? "runtime" : key);
        }
        if (!constraints.isEmpty()) {
            model.add("constraints", constraints);
        }
        return model;
    }

    private static JsonArray enumValues(JsonObject schema) throws IOException {
        JsonArray names = schema.getAsJsonArray("enum");
        JsonArray values = schema.getAsJsonArray("x-enum-binary-value");
        if (names.size() != values.size()) {
            throw new IOException("Enum names and values differ in length for " + schema.get("title"));
        }
        JsonArray result = new JsonArray();
        for (int i = 0; i < names.size(); i++) {
            JsonObject member = new JsonObject();
            member.add("name", names.get(i));
            member.add("value", values.get(i));
            result.add(member);
        }
        return result;
    }

    private static String typeName(JsonObject schema) {
        String base = string(schema, "x-underlying-type");
        if (base == null) {
            String type = string(schema, "type");
            return switch (type == null ? "unknown" : type) {
                case "boolean" -> "bool";
                default -> type == null ? "unknown" : type;
            };
        }
        if (hasOption(schema, "Compression")) {
            return switch (base) {
                case "int32" -> "varint32";
                case "uint32" -> "uvarint32";
                case "int64" -> "varint64";
                case "uint64" -> "uvarint64";
                default -> base;
            };
        }
        return "boolean".equals(base) ? "bool" : base;
    }

    private static boolean hasOption(JsonObject schema, String option) {
        return schema.has("x-serialization-options")
                && schema.getAsJsonArray("x-serialization-options").contains(new JsonPrimitive(option));
    }

    private static int ordinal(JsonObject field) {
        return field.has("x-ordinal-index") ? field.get("x-ordinal-index").getAsInt() : Integer.MAX_VALUE;
    }

    static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static void copy(JsonObject from, String key, JsonObject to, String outputKey) {
        if (from.has(key)) {
            to.add(outputKey, from.get(key));
        }
    }

    private static String refFile(String ref) throws IOException {
        String file = ref.startsWith("./") ? ref.substring(2) : ref;
        if (!file.endsWith(".json") || file.indexOf('/') >= 0 || file.indexOf('\\') >= 0) {
            throw new IOException("Unsupported schema reference " + ref);
        }
        return file;
    }

    static Map<String, JsonObject> read(Path directory) throws IOException {
        Map<String, JsonObject> result = new TreeMap<>();
        try (Stream<Path> paths = Files.list(directory)) {
            for (Path file : paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList()) {
                try (var reader = Files.newBufferedReader(file)) {
                    result.put(file.getFileName().toString(), JsonParser.parseReader(reader).getAsJsonObject());
                } catch (RuntimeException e) {
                    throw new IOException("Invalid JSON in " + file, e);
                }
            }
        }
        if (result.isEmpty()) {
            throw new IOException("No JSON files in " + directory);
        }
        return result;
    }
}
