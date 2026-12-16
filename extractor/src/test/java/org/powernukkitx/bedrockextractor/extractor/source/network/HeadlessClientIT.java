package org.powernukkitx.bedrockextractor.extractor.source.network;

import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsProcess;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsProperties;

import java.io.IOException;
import java.net.BindException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Joins a live Bedrock dedicated server and checks every captured registry packet.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
@Tag("live")
@Timeout(180)
class HeadlessClientIT {
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    @Test
    void capturesRegistryPacketsFromLiveServer() throws Exception {
        String configuredDir = System.getProperty("bds.dir");
        assertNotNull(configuredDir, "Set -Dbds.dir to an installed server directory");
        assertFalse(configuredDir.isBlank(), "Set -Dbds.dir to an installed server directory");

        Path bdsDir = Path.of(configuredDir);
        assertTrue(Files.isDirectory(bdsDir), "Server directory does not exist: " + bdsDir);
        Path propertiesFile = bdsDir.resolve("server.properties");
        assertTrue(Files.isRegularFile(propertiesFile), "Missing server.properties in: " + bdsDir);

        byte[] originalProperties = Files.readAllBytes(propertiesFile);
        int port = allocateFreePort();
        try {
            Map<String, String> overrides = new LinkedHashMap<>();
            overrides.put("online-mode", "false");
            overrides.put("allow-list", "false");
            overrides.put("compression-algorithm", "zlib");
            overrides.put("server-port", Integer.toString(port));
            BdsProperties.apply(propertiesFile, overrides);

            PacketCapture capture;
            try (BdsProcess server = BdsProcess.start(bdsDir, List.of())) {
                server.awaitLine(line -> line.contains("Server started."), TIMEOUT);
                capture = HeadlessClient.join(new InetSocketAddress("127.0.0.1", port), TIMEOUT);
            }

            assertTrue(capture.protocolVersion() > 0);

            StartGamePacket startGame = capture.startGame();
            assertNotNull(startGame);
            boolean hasBlocks = (startGame.getBlockPalette() != null && !startGame.getBlockPalette().isEmpty())
                    || !startGame.getBlockProperties().isEmpty();
            assertTrue(hasBlocks, "StartGamePacket had neither block palette nor block properties");

            ItemComponentPacket items = capture.itemRegistry();
            assertTrue(items.getItems().size() > 1000,
                    "Expected more than 1000 items, got " + items.getItems().size());

            CreativeContentPacket creative = capture.creativeContent();
            assertFalse(creative.getContents().isEmpty(), "CreativeContentPacket was empty");

            CraftingDataPacket crafting = capture.craftingData();
            int recipeCount = totalRecipes(crafting);
            assertTrue(recipeCount > 1000, "Expected more than 1000 recipes, got " + recipeCount);

            BiomeDefinitionListPacket biomes = capture.biomeDefinitions();
            boolean hasBiomes = (biomes.getDefinitions() != null && !biomes.getDefinitions().isEmpty())
                    || (biomes.getBiomes() != null && !biomes.getBiomes().getDefinitions().isEmpty());
            assertTrue(hasBiomes, "BiomeDefinitionListPacket was empty");
            assertTrue(biomes.getBiomes().getDefinitions().values().stream().anyMatch(data -> data.getChunkGenData() != null),
                    "No biome carried chunk generation data");

            AvailableEntityIdentifiersPacket entities = capture.entityIdentifiers();
            assertNotNull(entities.getIdentifiers());
            assertFalse(entities.getIdentifiers().isEmpty(), "AvailableEntityIdentifiersPacket was empty");

            TrimDataPacket trimData = capture.trimData();
            assertFalse(trimData.getPatterns().isEmpty(), "TrimDataPacket patterns were empty");
            assertFalse(trimData.getMaterials().isEmpty(), "TrimDataPacket materials were empty");

            VoxelShapesPacket voxelShapes = capture.voxelShapes();
            assertNotNull(voxelShapes.getShapes());
            assertFalse(voxelShapes.getShapes().isEmpty(), "VoxelShapesPacket was empty");

            JigsawStructureDataPacket jigsaw = capture.jigsawStructureData();
            assertNotNull(jigsaw.getJigsawStructureDataTag());

            AvailableCommandsPacket commands = capture.availableCommands();
            assertFalse(commands.getCommands().isEmpty(), "AvailableCommandsPacket was empty");

            if (Boolean.getBoolean("live.record")) {
                Path target = resolveFixtureTarget();
                Files.createDirectories(target.getParent());
                Files.write(target, capture.toFixture());
            }
        } finally {
            Files.write(propertiesFile, originalProperties);
        }
    }

    private static int totalRecipes(CraftingDataPacket crafting) {
        return crafting.getCraftingData().size()
                + crafting.getShapedData().size()
                + crafting.getShapelessData().size()
                + crafting.getMultiData().size()
                + crafting.getShapelessUserData().size()
                + crafting.getShapelessChemistryData().size()
                + crafting.getShapedChemistryData().size()
                + crafting.getSmithingTransformData().size()
                + crafting.getSmithingTrimData().size();
    }

    private static Path resolveFixtureTarget() {
        Path base = Files.isDirectory(Path.of("extractor")) ? Path.of("extractor") : Path.of("");
        return base.resolve("src/test/resources/network/capture.bin");
    }

    private static int allocateFreePort() throws IOException {
        for (int attempt = 0; attempt < 16; attempt++) {
            try (ServerSocket tcp = new ServerSocket(0)) {
                int port = tcp.getLocalPort();
                try (DatagramSocket ignored = new DatagramSocket(port)) {
                    return port;
                } catch (BindException ignored) {
                }
            }
        }
        throw new IOException("Could not find a free TCP and UDP port");
    }
}
