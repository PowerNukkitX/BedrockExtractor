package org.powernukkitx.bedrockextractor.extractor.source.network;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodecHelper;
import org.cloudburstmc.protocol.bedrock.data.EncodingSettings;
import org.cloudburstmc.protocol.bedrock.data.definitions.BlockDefinition;
import org.cloudburstmc.protocol.bedrock.data.definitions.ItemDefinition;
import org.cloudburstmc.protocol.bedrock.packet.AvailableCommandsPacket;
import org.cloudburstmc.protocol.bedrock.packet.AvailableEntityIdentifiersPacket;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.BiomeDefinitionListPacket;
import org.cloudburstmc.protocol.bedrock.packet.CraftingDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.CreativeContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.JigsawStructureDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.cloudburstmc.protocol.bedrock.packet.TrimDataPacket;
import org.cloudburstmc.protocol.bedrock.packet.VoxelShapesPacket;
import org.cloudburstmc.protocol.common.DefinitionRegistry;
import org.cloudburstmc.protocol.common.SimpleDefinitionRegistry;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The registry packets received during a single login.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class PacketCapture {
    private static final List<Class<? extends BedrockPacket>> TYPES = List.of(
            StartGamePacket.class,
            ItemComponentPacket.class,
            CreativeContentPacket.class,
            CraftingDataPacket.class,
            BiomeDefinitionListPacket.class,
            AvailableEntityIdentifiersPacket.class,
            TrimDataPacket.class,
            VoxelShapesPacket.class,
            JigsawStructureDataPacket.class,
            AvailableCommandsPacket.class);

    private final int protocolVersion;
    private final Map<Class<? extends BedrockPacket>, Entry> packets;

    private PacketCapture(Builder builder) {
        protocolVersion = builder.protocolVersion;
        packets = Map.copyOf(builder.packets);
    }

    public static Builder builder(int protocolVersion) {
        return new Builder(protocolVersion);
    }

    public int protocolVersion() {
        return protocolVersion;
    }

    public StartGamePacket startGame() {
        return require(StartGamePacket.class);
    }

    public ItemComponentPacket itemRegistry() {
        return require(ItemComponentPacket.class);
    }

    public CreativeContentPacket creativeContent() {
        return require(CreativeContentPacket.class);
    }

    public CraftingDataPacket craftingData() {
        return require(CraftingDataPacket.class);
    }

    public BiomeDefinitionListPacket biomeDefinitions() {
        return require(BiomeDefinitionListPacket.class);
    }

    public AvailableEntityIdentifiersPacket entityIdentifiers() {
        return require(AvailableEntityIdentifiersPacket.class);
    }

    public TrimDataPacket trimData() {
        return require(TrimDataPacket.class);
    }

    public VoxelShapesPacket voxelShapes() {
        return require(VoxelShapesPacket.class);
    }

    public JigsawStructureDataPacket jigsawStructureData() {
        return require(JigsawStructureDataPacket.class);
    }

    public AvailableCommandsPacket availableCommands() {
        return require(AvailableCommandsPacket.class);
    }

    private <T extends BedrockPacket> T require(Class<T> type) {
        Entry entry = packets.get(type);
        if (entry == null) {
            throw new IllegalStateException("Missing " + type.getSimpleName());
        }
        return type.cast(entry.packet());
    }

    public byte[] toFixture() {
        BedrockCodec codec = ProtocolCodecs.forVersion(protocolVersion);
        BedrockCodecHelper helper = codec.createHelper();
        helper.setEncodingSettings(EncodingSettings.CLIENT);
        ByteBuf buffer = Unpooled.buffer();
        try {
            buffer.writeInt(protocolVersion);
            buffer.writeInt(packets.size());
            for (Class<? extends BedrockPacket> type : TYPES) {
                Entry entry = packets.get(type);
                if (entry == null) {
                    continue;
                }
                if (entry.packet() instanceof ItemComponentPacket items) {
                    registerDefinitions(helper, items);
                }
                buffer.writeInt(codec.getPacketDefinition(type).getId());
                if (entry.payload() != null) {
                    buffer.writeInt(entry.payload().length);
                    buffer.writeBytes(entry.payload());
                    continue;
                }
                int offset = buffer.writerIndex();
                buffer.writeInt(0);
                codec.tryEncode(helper, buffer, entry.packet());
                buffer.setInt(offset, buffer.writerIndex() - offset - Integer.BYTES);
            }
            return ByteBufUtil.getBytes(buffer);
        } finally {
            buffer.release();
        }
    }

    public static PacketCapture fromFixture(byte[] data) {
        ByteBuf buffer = Unpooled.wrappedBuffer(data);
        try {
            int version = buffer.readInt();
            BedrockCodec codec = ProtocolCodecs.forVersion(version);
            BedrockCodecHelper helper = codec.createHelper();
            helper.setEncodingSettings(EncodingSettings.CLIENT);
            Builder builder = builder(version);
            int count = buffer.readInt();
            if (count < 0 || count > TYPES.size()) {
                throw new IllegalStateException("Invalid packet count " + count);
            }
            for (int i = 0; i < count; i++) {
                int id = buffer.readInt();
                ByteBuf payload = buffer.readSlice(buffer.readInt());
                if (codec.getPacketDefinition(id) == null) {
                    throw new IllegalStateException("Unknown packet id " + id);
                }
                BedrockPacket packet = codec.tryDecode(helper, payload.duplicate(), id);
                if (packet instanceof ItemComponentPacket items) {
                    registerDefinitions(helper, items);
                }
                builder.accept(packet, payload);
            }
            if (buffer.isReadable() || builder.packets.size() != count) {
                throw new IllegalStateException("Invalid capture fixture");
            }
            return new PacketCapture(builder);
        } catch (IndexOutOfBoundsException e) {
            throw new IllegalStateException("Invalid capture fixture", e);
        } finally {
            buffer.release();
        }
    }

    static void registerDefinitions(BedrockCodecHelper helper, ItemComponentPacket items) {
        helper.setItemDefinitions(SimpleDefinitionRegistry.<ItemDefinition>builder().addAll(items.getItems()).build());
        // Vanilla block states are local to the client. Keep their wire ids intact.
        helper.setBlockDefinitions(new DefinitionRegistry<>() {
            @Override
            public BlockDefinition getDefinition(int runtimeId) {
                return () -> runtimeId;
            }

            @Override
            public boolean isRegistered(BlockDefinition definition) {
                return definition != null;
            }
        });
    }

    /**
     * Keeps the original payload because decoded command tables cannot always be encoded again.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private record Entry(BedrockPacket packet, byte[] payload) {
    }

    /**
     * Collects the latest packet of each required type.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    public static final class Builder {
        private final int protocolVersion;
        private final Map<Class<? extends BedrockPacket>, Entry> packets = new ConcurrentHashMap<>();

        private Builder(int protocolVersion) {
            this.protocolVersion = protocolVersion;
        }

        public Builder accept(BedrockPacket packet) {
            return accept(packet, null);
        }

        Builder accept(BedrockPacket packet, ByteBuf payload) {
            if (TYPES.contains(packet.getClass())) {
                packets.put(packet.getClass(), new Entry(packet, payload == null ? null : ByteBufUtil.getBytes(payload)));
            }
            return this;
        }

        public List<String> missing() {
            return TYPES.stream().filter(type -> !packets.containsKey(type)).map(Class::getSimpleName).toList();
        }

        public boolean complete() {
            return packets.size() == TYPES.size();
        }

        public PacketCapture build() {
            if (!complete()) {
                throw new IllegalStateException("Missing packets " + missing());
            }
            return new PacketCapture(this);
        }
    }
}
