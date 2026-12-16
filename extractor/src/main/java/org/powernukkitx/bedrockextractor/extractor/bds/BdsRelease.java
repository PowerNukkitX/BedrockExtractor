package org.powernukkitx.bedrockextractor.extractor.bds;

import java.net.URI;

/**
 * A downloadable BDS build.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record BdsRelease(String version, URI url) {
}
