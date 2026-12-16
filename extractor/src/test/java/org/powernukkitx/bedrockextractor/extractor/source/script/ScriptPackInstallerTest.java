package org.powernukkitx.bedrockextractor.extractor.source.script;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that the dump pack lands in the server, points at the endpoint and gets enabled for the level.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class ScriptPackInstallerTest {
    private static final String DUMP = "http://127.0.0.1:41234/dump";
    private static final String ERROR = "http://127.0.0.1:41234/error";

    @TempDir
    Path server;

    @Test
    void installsPackEndpointPermissionsAndLevel() throws IOException {
        Files.writeString(server.resolve("server.properties"), """
                server-name=Dedicated Server
                level-name=Bedrock level
                """);
        Files.createDirectories(server.resolve("config/default"));
        Files.writeString(server.resolve("config/default/permissions.json"), """
                {"allowed_modules":["@minecraft/common","@minecraft/server","@minecraft/server-ui"]}
                """);

        ScriptPackInstaller.install(server, "extractor", DUMP, ERROR);

        Path pack = server.resolve("development_behavior_packs/extractor_dump");
        assertArrayEquals(resource("dump_pack/manifest.json"), Files.readAllBytes(pack.resolve("manifest.json")));
        assertArrayEquals(resource("dump_pack/scripts/main.js"), Files.readAllBytes(pack.resolve("scripts/main.js")));
        assertEquals("export const DUMP_URL = \"" + DUMP + "\";\nexport const ERROR_URL = \"" + ERROR + "\";\n",
                Files.readString(pack.resolve("scripts/endpoint.js")));

        JsonArray packs = JsonParser.parseString(Files.readString(server.resolve("worlds/extractor/world_behavior_packs.json"))).getAsJsonArray();
        assertEquals(1, packs.size());
        assertEquals(ScriptPackInstaller.PACK_UUID, packs.get(0).getAsJsonObject().get("pack_id").getAsString());
        assertEquals("[1,0,0]", packs.get(0).getAsJsonObject().get("version").toString());

        assertEquals(List.of("@minecraft/common", "@minecraft/server", "@minecraft/server-ui", "@minecraft/server-net"), allowedModules());
        assertEquals(List.of("server-name=Dedicated Server", "level-name=extractor"), Files.readAllLines(server.resolve("server.properties")));
    }

    @Test
    void secondInstallChangesNothingAndMissingPermissionsGetCreated() throws IOException {
        Files.writeString(server.resolve("server.properties"), "level-name=old\n");

        ScriptPackInstaller.install(server, "extractor", DUMP, ERROR);
        assertEquals(List.of("@minecraft/server-net"), allowedModules());
        byte[] packs = Files.readAllBytes(server.resolve("worlds/extractor/world_behavior_packs.json"));
        byte[] permissions = Files.readAllBytes(server.resolve("config/default/permissions.json"));

        ScriptPackInstaller.install(server, "extractor", DUMP, ERROR);

        assertArrayEquals(packs, Files.readAllBytes(server.resolve("worlds/extractor/world_behavior_packs.json")));
        assertArrayEquals(permissions, Files.readAllBytes(server.resolve("config/default/permissions.json")));
        assertEquals(List.of("level-name=extractor"), Files.readAllLines(server.resolve("server.properties")));
    }

    @Test
    void reinstallWithAnotherPortRewritesTheEndpoint() throws IOException {
        Files.writeString(server.resolve("server.properties"), "level-name=old\n");
        ScriptPackInstaller.install(server, "extractor", DUMP, ERROR);
        ScriptPackInstaller.install(server, "extractor", "http://127.0.0.1:5/dump", "http://127.0.0.1:5/error");
        assertTrue(Files.readString(server.resolve("development_behavior_packs/extractor_dump/scripts/endpoint.js"))
                .contains("http://127.0.0.1:5/dump"));
    }

    @Test
    void manifestDeclaresServerAndServerNet() throws IOException {
        JsonObject manifest = JsonParser.parseString(new String(resource("dump_pack/manifest.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        assertEquals(2, manifest.get("format_version").getAsInt());
        JsonObject header = manifest.getAsJsonObject("header");
        assertEquals("6f1d2c4e-8a3b-4c5d-9e7f-1a2b3c4d5e6f", ScriptPackInstaller.PACK_UUID);
        assertEquals(ScriptPackInstaller.PACK_UUID, header.get("uuid").getAsString());
        assertEquals("[1,0,0]", header.get("version").toString());

        JsonObject module = manifest.getAsJsonArray("modules").get(0).getAsJsonObject();
        assertEquals("script", module.get("type").getAsString());
        assertEquals("7a2e3d5f-9b4c-4d6e-8f1a-2b3c4d5e6f7a", module.get("uuid").getAsString());
        assertEquals("scripts/main.js", module.get("entry").getAsString());

        List<String> dependencies = new ArrayList<>();
        manifest.getAsJsonArray("dependencies").forEach(element -> dependencies.add(
                element.getAsJsonObject().get("module_name").getAsString() + "@" + element.getAsJsonObject().get("version").getAsString()));
        assertEquals(List.of("@minecraft/server@2.12.0", "@minecraft/server-net@1.0.0-beta"), dependencies);
    }

    @Test
    void scriptPostsToTheImportedUrlsAndSpreadsWork() throws IOException {
        String script = new String(resource("dump_pack/scripts/main.js"), StandardCharsets.UTF_8);
        assertTrue(script.contains("./endpoint.js"), "endpoint import");
        assertTrue(script.contains("DUMP_URL") && script.contains("ERROR_URL"), "both urls used");
        assertTrue(script.contains("runJob"), "work must be spread over ticks");
        assertTrue(script.contains("@minecraft/server-net"), "posts with server-net");
    }

    private List<String> allowedModules() throws IOException {
        List<String> modules = new ArrayList<>();
        JsonParser.parseString(Files.readString(server.resolve("config/default/permissions.json")))
                .getAsJsonObject().getAsJsonArray("allowed_modules").forEach(element -> modules.add(element.getAsString()));
        return modules;
    }

    private static byte[] resource(String path) throws IOException {
        try (InputStream in = ScriptPackInstaller.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IOException("Missing resource " + path);
            }
            return in.readAllBytes();
        }
    }
}
