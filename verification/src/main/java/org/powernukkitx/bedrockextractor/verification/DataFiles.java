package org.powernukkitx.bedrockextractor.verification;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.cloudburstmc.nbt.NBTInputStream;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;

/**
 * Shared readers and formatting helpers for generated JSON and NBT files.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
final class DataFiles {
    static final String BLOCK_PALETTE = "gamedata/block_palette.nbt";
    static final String ITEM_PALETTE = "gamedata/item_palette.json";
    static final String CREATIVE_ITEMS = "gamedata/creative_items.json";
    static final String RECIPES = "gamedata/recipes.json";
    static final String BLOCK_TAGS = "gamedata/block_tags.json";
    static final String ITEM_TAGS = "gamedata/item_tags.json";
    static final String BIOMES = "gamedata/biomes.json";
    static final String BIOME_DEFINITIONS = "gamedata/biome_definitions.nbt";
    static final String BIOME_MAPPINGS = "mappings/biomes.json";
    static final String LEVEL_SOUND_ID_MAP = "mappings/level_sound_id_map.json";
    static final String MANIFEST = "manifest.json";

    private static final int MAX_SHOWN = 10;

    private DataFiles() {
    }

    static JsonObject readJsonObject(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("Missing file " + file);
        }
        try {
            JsonElement parsed = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
            if (!(parsed instanceof JsonObject object)) {
                throw new IOException("Expected a JSON object in " + file);
            }
            return object;
        } catch (JsonParseException e) {
            throw new IOException("Invalid JSON in " + file, e);
        }
    }

    static NbtMap readGzipNbt(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("Missing file " + file);
        }
        try (NBTInputStream reader = NbtUtils.createGZIPReader(Files.newInputStream(file))) {
            Object tag = reader.readTag();
            if (!(tag instanceof NbtMap map)) {
                throw new IOException("Expected compound root in " + file);
            }
            return map;
        } catch (RuntimeException e) {
            throw new IOException("Invalid NBT in " + file, e);
        }
    }

    static NbtMap decodeBase64NbtLE(String encoded) throws IOException {
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded);
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid base64", e);
        }
        try (NBTInputStream reader = NbtUtils.createReaderLE(new ByteArrayInputStream(bytes))) {
            Object tag = reader.readTag();
            if (!(tag instanceof NbtMap map)) {
                throw new IOException("Expected compound tag");
            }
            return map;
        } catch (RuntimeException e) {
            throw new IOException("Invalid little endian NBT", e);
        }
    }

    static List<NbtMap> readBlockPaletteEntries(Path file) throws IOException {
        NbtMap root = readGzipNbt(file);
        Object raw = root.get("blocks");
        if (!(raw instanceof NbtList<?> list)) {
            throw new IOException("Missing blocks list in " + file);
        }
        List<NbtMap> entries = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            Object element = list.get(i);
            if (!(element instanceof NbtMap entry)) {
                throw new IOException("Non compound block entry at index " + i + " in " + file);
            }
            entries.add(entry);
        }
        return entries;
    }

    static JsonObject requireObject(JsonObject parent, String key, String context) throws IOException {
        JsonElement element = parent.get(key);
        if (!(element instanceof JsonObject object)) {
            throw new IOException("Expected object " + key + " in " + context);
        }
        return object;
    }

    static JsonArray requireArray(JsonObject parent, String key, String context) throws IOException {
        JsonElement element = parent.get(key);
        if (!(element instanceof JsonArray array)) {
            throw new IOException("Expected array " + key + " in " + context);
        }
        return array;
    }

    static String requireString(JsonElement element, String context) throws IOException {
        if (!(element instanceof JsonPrimitive primitive) || !primitive.isString()) {
            throw new IOException("Expected string for " + context);
        }
        return primitive.getAsString();
    }

    static int requireInt(JsonElement element, String context) throws IOException {
        if (!(element instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
            throw new IOException("Expected integer for " + context);
        }
        try {
            return Integer.parseInt(primitive.getAsString());
        } catch (NumberFormatException e) {
            throw new IOException("Expected integer for " + context, e);
        }
    }

    static String formatOffending(Collection<String> offending, String reason) {
        int total = offending.size();
        List<String> shown = offending.stream().limit(MAX_SHOWN).toList();
        String values = String.join(", ", shown);
        if (total > MAX_SHOWN) {
            return total + " " + reason + " (showing " + MAX_SHOWN + "): " + values;
        }
        return total + " " + reason + ": " + values;
    }
}
