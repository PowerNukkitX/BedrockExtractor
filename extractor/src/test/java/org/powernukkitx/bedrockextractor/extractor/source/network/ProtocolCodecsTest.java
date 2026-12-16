package org.powernukkitx.bedrockextractor.extractor.source.network;

import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies protocol codec lookup for supported, newer, gap, and older versions.
 *
 * @author xRookieFight
 * @since 17/12/26
 */
class ProtocolCodecsTest {

    @Test
    void returnsSameInstanceForEverySupportedCodec() {
        for (BedrockCodec expected : ProtocolCodecs.SUPPORTED) {
            assertSame(expected, ProtocolCodecs.forVersion(expected.getProtocolVersion()));
        }
    }

    @Test
    void rebuildsNewestCodecForNewerProtocolVersion() {
        BedrockCodec newest = ProtocolCodecs.SUPPORTED.getFirst();
        int originalNewestVersion = newest.getProtocolVersion();

        BedrockCodec codec = ProtocolCodecs.forVersion(2272);

        assertNotSame(newest, codec);
        assertEquals(2272, codec.getProtocolVersion());
        assertEquals(originalNewestVersion, newest.getProtocolVersion());
        assertNotEquals(2272, newest.getProtocolVersion());
        assertEquals(newest.getMinecraftVersion(), codec.getMinecraftVersion());

        assertNotNull(codec.getPacketDefinition(StartGamePacket.class));
        assertNotNull(codec.getPacketDefinition(CraftingDataPacket.class));
        assertNotNull(codec.getPacketDefinition(ItemComponentPacket.class));
        assertEquals(newest.getPacketDefinition(StartGamePacket.class).getId(),
                codec.getPacketDefinition(StartGamePacket.class).getId());
        assertEquals(newest.getPacketDefinition(CraftingDataPacket.class).getId(),
                codec.getPacketDefinition(CraftingDataPacket.class).getId());
        assertEquals(newest.getPacketDefinition(ItemComponentPacket.class).getId(),
                codec.getPacketDefinition(ItemComponentPacket.class).getId());
    }

    @Test
    void throwsForGapBetweenKnownCodecs() {
        int gapsTested = 0;
        for (int i = 0; i < ProtocolCodecs.SUPPORTED.size() - 1; i++) {
            int upper = ProtocolCodecs.SUPPORTED.get(i).getProtocolVersion();
            int lower = ProtocolCodecs.SUPPORTED.get(i + 1).getProtocolVersion();
            if (upper - lower > 1) {
                int justAboveLower = lower + 1;
                IllegalStateException lowerError = assertThrows(IllegalStateException.class,
                        () -> ProtocolCodecs.forVersion(justAboveLower));
                assertNotNull(lowerError.getMessage());
                assertTrue(lowerError.getMessage().contains(Integer.toString(justAboveLower)));

                int justBelowUpper = upper - 1;
                if (justBelowUpper != justAboveLower) {
                    IllegalStateException upperError = assertThrows(IllegalStateException.class,
                            () -> ProtocolCodecs.forVersion(justBelowUpper));
                    assertNotNull(upperError.getMessage());
                    assertTrue(upperError.getMessage().contains(Integer.toString(justBelowUpper)));
                }
                gapsTested++;
            }
        }
        assertTrue(gapsTested > 0);
    }

    @Test
    void throwsForVersionBelowOldest() {
        int belowOldest = ProtocolCodecs.SUPPORTED.getLast().getProtocolVersion() - 1;
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> ProtocolCodecs.forVersion(belowOldest));
        assertNotNull(error.getMessage());
        assertTrue(error.getMessage().contains(Integer.toString(belowOldest)));

        assertThrows(IllegalStateException.class, () -> ProtocolCodecs.forVersion(0));
    }
}
