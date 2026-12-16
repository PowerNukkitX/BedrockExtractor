package org.powernukkitx.bedrockextractor.verification;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemGroup;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsProcess;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsProperties;
import org.powernukkitx.bedrockextractor.extractor.source.network.HeadlessClient;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/**
 * Boots a local BDS instance, captures its live registries and checks them against a generated output directory.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class LiveVerifier {
    private static final String LIVE_CREATIVE_BLOCKS = "live-creative-blocks";
    private static final String LIVE_ITEMS = "live-items";
    private static final Duration START_TIMEOUT = Duration.ofMinutes(2);
    private static final Duration JOIN_TIMEOUT = Duration.ofMinutes(1);

    private LiveVerifier() {
    }

    public static List<CheckResult> run(Path serverDir, Path out) throws IOException, InterruptedException {
        Objects.requireNonNull(serverDir, "serverDir");
        Objects.requireNonNull(out, "out");

        int[] ports = freePorts();
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("online-mode", "false");
        properties.put("allow-list", "false");
        // newer servers default to zstd, which the protocol library can't decompress
        properties.put("compression-algorithm", "zlib");
        properties.put("server-port", Integer.toString(ports[0]));
        properties.put("server-portv6", Integer.toString(ports[1]));
        BdsProperties.apply(serverDir.resolve("server.properties"), properties);

        PacketCapture capture;
        try (BdsProcess server = BdsProcess.start(serverDir, List.of())) {
            server.awaitLine(line -> line.contains("Server started."), START_TIMEOUT);
            capture = HeadlessClient.join(new InetSocketAddress("127.0.0.1", ports[0]), JOIN_TIMEOUT);
        } catch (TimeoutException e) {
            throw new IOException("Timed out while running BDS", e);
        }

        return verify(capture, out);
    }

    static List<CheckResult> verify(PacketCapture capture, Path out) {
        return List.of(
                liveCreativeBlocks(capture, out),
                liveItems(capture, out)
        );
    }

    private static CheckResult liveCreativeBlocks(PacketCapture capture, Path out) {
        CreativeContentPacket creative;
        try {
            creative = capture.creativeContent();
        } catch (IllegalStateException e) {
            return CheckResult.fail(LIVE_CREATIVE_BLOCKS, e.getMessage());
        }
        Set<Integer> networkIds;
        try {
            networkIds = readPaletteNetworkIds(out.resolve(DataFiles.BLOCK_PALETTE));
        } catch (IOException e) {
            return CheckResult.fail(LIVE_CREATIVE_BLOCKS, e.getMessage());
        }

        Set<String> missing = new LinkedHashSet<>();
        if (creative.getGroups() != null) {
            for (CreativeItemGroup group : creative.getGroups()) {
                if (group != null) {
                    checkCreativeBlock(group.getIcon(), networkIds, missing);
                }
            }
        }
        if (creative.getContents() != null) {
            for (CreativeItemData data : creative.getContents()) {
                if (data != null) {
                    checkCreativeBlock(data.getItem(), networkIds, missing);
                }
            }
        }
        return missing.isEmpty()
                ? CheckResult.pass(LIVE_CREATIVE_BLOCKS)
                : CheckResult.fail(LIVE_CREATIVE_BLOCKS, DataFiles.formatOffending(missing, "unknown block runtime ids"));
    }

    private static void checkCreativeBlock(ItemData item, Set<Integer> networkIds, Set<String> missing) {
        if (item == null || item.getBlockDefinition() == null) {
            return;
        }
        int runtimeId = item.getBlockDefinition().getRuntimeId();
        if (runtimeId != 0 && !networkIds.contains(runtimeId)) {
            missing.add(Integer.toString(runtimeId));
        }
    }

    private static CheckResult liveItems(PacketCapture capture, Path out) {
        ItemComponentPacket registry;
        try {
            registry = capture.itemRegistry();
        } catch (IllegalStateException e) {
            return CheckResult.fail(LIVE_ITEMS, e.getMessage());
        }
        Set<String> outputNames;
        try {
            outputNames = readItemNames(out.resolve(DataFiles.ITEM_PALETTE));
        } catch (IOException e) {
            return CheckResult.fail(LIVE_ITEMS, e.getMessage());
        }

        Set<String> liveNames = new LinkedHashSet<>();
        if (registry.getItems() != null) {
            for (ItemDefinition item : registry.getItems()) {
                if (item != null && item.getIdentifier() != null) {
                    liveNames.add(item.getIdentifier());
                }
            }
        }
        if (liveNames.equals(outputNames)) {
            return CheckResult.pass(LIVE_ITEMS);
        }

        List<String> mismatches = new ArrayList<>();
        for (String name : liveNames) {
            if (!outputNames.contains(name)) {
                mismatches.add(name + " (live only)");
            }
        }
        for (String name : outputNames) {
            if (!liveNames.contains(name)) {
                mismatches.add(name + " (output only)");
            }
        }
        return CheckResult.fail(LIVE_ITEMS, DataFiles.formatOffending(mismatches, "mismatched items"));
    }

    private static Set<Integer> readPaletteNetworkIds(Path file) throws IOException {
        List<NbtMap> entries = DataFiles.readBlockPaletteEntries(file);
        Set<Integer> ids = new HashSet<>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            Object raw = entries.get(i).get("network_id");
            if (!(raw instanceof Integer id)) {
                throw new IOException("Missing network_id at index " + i + " in " + file);
            }
            ids.add(id);
        }
        return ids;
    }

    private static Set<String> readItemNames(Path file) throws IOException {
        JsonObject root = DataFiles.readJsonObject(file);
        JsonArray items = DataFiles.requireArray(root, "items", file.toString());
        Set<String> names = new LinkedHashSet<>();
        for (int i = 0; i < items.size(); i++) {
            JsonElement elem = items.get(i);
            if (!(elem instanceof JsonObject entry)) {
                throw new IOException("Expected item object at index " + i + " in " + file);
            }
            names.add(DataFiles.requireString(entry.get("name"), "items[" + i + "].name"));
        }
        return names;
    }

    private static int[] freePorts() throws IOException {
        int ipv4 = freePort(-1);
        int ipv6 = freePort(ipv4);
        return new int[]{ipv4, ipv6};
    }

    // NetherNet signals over TCP and RakNet runs over UDP, so the port has to be free on both
    private static int freePort(int exclude) throws IOException {
        for (int attempt = 0; attempt < 50; attempt++) {
            try (ServerSocket tcp = new ServerSocket(0)) {
                int port = tcp.getLocalPort();
                if (port == exclude) {
                    continue;
                }
                try (DatagramSocket udp = new DatagramSocket(port)) {
                    return port;
                } catch (IOException ignored) {
                    // taken on UDP, try another one
                }
            }
        }
        throw new IOException("No port free on both TCP and UDP");
    }
}
