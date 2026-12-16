package org.powernukkitx.bedrockextractor.extractor.generator;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.powernukkitx.bedrockextractor.api.output.Manifest;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that the runner writes all files or none, and what the manifest says.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class GeneratorRunnerTest {
    private static final GeneratorContext CONTEXT = new GeneratorContext(
            new BdsRelease("1.26.71.1", URI.create("https://example.invalid/bedrock-server-1.26.71.1.zip")),
            2259, null, List.of(), List.of(), List.of(), null, null, null);

    @TempDir
    Path temp;

    @Test
    void writesEveryFileAndTheManifest() throws IOException {
        Path out = temp.resolve("generated");
        Manifest manifest = GeneratorRunner.run(CONTEXT, List.of(
                fixed("gamedata/a.json", "{}\n"),
                fixed("mappings/b.json", "[]\n")), Set.of(), out);

        assertEquals("{}\n", Files.readString(out.resolve("gamedata/a.json")));
        assertEquals("[]\n", Files.readString(out.resolve("mappings/b.json")));
        assertEquals("1.26.71.1", manifest.bdsVersion());
        assertEquals("1.26.70", manifest.releaseTag());
        assertEquals(2259, manifest.protocol());
        assertEquals(List.of("gamedata/a.json", "mappings/b.json"), List.copyOf(manifest.sha256().keySet()));
        assertEquals(GeneratorRunner.SKIPPED, manifest.skipped());
        assertArrayEquals(manifest.toJson(), Files.readAllBytes(out.resolve("manifest.json")));
        assertEquals(Set.of("gamedata/a.json", "mappings/b.json", "manifest.json"), files(out));
    }

    @Test
    void skippedListIsExact() {
        assertEquals(List.of(
                "gamedata/furnace_xp.json",
                "gamedata/creativeitems_edu.json",
                "gamedata/block_color.json",
                "gamedata/tint_map.nbt",
                "gamedata/structures.nbt",
                "gamedata/legacy_block_data_map.json",
                "gamedata/skin_geometry.json",
                "mappings/blocks.json"), GeneratorRunner.SKIPPED);
    }

    @Test
    void replacesPreviousOutputCompletely() throws IOException {
        Path out = temp.resolve("generated");
        Files.createDirectories(out.resolve("gamedata/old"));
        Files.writeString(out.resolve("gamedata/old/stale.json"), "stale");
        GeneratorRunner.run(CONTEXT, List.of(fixed("gamedata/a.json", "{}\n")), Set.of(), out);
        assertEquals(Set.of("gamedata/a.json", "manifest.json"), files(out));
    }

    @Test
    void failingGeneratorLeavesOutputUntouchedAndNoTempBehind() throws IOException {
        Path out = temp.resolve("generated");
        Files.createDirectories(out);
        Files.writeString(out.resolve("keep.json"), "keep");
        List<String> ran = new ArrayList<>();
        Generator boom = new Generator() {
            @Override
            public String path() {
                return "gamedata/boom.json";
            }

            @Override
            public OutputFile generate(GeneratorContext context) {
                ran.add(path());
                throw new IllegalStateException("kaboom");
            }
        };

        IOException e = assertThrows(IOException.class, () -> GeneratorRunner.run(CONTEXT,
                List.of(fixed("gamedata/a.json", "{}\n"), boom), Set.of(), out));

        assertTrue(e.getMessage().contains("gamedata/boom.json"), e.getMessage());
        assertEquals(List.of("gamedata/boom.json"), ran);
        assertEquals(Set.of("keep.json"), files(out));
        assertEquals("keep", Files.readString(out.resolve("keep.json")));
        try (Stream<Path> siblings = Files.list(temp)) {
            assertEquals(List.of(out), siblings.toList());
        }
    }

    @Test
    void onlyFiltersAndRejectsUnknownPaths() throws IOException {
        Path out = temp.resolve("generated");
        List<Generator> generators = List.of(fixed("gamedata/a.json", "a"), fixed("gamedata/b.json", "b"));
        Manifest manifest = GeneratorRunner.run(CONTEXT, generators, Set.of("gamedata/b.json"), out);
        assertEquals(Set.of("gamedata/b.json", "manifest.json"), files(out));
        assertEquals(List.of("gamedata/b.json"), List.copyOf(manifest.sha256().keySet()));

        assertThrows(IllegalArgumentException.class,
                () -> GeneratorRunner.run(CONTEXT, generators, Set.of("gamedata/nope.json"), temp.resolve("other")));
    }

    @Test
    void duplicatePathsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> GeneratorRunner.run(CONTEXT,
                List.of(fixed("gamedata/a.json", "a"), fixed("gamedata/a.json", "b")), Set.of(), temp.resolve("out")));
    }

    @Test
    void manifestJsonListsHashes() throws IOException {
        Path out = temp.resolve("generated");
        GeneratorRunner.run(CONTEXT, List.of(fixed("mappings/b.json", "abc")), Set.of(), out);
        JsonObject json = JsonParser.parseString(Files.readString(out.resolve("manifest.json"))).getAsJsonObject();
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                json.getAsJsonObject("sha256").get("mappings/b.json").getAsString());
        assertEquals("1.26.70", json.get("releaseTag").getAsString());
    }

    private static Generator fixed(String path, String content) {
        return new Generator() {
            @Override
            public String path() {
                return path;
            }

            @Override
            public OutputFile generate(GeneratorContext context) {
                return new OutputFile(path, content.getBytes(StandardCharsets.UTF_8));
            }
        };
    }

    private static Set<String> files(Path root) throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            return walk.filter(Files::isRegularFile)
                    .map(path -> root.relativize(path).toString().replace('\\', '/'))
                    .collect(java.util.stream.Collectors.toSet());
        }
    }
}
