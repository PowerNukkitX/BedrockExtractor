package org.powernukkitx.bedrockextractor.extractor.generator;

import org.powernukkitx.bedrockextractor.api.output.OutputFile;

/**
 * Produces one output file at a fixed path inside the release tree.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public interface Generator {
    String path();

    OutputFile generate(GeneratorContext context) throws Exception;
}
