package org.powernukkitx.bedrockextractor.extractor.source.docs.model;

import java.util.List;

/**
 * A block as the documentation module describes it.
 * Property values are the global ones, the script API narrows them per block.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record DocBlock(String id, List<DocProperty> properties) {
    public DocBlock {
        properties = List.copyOf(properties);
    }
}
