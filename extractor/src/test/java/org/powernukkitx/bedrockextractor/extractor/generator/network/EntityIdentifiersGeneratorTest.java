package org.powernukkitx.bedrockextractor.extractor.generator.network;

import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtType;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.junit.jupiter.api.Test;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.assertNbtExact;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWith;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithEmptyFixture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.contextWithNullCapture;
import static org.powernukkitx.bedrockextractor.extractor.generator.network.NbtGeneratorTestSupport.readGzipNbt;

/**
 * Verifies entity identifiers NBT pass through order and missing input failures.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
class EntityIdentifiersGeneratorTest {
    private static final String EXPECTED_PATH = "gamedata/entity_identifiers.nbt";

    @Test
    void pathMatchesSpecification() {
        assertEquals(EXPECTED_PATH, new EntityIdentifiersGenerator().path());
    }

    @Test
    void preservesIdlistOrderAndExactEntryKeys() throws Exception {
        NbtMap identifiers = NbtMap.builder()
                .putList("idlist", NbtType.COMPOUND, List.of(
                        entity("minecraft:", false, "minecraft:player", 257, false),
                        entity("", true, "minecraft:villager_v2", 115, false),
                        entity("", false, "minecraft:villager", 15, true),
                        entity("", false, "minecraft:arrow", 80, true)
                ))
                .build();

        AvailableEntityIdentifiersPacket packet = new AvailableEntityIdentifiersPacket();
        packet.setIdentifiers(identifiers);

        EntityIdentifiersGenerator generator = new EntityIdentifiersGenerator();
        OutputFile output = generator.generate(contextWith(packet));
        assertEquals(EXPECTED_PATH, output.path());

        NbtMap actual = readGzipNbt(output.content());
        assertNbtExact(identifiers, actual);

        List<String> actualIds = actual.getList("idlist", NbtType.COMPOUND).stream()
                .map(entry -> entry.getString("id"))
                .toList();
        assertEquals(List.of(
                "minecraft:player",
                "minecraft:villager_v2",
                "minecraft:villager",
                "minecraft:arrow"
        ), actualIds);
    }

    @Test
    void throwsIOExceptionWhenCapturePacketOrIdentifiersTagIsNull() throws Exception {
        EntityIdentifiersGenerator generator = new EntityIdentifiersGenerator();
        assertThrows(IOException.class, () -> generator.generate(contextWithNullCapture()));

        GeneratorContext missingPacket = contextWithEmptyFixture();
        assertThrows(IOException.class, () -> generator.generate(missingPacket));

        AvailableEntityIdentifiersPacket nullPayload = new AvailableEntityIdentifiersPacket();
        nullPayload.setIdentifiers(null);
        assertThrows(IOException.class, () -> generator.generate(contextWith(nullPayload)));
    }

    private static NbtMap entity(String bid, boolean hasSpawnEgg, String id, int rid, boolean summonable) {
        return NbtMap.builder()
                .putString("bid", bid)
                .putBoolean("hasspawnegg", hasSpawnEgg)
                .putString("id", id)
                .putInt("rid", rid)
                .putBoolean("summonable", summonable)
                .build();
    }
}
