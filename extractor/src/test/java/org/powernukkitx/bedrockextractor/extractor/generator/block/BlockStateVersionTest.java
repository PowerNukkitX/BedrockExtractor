package org.powernukkitx.bedrockextractor.extractor.generator.block;

import org.cloudburstmc.nbt.NBTOutputStream;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.nbt.NbtUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Checks reading the highest block state version from behavior pack structure files.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class BlockStateVersionTest {
    @TempDir
    Path temp;

    @Test
    void returnsHighestVersionAcrossStructureFiles() throws IOException {
        writeStructure(temp.resolve("behavior_packs/vanilla_old/structures/a.mcstructure"), List.of(
                state("minecraft:stone", 18090528),
                state("minecraft:dirt", 18163713)));
        writeStructure(temp.resolve("behavior_packs/vanilla_new/structures/nested/b.mcstructure"), List.of(
                state("minecraft:oak_planks", 18168865),
                state("minecraft:air", 18100000)));
        Files.writeString(temp.resolve("behavior_packs/vanilla_new/manifest.json"), "not nbt");

        assertEquals(18168865, BlockStateVersion.read(temp));
    }

    @Test
    void throwsWhenNoStructureFilesExist() throws IOException {
        Files.createDirectories(temp.resolve("behavior_packs/vanilla/structures"));
        Files.writeString(temp.resolve("behavior_packs/vanilla/readme.txt"), "empty");

        assertThrows(IOException.class, () -> BlockStateVersion.read(temp));
    }

    @Test
    void throwsWhenStructuresContainNoVersions() throws IOException {
        writeStructure(temp.resolve("behavior_packs/vanilla/structures/empty.mcstructure"), List.of());
        writeStructure(temp.resolve("behavior_packs/vanilla/structures/noversion.mcstructure"), List.of(
                NbtMap.builder().putString("name", "minecraft:air").build()));

        assertThrows(IOException.class, () -> BlockStateVersion.read(temp));
    }

    @Test
    void throwsWhenBehaviorPacksDirectoryIsMissing() {
        assertThrows(IOException.class, () -> BlockStateVersion.read(temp.resolve("missing")));
    }

    private static NbtMap state(String name, int version) {
        return NbtMap.builder()
                .putString("name", name)
                .putCompound("states", NbtMap.EMPTY)
                .putInt("version", version)
                .build();
    }

    private static void writeStructure(Path file, List<NbtMap> palette) throws IOException {
        Files.createDirectories(file.getParent());
        NbtMap root = NbtMap.builder()
                .putCompound("structure", NbtMap.builder()
                        .putCompound("palette", NbtMap.builder()
                                .putCompound("default", NbtMap.builder()
                                        .putList("block_palette", NbtType.COMPOUND, palette)
                                        .build())
                                .build())
                        .build())
                .build();
        try (OutputStream out = Files.newOutputStream(file); NBTOutputStream nbt = NbtUtils.createWriterLE(out)) {
            nbt.writeTag(root);
        }
    }
}
