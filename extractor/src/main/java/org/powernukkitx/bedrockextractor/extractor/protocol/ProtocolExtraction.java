package org.powernukkitx.bedrockextractor.extractor.protocol;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Produces readable protocol documentation and an optional comparison report.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
public final class ProtocolExtraction {
    public static final String USAGE = """
              protocol --schemas=<dir> [--output=<dir>] [--runtime=<dir> --runtime-build=<build> --runtime-protocol=<number>] [--strict]""";

    private ProtocolExtraction() {
    }

    public static int run(String[] args, PrintStream out, PrintStream err) throws IOException {
        Map<String, String> options = parse(args);
        Path schemasPath = Path.of(required(options, "--schemas")).toRealPath();
        Path runtimePath = options.containsKey("--runtime") ? Path.of(options.get("--runtime")).toRealPath() : null;
        boolean strict = options.containsKey("--strict");
        if (runtimePath == null && (strict || options.containsKey("--runtime-build") || options.containsKey("--runtime-protocol"))) {
            throw invalid("Runtime options require --runtime");
        }
        Path output = Path.of(options.getOrDefault("--output", "generated/protocol")).toAbsolutePath().normalize();
        output = canonicalOutput(output);
        if (overlaps(output, schemasPath) || runtimePath != null && overlaps(output, runtimePath)) {
            throw invalid("Output cannot overlap a source directory");
        }
        ProtocolSchemas schemas = new ProtocolSchemas(schemasPath);
        Map<String, JsonObject> documents = new LinkedHashMap<>();
        JsonObject report = null;
        if (runtimePath != null) {
            String build = required(options, "--runtime-build");
            if (!build.matches("[0-9]+(?:\\.[0-9]+){3}")) {
                throw invalid("Expected a four component --runtime-build");
            }
            int protocol = Integer.parseInt(required(options, "--runtime-protocol"));
            if (protocol != schemas.protocol) {
                throw invalid("Schema protocol " + schemas.protocol + " does not match runtime protocol " + protocol);
            }
            report = new ProtocolCheck().run(schemas, runtimePath, build);
        }

        JsonObject index = new JsonObject();
        index.addProperty("formatVersion", 1);
        index.addProperty("schemaVersion", schemas.version);
        index.addProperty("protocol", schemas.protocol);
        index.addProperty("packets", "packets.json");
        index.addProperty("structs", "structs.json");
        index.addProperty("enums", "enums.json");
        if (report != null) {
            index.addProperty("verification", "verification.json");
        }
        documents.put("index.json", index);
        documents.put("packets.json", list("packets", schemas.packets.values().stream()
                .sorted(Comparator.comparingInt(packet -> packet.get("id").getAsInt())).toList()));
        documents.put("structs.json", list("structs", schemas.structs.values()));
        documents.put("enums.json", list("enums", schemas.enums.values()));
        if (report != null) {
            documents.put("verification.json", report);
        }

        Files.createDirectories(output);
        for (var entry : documents.entrySet()) {
            Path destination = output.resolve(entry.getKey());
            Path temporary = Files.createTempFile(output, "." + entry.getKey(), ".tmp");
            try {
                Files.write(temporary, JsonWriter.write(entry.getValue(), true));
                Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }
        out.println("Wrote protocol " + schemas.protocol + " with " + schemas.packets.size() + " packets, "
                + schemas.structs.size() + " types and " + schemas.enums.size() + " enums to " + output);
        if (report != null) {
            int count = report.getAsJsonArray("differences").size();
            out.println("Runtime comparison found " + count + " differences");
            if (strict && count > 0) {
                err.println("Runtime comparison failed. See " + output.resolve("verification.json"));
                return 1;
            }
        }
        return 0;
    }

    private static JsonObject list(String key, Iterable<JsonObject> entries) {
        JsonArray array = new JsonArray();
        entries.forEach(array::add);
        JsonObject document = new JsonObject();
        document.add(key, array);
        return document;
    }

    private static Path canonicalOutput(Path output) throws IOException {
        if (Files.exists(output)) {
            return output.toRealPath();
        }
        return canonicalOutput(output.getParent()).resolve(output.getFileName());
    }

    private static boolean overlaps(Path output, Path source) {
        return output.startsWith(source) || source.startsWith(output);
    }

    private static Map<String, String> parse(String[] args) {
        Map<String, String> options = new LinkedHashMap<>();
        for (int i = 1; i < args.length; i++) {
            String arg = args[i];
            int split = arg.indexOf('=');
            String option = split < 0 ? arg : arg.substring(0, split);
            String value = split < 0 ? "" : arg.substring(split + 1);
            switch (option) {
                case "--schemas", "--output", "--runtime", "--runtime-build", "--runtime-protocol" -> {
                    if (value.isBlank()) {
                        throw invalid("Missing value for " + option);
                    }
                }
                case "--strict" -> {
                    if (split >= 0) {
                        throw invalid("Unexpected value for " + option);
                    }
                }
                default -> throw invalid("Unknown option " + option);
            }
            if (options.putIfAbsent(option, value) != null) {
                throw invalid("Repeated option " + option);
            }
        }
        return options;
    }

    private static String required(Map<String, String> options, String option) {
        String value = options.get(option);
        if (value == null) {
            throw invalid("Missing option " + option);
        }
        return value;
    }

    private static IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException(message + "\nUsage:\n" + USAGE);
    }
}
