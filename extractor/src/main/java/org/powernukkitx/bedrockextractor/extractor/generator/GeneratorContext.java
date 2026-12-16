package org.powernukkitx.bedrockextractor.extractor.generator;

import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.nio.file.Path;
import java.util.List;

/**
 * Shared inputs collected from a single BDS run and passed to every generator.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record GeneratorContext(
        BdsRelease release,
        int protocol,
        Path serverDir,
        List<DocBlock> docBlocks,
        List<DocBiome> docBiomes,
        List<String> docItems,
        ScriptDump script,
        PacketCapture capture,
        BlockPalette palette
) {
    public GeneratorContext {
        docBlocks = docBlocks == null ? List.of() : List.copyOf(docBlocks);
        docBiomes = docBiomes == null ? List.of() : List.copyOf(docBiomes);
        docItems = docItems == null ? List.of() : List.copyOf(docItems);
    }
}
