package org.powernukkitx.bedrockextractor.extractor.protocol;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Writes one file per protocol definition and an index of relative paths.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
final class ProtocolOutput {
    private static final Set<String> OUTPUT_ENTRIES = Set.of("index.json", "packets", "structs", "enums",
            "verification.json", "packets.json", "structs.json", "enums.json");

    private ProtocolOutput() {
    }

    static void write(Path output, ProtocolSchemas schemas, JsonObject report) throws IOException {
        checkTarget(output);
        Files.createDirectories(output.getParent());
        Path staging = Files.createTempDirectory(output.getParent(), ".protocol-");
        try {
            JsonObject index = new JsonObject();
            index.addProperty("formatVersion", 2);
            index.addProperty("schemaVersion", schemas.version);
            index.addProperty("protocol", schemas.protocol);
            index.add("packets", writeCategory(staging, "packets", schemas,
                    schemas.packets.values().stream()
                            .sorted(Comparator.comparingInt(packet -> packet.get("id").getAsInt())).toList()));
            index.add("structs", writeCategory(staging, "structs", schemas, schemas.structs.values()));
            index.add("enums", writeCategory(staging, "enums", schemas, schemas.enums.values()));
            if (report != null) {
                index.addProperty("verification", "verification.json");
                writeJson(staging.resolve("verification.json"), report);
            }
            writeJson(staging.resolve("index.json"), index);
            install(staging, output);
        } finally {
            deleteTree(staging);
        }
    }

    private static JsonArray writeCategory(Path root, String category, ProtocolSchemas schemas,
                                           Iterable<JsonObject> documents) throws IOException {
        Path directory = Files.createDirectory(root.resolve(category));
        JsonArray entries = new JsonArray();
        Set<String> filenames = new HashSet<>();
        for (JsonObject document : documents) {
            String name = document.get("name").getAsString();
            String filename = schemas.filenames.get(name);
            if (!filename.matches("[A-Za-z0-9_(). -]+\\.json")
                    || !filenames.add(filename.toLowerCase(Locale.ROOT))) {
                throw new IOException("Unsafe or duplicate protocol filename " + filename);
            }
            writeJson(directory.resolve(filename), document);
            JsonObject entry = new JsonObject();
            entry.addProperty("name", name);
            if (document.has("id")) {
                entry.add("id", document.get("id"));
            }
            entry.addProperty("path", category + "/" + filename);
            entries.add(entry);
        }
        return entries;
    }

    private static void writeJson(Path file, JsonObject document) throws IOException {
        Files.write(file, JsonWriter.write(document, true));
    }

    private static void checkTarget(Path output) throws IOException {
        if (output.getParent() == null) {
            throw new IllegalArgumentException("Protocol output needs a parent directory");
        }
        if (!Files.exists(output)) {
            return;
        }
        try (Stream<Path> files = Files.list(output)) {
            var entries = files.toList();
            if (entries.isEmpty()) {
                return;
            }
            if (entries.stream().anyMatch(path -> !OUTPUT_ENTRIES.contains(path.getFileName().toString()))) {
                throw new IllegalArgumentException("Protocol output contains unrelated files " + output);
            }
        }
        Path index = output.resolve("index.json");
        if (Files.isRegularFile(index)) {
            try (var reader = Files.newBufferedReader(index)) {
                JsonObject previous = JsonParser.parseReader(reader).getAsJsonObject();
                int version = previous.get("formatVersion").getAsInt();
                if ((version == 1 || version == 2) && previous.has("schemaVersion") && previous.has("protocol")) {
                    return;
                }
            } catch (RuntimeException ignored) {
            }
        }
        throw new IllegalArgumentException("Protocol output is not an existing generated directory " + output);
    }

    private static void install(Path staging, Path output) throws IOException {
        if (!Files.exists(output)) {
            Files.move(staging, output);
            return;
        }
        Path backup = Files.createTempDirectory(output.getParent(), ".protocol-backup-");
        Path previous = backup.resolve("previous");
        try {
            Files.move(output, previous);
            try {
                Files.move(staging, output);
            } catch (IOException | RuntimeException failure) {
                try {
                    Files.move(previous, output);
                } catch (IOException | RuntimeException rollback) {
                    failure.addSuppressed(rollback);
                }
                throw failure;
            }
            deleteTree(previous);
        } finally {
            if (!Files.exists(previous)) {
                Files.deleteIfExists(backup);
            }
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (Files.exists(root)) {
            try (Stream<Path> paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }
}
