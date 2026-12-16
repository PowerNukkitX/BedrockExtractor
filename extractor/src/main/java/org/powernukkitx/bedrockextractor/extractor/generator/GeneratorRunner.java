package org.powernukkitx.bedrockextractor.extractor.generator;

import org.powernukkitx.bedrockextractor.api.output.Manifest;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Runs generators into a staged sibling directory and swaps the output directory only when every file succeeds.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class GeneratorRunner {
    public static final List<String> SKIPPED = List.of(
            "gamedata/furnace_xp.json",
            "gamedata/creativeitems_edu.json",
            "gamedata/block_color.json",
            "gamedata/tint_map.nbt",
            "gamedata/structures.nbt",
            "gamedata/legacy_block_data_map.json",
            "gamedata/skin_geometry.json",
            "mappings/blocks.json"
    );

    private GeneratorRunner() {
    }

    public static Manifest run(GeneratorContext context, List<Generator> generators, Set<String> only, Path output) throws IOException {
        Set<String> knownPaths = new HashSet<>();
        for (Generator generator : generators) {
            if (!knownPaths.add(generator.path())) {
                throw new IllegalArgumentException("Duplicate generator path " + generator.path());
            }
        }
        Set<String> filter = only == null ? Set.of() : only;
        for (String requested : filter) {
            if (!knownPaths.contains(requested)) {
                throw new IllegalArgumentException("Unknown generator path " + requested);
            }
        }
        List<Generator> selected = filter.isEmpty()
                ? generators
                : generators.stream().filter(generator -> filter.contains(generator.path())).toList();

        Path target = output.toAbsolutePath().normalize();
        Path parent = target.getParent();
        if (parent == null) {
            throw new IllegalArgumentException("Output directory must have a parent " + target);
        }
        Files.createDirectories(parent);
        Path staging = Files.createTempDirectory(parent, target.getFileName() + ".tmp-");
        boolean committed = false;
        try {
            List<OutputFile> outputs = new ArrayList<>(selected.size());
            for (Generator generator : selected) {
                OutputFile file;
                try {
                    file = generator.generate(context);
                } catch (Exception e) {
                    throw new IOException("Generator failed for " + generator.path(), e);
                }
                if (file == null) {
                    throw new IOException("Generator returned null for " + generator.path());
                }
                if (!generator.path().equals(file.path())) {
                    throw new IOException("Generator for " + generator.path() + " wrote unexpected path " + file.path());
                }
                writeFile(staging, file);
                outputs.add(file);
            }
            Manifest manifest = Manifest.of(context.release().version(), context.protocol(), outputs, SKIPPED);
            Files.write(staging.resolve("manifest.json"), manifest.toJson());
            replaceDirectory(staging, target);
            committed = true;
            return manifest;
        } finally {
            if (!committed) {
                deleteRecursively(staging);
            }
        }
    }

    private static void writeFile(Path root, OutputFile file) throws IOException {
        Path destination = root.resolve(file.path()).normalize();
        if (!destination.startsWith(root) || destination.equals(root)) {
            throw new IOException("Output path escapes output directory " + file.path());
        }
        Files.createDirectories(destination.getParent());
        Files.write(destination, file.content());
    }

    private static void replaceDirectory(Path staging, Path target) throws IOException {
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            Files.move(staging, target);
            return;
        }
        // Moving the previous output aside lets us restore it if moving the staged tree fails
        Path backup = target.resolveSibling(target.getFileName() + ".bak-" + UUID.randomUUID());
        Files.move(target, backup);
        try {
            Files.move(staging, target);
        } catch (IOException | RuntimeException e) {
            try {
                Files.move(backup, target);
            } catch (IOException suppressed) {
                e.addSuppressed(suppressed);
            }
            throw e;
        }
        deleteRecursively(backup);
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> paths = walk.sorted(Comparator.reverseOrder()).toList();
            for (Path path : paths) {
                Files.deleteIfExists(path);
            }
        }
    }
}
