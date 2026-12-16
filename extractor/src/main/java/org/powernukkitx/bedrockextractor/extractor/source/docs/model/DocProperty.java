package org.powernukkitx.bedrockextractor.extractor.source.docs.model;

import java.util.List;

/**
 * A block property with every value the documentation module lists for it.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record DocProperty(String name, PropertyType type, List<Object> values) {
    public DocProperty {
        values = List.copyOf(values);
    }
}
