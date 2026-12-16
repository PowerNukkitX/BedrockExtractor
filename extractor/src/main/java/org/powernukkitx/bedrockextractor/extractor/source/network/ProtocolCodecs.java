package org.powernukkitx.bedrockextractor.extractor.source.network;

import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.v924.Bedrock_v924;
import org.cloudburstmc.protocol.bedrock.codec.v944.Bedrock_v944;
import org.cloudburstmc.protocol.bedrock.codec.v975.Bedrock_v975;
import org.cloudburstmc.protocol.bedrock.codec.v1001.Bedrock_v1001;
import org.cloudburstmc.protocol.bedrock.codec.v2168.Bedrock_v2168_hotfix4;
import org.cloudburstmc.protocol.bedrock.codec.v2169.Bedrock_v2169;
import org.cloudburstmc.protocol.bedrock.codec.v2193.Bedrock_v2193;
import org.cloudburstmc.protocol.bedrock.codec.v2225.Bedrock_v2225;
import org.cloudburstmc.protocol.bedrock.codec.v2259.Bedrock_v2259;

import java.util.List;

/**
 * Codecs that include all required packets, starting with the newest.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
final class ProtocolCodecs {
    static final List<BedrockCodec> SUPPORTED = List.of(
            Bedrock_v2259.CODEC, Bedrock_v2225.CODEC, Bedrock_v2193.CODEC,
            Bedrock_v2169.CODEC, Bedrock_v2168_hotfix4.CODEC, Bedrock_v1001.CODEC,
            Bedrock_v975.CODEC, Bedrock_v944.CODEC, Bedrock_v924.CODEC);

    private ProtocolCodecs() {
    }

    /**
     * Returns the codec for a protocol. A newer protocol than any known codec gets the newest older codec
     * relabeled with that protocol, so preview servers work as long as the registry packets keep their layout.
     */
    static BedrockCodec forVersion(int version) {
        for (BedrockCodec codec : SUPPORTED) {
            if (codec.getProtocolVersion() == version) {
                return codec;
            }
            if (codec.getProtocolVersion() < version) {
                return codec == SUPPORTED.getFirst() ? codec.toBuilder().protocolVersion(version).build() : unsupported(version);
            }
        }
        return unsupported(version);
    }

    private static BedrockCodec unsupported(int version) {
        throw new IllegalStateException("Unsupported Bedrock protocol " + version);
    }
}
