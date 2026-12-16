package org.powernukkitx.bedrockextractor.extractor.check;

import org.cloudburstmc.protocol.bedrock.data.BlockPropertyData;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemData;
import org.cloudburstmc.protocol.bedrock.data.inventory.CreativeItemGroup;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.block.BlockState;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Verifies consistency across documentation, script dump, network capture and block palette inputs.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class CrossSourceChecks {
    private static final String DOCS_BLOCKS_IN_SCRIPT = "docs-blocks-in-script";
    private static final String STARTGAME_BLOCKS_IN_PALETTE = "startgame-blocks-in-palette";
    private static final String CREATIVE_BLOCKS_IN_PALETTE = "creative-blocks-in-palette";
    private static final String DOCS_ITEMS_IN_REGISTRY = "docs-items-in-registry";
    private static final String BIOMES_DOCS_MATCH_PACKET = "biomes-docs-match-packet";
    private static final int MAX_OFFENDING = 10;

    private CrossSourceChecks() {
    }

    public static List<CheckResult> run(GeneratorContext context) {
        Objects.requireNonNull(context, "context");
        return List.of(
                docsBlocksInScript(context),
                startGameBlocksInPalette(context),
                creativeBlocksInPalette(context),
                docsItemsInRegistry(context),
                biomesDocsMatchPacket(context)
        );
    }

    private static CheckResult docsBlocksInScript(GeneratorContext context) {
        if (context.script() == null) {
            return CheckResult.fail(DOCS_BLOCKS_IN_SCRIPT, "Missing script dump");
        }
        Map<String, Map<String, List<Object>>> scriptBlocks = context.script().blockStateValues();
        Set<String> missing = new LinkedHashSet<>();
        for (DocBlock block : context.docBlocks()) {
            if (!scriptBlocks.containsKey(block.id())) {
                missing.add(block.id());
            }
        }
        return missing.isEmpty()
                ? CheckResult.pass(DOCS_BLOCKS_IN_SCRIPT)
                : CheckResult.fail(DOCS_BLOCKS_IN_SCRIPT, formatOffending(missing, "missing from script"));
    }

    private static CheckResult startGameBlocksInPalette(GeneratorContext context) {
        BlockPalette palette = context.palette();
        if (palette == null) {
            return CheckResult.fail(STARTGAME_BLOCKS_IN_PALETTE, "Missing block palette");
        }
        StartGamePacket startGame = packet(context, PacketCapture::startGame);
        if (startGame == null) {
            return CheckResult.fail(STARTGAME_BLOCKS_IN_PALETTE, "Missing StartGamePacket");
        }
        List<BlockPropertyData> properties = startGame.getBlockProperties();
        if (properties == null || properties.isEmpty()) {
            return CheckResult.pass(STARTGAME_BLOCKS_IN_PALETTE);
        }
        Set<String> paletteNames = new HashSet<>();
        for (BlockState state : palette.states()) {
            paletteNames.add(state.name());
        }
        Set<String> missing = new LinkedHashSet<>();
        for (BlockPropertyData block : properties) {
            String name = block.getName();
            if (!paletteNames.contains(name)) {
                missing.add(name);
            }
        }
        return missing.isEmpty()
                ? CheckResult.pass(STARTGAME_BLOCKS_IN_PALETTE)
                : CheckResult.fail(STARTGAME_BLOCKS_IN_PALETTE, formatOffending(missing, "missing from palette"));
    }

    private static CheckResult creativeBlocksInPalette(GeneratorContext context) {
        BlockPalette palette = context.palette();
        if (palette == null) {
            return CheckResult.fail(CREATIVE_BLOCKS_IN_PALETTE, "Missing block palette");
        }
        CreativeContentPacket creative = packet(context, PacketCapture::creativeContent);
        if (creative == null) {
            return CheckResult.fail(CREATIVE_BLOCKS_IN_PALETTE, "Missing CreativeContentPacket");
        }
        Set<String> missing = new LinkedHashSet<>();
        if (creative.getGroups() != null) {
            for (CreativeItemGroup group : creative.getGroups()) {
                if (group != null) {
                    checkCreativeBlock(palette, group.getIcon(), missing);
                }
            }
        }
        if (creative.getContents() != null) {
            for (CreativeItemData data : creative.getContents()) {
                if (data != null) {
                    checkCreativeBlock(palette, data.getItem(), missing);
                }
            }
        }
        return missing.isEmpty()
                ? CheckResult.pass(CREATIVE_BLOCKS_IN_PALETTE)
                : CheckResult.fail(CREATIVE_BLOCKS_IN_PALETTE, formatOffending(missing, "unresolved block runtime ids"));
    }

    private static void checkCreativeBlock(BlockPalette palette, ItemData item, Set<String> missing) {
        if (item == null || item.getBlockDefinition() == null) {
            return;
        }
        int runtimeId = item.getBlockDefinition().getRuntimeId();
        if (runtimeId != 0 && palette.byHash(runtimeId) == null) {
            missing.add(Integer.toString(runtimeId));
        }
    }

    private static CheckResult docsItemsInRegistry(GeneratorContext context) {
        ItemComponentPacket registry = packet(context, PacketCapture::itemRegistry);
        if (registry == null) {
            return CheckResult.fail(DOCS_ITEMS_IN_REGISTRY, "Missing ItemComponentPacket");
        }
        Set<String> registryIds = new HashSet<>();
        if (registry.getItems() != null) {
            for (ItemDefinition item : registry.getItems()) {
                if (item != null && item.getIdentifier() != null) {
                    registryIds.add(item.getIdentifier());
                }
            }
        }
        Set<String> missing = new LinkedHashSet<>();
        for (String itemId : context.docItems()) {
            if (!registryIds.contains(itemId)) {
                missing.add(itemId);
            }
        }
        return missing.isEmpty()
                ? CheckResult.pass(DOCS_ITEMS_IN_REGISTRY)
                : CheckResult.fail(DOCS_ITEMS_IN_REGISTRY, formatOffending(missing, "missing from item registry"));
    }

    private static CheckResult biomesDocsMatchPacket(GeneratorContext context) {
        BiomeDefinitionListPacket packet = packet(context, PacketCapture::biomeDefinitions);
        if (packet == null) {
            return CheckResult.fail(BIOMES_DOCS_MATCH_PACKET, "Missing BiomeDefinitionListPacket");
        }
        Set<String> packetBiomes;
        if (packet.getBiomes() != null && packet.getBiomes().getDefinitions() != null) {
            packetBiomes = packet.getBiomes().getDefinitions().keySet();
        } else if (packet.getDefinitions() != null) {
            packetBiomes = packet.getDefinitions().keySet();
        } else {
            return CheckResult.fail(BIOMES_DOCS_MATCH_PACKET, "Missing BiomeDefinitionListPacket data");
        }

        Set<String> docBiomes = new LinkedHashSet<>();
        for (DocBiome biome : context.docBiomes()) {
            docBiomes.add(biome.id());
        }
        if (docBiomes.equals(packetBiomes)) {
            return CheckResult.pass(BIOMES_DOCS_MATCH_PACKET);
        }

        List<String> mismatches = new ArrayList<>();
        for (String id : docBiomes) {
            if (!packetBiomes.contains(id)) {
                mismatches.add(id + " (docs only)");
            }
        }
        for (String id : packetBiomes) {
            if (!docBiomes.contains(id)) {
                mismatches.add(id + " (packet only)");
            }
        }
        return CheckResult.fail(BIOMES_DOCS_MATCH_PACKET, formatOffending(mismatches, "mismatched biomes"));
    }

    private static <T> T packet(GeneratorContext context, Function<PacketCapture, T> getter) {
        if (context.capture() == null) {
            return null;
        }
        try {
            return getter.apply(context.capture());
        } catch (IllegalStateException e) {
            return null;
        }
    }

    private static String formatOffending(Collection<String> offending, String reason) {
        int total = offending.size();
        List<String> shown = offending.stream().limit(MAX_OFFENDING).toList();
        String values = String.join(", ", shown);
        if (total > MAX_OFFENDING) {
            return total + " " + reason + " (showing " + MAX_OFFENDING + "): " + values;
        }
        return total + " " + reason + ": " + values;
    }
}
