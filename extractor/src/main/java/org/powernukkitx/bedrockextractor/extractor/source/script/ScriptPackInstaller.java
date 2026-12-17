package org.powernukkitx.bedrockextractor.extractor.source.script;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsProperties;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Installs the dump behavior pack into a BDS directory and enables it for a level.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class ScriptPackInstaller {
    public static final String PACK_UUID = "6f1d2c4e-8a3b-4c5d-9e7f-1a2b3c4d5e6f";

    private static final String PACK_DIR = "extractor_dump";
    private static final String SERVER_NET_MODULE = "@minecraft/server-net";
    private static final String SERVER_MODULE = "@minecraft/server";
    static final String SCRIPT_DOCS = "docs/script_modules/@minecraft";
    private static final Pattern BETA_DOC = Pattern.compile("server_(\\d+)\\.(\\d+)\\.(\\d+)-beta\\.json");
    private static final Gson PRETTY_GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private ScriptPackInstaller() {
    }

    public static void install(Path serverDir, String levelName, String dumpUrl, String errorUrl) throws IOException {
        Path packDir = serverDir.resolve("development_behavior_packs").resolve(PACK_DIR);
        Path scriptsDir = packDir.resolve("scripts");
        Files.createDirectories(scriptsDir);

        copyResource("dump_pack/manifest.json", packDir.resolve("manifest.json"));
        pinServerModule(packDir.resolve("manifest.json"), betaServerVersion(serverDir.resolve(SCRIPT_DOCS)));
        copyResource("dump_pack/scripts/main.js", scriptsDir.resolve("main.js"));
        String endpointJs = "export const DUMP_URL = \"" + dumpUrl + "\";\n"
                + "export const ERROR_URL = \"" + errorUrl + "\";\n";
        Files.writeString(scriptsDir.resolve("endpoint.js"), endpointJs, StandardCharsets.UTF_8);

        Path levelDir = serverDir.resolve("worlds").resolve(levelName);
        Files.createDirectories(levelDir);
        String worldPacks = "[{\"pack_id\":\"" + PACK_UUID + "\",\"version\":[1,0,0]}]\n";
        Files.writeString(levelDir.resolve("world_behavior_packs.json"), worldPacks, StandardCharsets.UTF_8);

        allowServerNet(serverDir.resolve("config").resolve("default").resolve("permissions.json"));
        BdsProperties.apply(serverDir.resolve("server.properties"), Map.of("level-name", levelName));
    }

    // block map colors only exist in the beta module, and its version moves with every release
    static String betaServerVersion(Path scriptDocs) throws IOException {
        if (!Files.isDirectory(scriptDocs)) {
            throw new IOException("Missing script module docs in " + scriptDocs);
        }
        int[] best = null;
        try (Stream<Path> files = Files.list(scriptDocs)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Matcher matcher = BETA_DOC.matcher(file.getFileName().toString());
                if (!matcher.matches()) {
                    continue;
                }
                int[] version = {Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3))};
                if (best == null || Arrays.compare(version, best) > 0) {
                    best = version;
                }
            }
        }
        if (best == null) {
            throw new IOException("No beta " + SERVER_MODULE + " module in " + scriptDocs);
        }
        return best[0] + "." + best[1] + "." + best[2] + "-beta";
    }

    private static void pinServerModule(Path manifestFile, String version) throws IOException {
        JsonObject manifest = JsonParser.parseString(Files.readString(manifestFile, StandardCharsets.UTF_8)).getAsJsonObject();
        boolean found = false;
        for (JsonElement dependency : manifest.getAsJsonArray("dependencies")) {
            JsonObject object = dependency.getAsJsonObject();
            if (object.has("module_name") && SERVER_MODULE.equals(object.get("module_name").getAsString())) {
                object.addProperty("version", version);
                found = true;
            }
        }
        if (!found) {
            throw new IOException("No " + SERVER_MODULE + " dependency in " + manifestFile);
        }
        Files.writeString(manifestFile, PRETTY_GSON.toJson(manifest) + "\n", StandardCharsets.UTF_8);
    }

    private static void copyResource(String resourcePath, Path target) throws IOException {
        try (InputStream in = ScriptPackInstaller.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("Missing classpath resource " + resourcePath);
            }
            Files.write(target, in.readAllBytes());
        }
    }

    private static void allowServerNet(Path permissionsFile) throws IOException {
        JsonObject root;
        if (Files.exists(permissionsFile)) {
            try {
                JsonElement parsed = JsonParser.parseString(Files.readString(permissionsFile, StandardCharsets.UTF_8));
                if (!parsed.isJsonObject()) {
                    throw new IOException("Expected JSON object in " + permissionsFile);
                }
                root = parsed.getAsJsonObject();
            } catch (JsonParseException e) {
                throw new IOException("Malformed JSON in " + permissionsFile, e);
            }
        } else {
            root = new JsonObject();
        }

        JsonArray allowed;
        JsonElement existing = root.get("allowed_modules");
        if (existing == null) {
            allowed = new JsonArray();
            root.add("allowed_modules", allowed);
        } else if (existing.isJsonArray()) {
            allowed = existing.getAsJsonArray();
        } else {
            throw new IOException("Expected allowed_modules array in " + permissionsFile);
        }

        for (JsonElement entry : allowed) {
            if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()
                    && SERVER_NET_MODULE.equals(entry.getAsString())) {
                return;
            }
        }
        allowed.add(SERVER_NET_MODULE);
        Files.createDirectories(permissionsFile.getParent());
        Files.writeString(permissionsFile, PRETTY_GSON.toJson(root) + "\n", StandardCharsets.UTF_8);
    }
}
