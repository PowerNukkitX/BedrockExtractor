package org.powernukkitx.bedrockextractor.extractor.source.network;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.handler.codec.MessageToMessageCodec;
import org.cloudburstmc.netty.channel.nethernet.NetherNetChannelFactory;
import org.cloudburstmc.netty.channel.nethernet.config.NetherChannelOption;
import org.cloudburstmc.netty.channel.nethernet.signaling.HttpSignalingSettings;
import org.cloudburstmc.netty.channel.nethernet.signaling.NetherNetHTTPClientSignaling;
import org.cloudburstmc.netty.channel.nethernet.signaling.PongData;
import org.cloudburstmc.netty.channel.raknet.RakChannelFactory;
import org.cloudburstmc.netty.channel.raknet.config.RakChannelOption;
import org.cloudburstmc.netty.util.nethernet.OperatorIdentity;
import org.cloudburstmc.protocol.bedrock.codec.BedrockCodec;
import org.cloudburstmc.protocol.bedrock.data.DisconnectFailReason;
import org.cloudburstmc.protocol.bedrock.data.EncodingSettings;
import org.cloudburstmc.protocol.bedrock.data.PacketCompressionAlgorithm;
import org.cloudburstmc.protocol.bedrock.data.auth.AuthType;
import org.cloudburstmc.protocol.bedrock.data.auth.CertificateChainPayload;
import org.cloudburstmc.protocol.bedrock.data.auth.TokenPayload;
import org.cloudburstmc.protocol.bedrock.netty.BedrockBatchWrapper;
import org.cloudburstmc.protocol.bedrock.netty.BedrockPacketWrapper;
import org.cloudburstmc.protocol.bedrock.netty.codec.FrameIdCodec;
import org.cloudburstmc.protocol.bedrock.netty.codec.batch.BedrockBatchDecoder;
import org.cloudburstmc.protocol.bedrock.netty.codec.batch.BedrockBatchEncoder;
import org.cloudburstmc.protocol.bedrock.netty.codec.compression.CompressionCodec;
import org.cloudburstmc.protocol.bedrock.netty.codec.encryption.BedrockEncryptionDecoder;
import org.cloudburstmc.protocol.bedrock.netty.codec.encryption.BedrockEncryptionEncoder;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec_v3;
import org.cloudburstmc.protocol.bedrock.netty.initializer.BedrockChannelInitializer;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientCacheStatusPacket;
import org.cloudburstmc.protocol.bedrock.packet.ClientToServerHandshakePacket;
import org.cloudburstmc.protocol.bedrock.packet.DisconnectPacket;
import org.cloudburstmc.protocol.bedrock.packet.ItemComponentPacket;
import org.cloudburstmc.protocol.bedrock.packet.LoginPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkSettingsPacket;
import org.cloudburstmc.protocol.bedrock.packet.PacketViolationWarningPacket;
import org.cloudburstmc.protocol.bedrock.packet.PlayStatusPacket;
import org.cloudburstmc.protocol.bedrock.packet.RequestChunkRadiusPacket;
import org.cloudburstmc.protocol.bedrock.packet.RequestNetworkSettingsPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackStackPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePacksInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.ServerToClientHandshakePacket;
import org.cloudburstmc.protocol.bedrock.packet.SetLocalPlayerAsInitializedPacket;
import org.cloudburstmc.protocol.bedrock.packet.StartGamePacket;
import org.jose4j.json.JsonUtil;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.lang.JoseException;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.SecretKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Joins a local server until its registry packets arrive.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class HeadlessClient {
    private static final String NAME = "Extractor";
    private static final HttpSignalingSettings HTTP = HttpSignalingSettings.DEFAULT.withScheme(HttpSignalingSettings.Scheme.HTTP);

    private HeadlessClient() {
    }

    public static PacketCapture join(InetSocketAddress server, Duration timeout) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        TransportSelector.Probe probe = TransportSelector.probe(server, Duration.ofMillis(Math.min(1000, timeout.toMillis())));
        Integer protocol = probe.transport() == Transport.RAKNET ? probe.protocol() : netherProtocol(server, deadline);
        EventLoopGroup group = new NioEventLoopGroup(1);
        try {
            List<BedrockCodec> codecs;
            try {
                codecs = protocol == null ? ProtocolCodecs.SUPPORTED : List.of(ProtocolCodecs.forVersion(protocol));
            } catch (IllegalStateException e) {
                codecs = List.of();
            }
            for (BedrockCodec codec : codecs) {
                String address = server.getHostString() + ":" + server.getPort();
                LoginChain login = LoginChain.offline(NAME, codec.getMinecraftVersion(), address);
                Connection connection = new Connection(codec, login, probe.transport());
                Bootstrap bootstrap = new Bootstrap().group(group);
                if (probe.transport() == Transport.RAKNET) {
                    bootstrap.channelFactory(RakChannelFactory.client(NioDatagramChannel.class))
                            .option(RakChannelOption.RAK_PROTOCOL_VERSION, codec.getRaknetProtocolVersion());
                } else {
                    bootstrap.channelFactory(NetherNetChannelFactory.client(() -> new NetherNetHTTPClientSignaling(HTTP)))
                            .option(NetherChannelOption.NETHER_CLIENT_IDENTITY,
                                    OperatorIdentity.fromToken(login.keyPair(), login.multiplayerToken(), "localhost"))
                            .option(NetherChannelOption.NETHER_CLIENT_HANDSHAKE_TIMEOUT_MS, 10_000);
                }
                bootstrap.handler(new ChannelInitializer<>() {
                    @Override
                    protected void initChannel(Channel channel) {
                        connection.initialize(channel);
                    }
                });
                PacketCapture capture = connection.connect(bootstrap, server, deadline);
                if (capture != null) {
                    return capture;
                }
            }
            throw new IOException("No matching Bedrock codec for " + server + (protocol == null ? "" : " protocol " + protocol));
        } finally {
            group.shutdownGracefully(0, 1, TimeUnit.SECONDS);
        }
    }

    private static Integer netherProtocol(InetSocketAddress server, long deadline) throws IOException, InterruptedException {
        try {
            PongData status = NetherNetHTTPClientSignaling.probe(server, HTTP)
                    .get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS).motd();
            return status == null ? null : status.protocol();
        } catch (ExecutionException e) {
            throw new IOException("Could not read NetherNet status at " + server, e.getCause());
        } catch (TimeoutException e) {
            throw new IOException("Timed out probing " + server + ", missing " + PacketCapture.builder(0).missing(), e);
        }
    }

    /**
     * A single login attempt with one protocol version.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private static final class Connection extends SimpleChannelInboundHandler<BedrockPacketWrapper> {
        private final BedrockPacketCodec_v3 packets = new BedrockPacketCodec_v3();
        private final CompletableFuture<PacketCapture> result = new CompletableFuture<>();
        private final PacketCapture.Builder capture;
        private final LoginChain login;
        private final BedrockCodec codec;
        private final Transport transport;
        private long runtimeId;

        private Connection(BedrockCodec codec, LoginChain login, Transport transport) {
            this.codec = codec;
            this.login = login;
            this.transport = transport;
            this.capture = PacketCapture.builder(codec.getProtocolVersion());
            packets.setCodec(codec);
            packets.getHelper().setEncodingSettings(EncodingSettings.CLIENT);
        }

        private PacketCapture connect(Bootstrap bootstrap, InetSocketAddress server, long deadline)
                throws IOException, InterruptedException {
            ChannelFuture connect = bootstrap.connect(server);
            try {
                connect.addListener(future -> {
                    if (!future.isSuccess()) {
                        result.completeExceptionally(future.cause());
                    }
                });
                return result.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                throw new IOException("Timed out joining " + server + ", missing " + capture.missing(), e);
            } catch (ExecutionException e) {
                throw new IOException("Could not join " + server + " using protocol " + codec.getProtocolVersion()
                        + ", " + e.getCause(), e.getCause());
            } finally {
                connect.channel().close();
            }
        }

        private void initialize(Channel channel) {
            channel.pipeline()
                    .addLast(FrameIdCodec.NAME, transport == Transport.RAKNET
                            ? new FrameIdCodec(BedrockChannelInitializer.RAKNET_MINECRAFT_ID) : new NetherFrames())
                    .addLast(CompressionCodec.NAME, compression(PacketCompressionAlgorithm.NONE, true))
                    .addLast(new BedrockBatchDecoder(BedrockBatchDecoder.DEFAULT_MAX_SERVER_PACKETS),
                            new BedrockBatchEncoder(), packets, this);
        }

        private CompressionCodec compression(PacketCompressionAlgorithm algorithm, boolean initial) {
            return new CompressionCodec(BedrockChannelInitializer.getCompression(algorithm,
                    codec.getRaknetProtocolVersion(), initial), !initial);
        }

        @Override
        public void channelActive(ChannelHandlerContext context) {
            RequestNetworkSettingsPacket settings = new RequestNetworkSettingsPacket();
            settings.setProtocolVersion(codec.getProtocolVersion());
            send(context, settings);
        }

        @Override
        protected void channelRead0(ChannelHandlerContext context, BedrockPacketWrapper wrapper) throws Exception {
            if (result.isDone()) {
                return;
            }
            BedrockPacket packet = wrapper.getPacket();
            ByteBuf payload = wrapper.getPacketBuffer().slice();
            payload.skipBytes(wrapper.getHeaderLength());
            capture.accept(packet, payload);
            switch (packet) {
                case PacketViolationWarningPacket warning -> throw new IOException("Protocol error " + warning.getContext());
                case NetworkSettingsPacket settings -> {
                    context.pipeline().replace(CompressionCodec.NAME, CompressionCodec.NAME,
                            compression(settings.getCompressionAlgorithm(), false));
                    LoginPacket request = new LoginPacket();
                    request.setProtocolVersion(codec.getProtocolVersion());
                    request.setAuthPayload(codec.getProtocolVersion() < 944
                            ? new CertificateChainPayload(login.certificateChain(), AuthType.SELF_SIGNED)
                            : new TokenPayload(login.multiplayerToken(), AuthType.SELF_SIGNED));
                    request.setClientJwt(login.clientData());
                    send(context, request);
                }
                case ServerToClientHandshakePacket handshake -> {
                    // NetherNet already encrypts the data channel with DTLS.
                    if (transport == Transport.RAKNET) {
                        enableEncryption(context.pipeline(), login.keyPair(), handshake.getJwt());
                    }
                    send(context, new ClientToServerHandshakePacket());
                }
                case ResourcePacksInfoPacket ignored -> respond(context, ResourcePackClientResponsePacket.Status.HAVE_ALL_PACKS);
                case ResourcePackStackPacket ignored -> respond(context, ResourcePackClientResponsePacket.Status.COMPLETED);
                case StartGamePacket start -> {
                    runtimeId = start.getRuntimeEntityId();
                    RequestChunkRadiusPacket radius = new RequestChunkRadiusPacket();
                    radius.setRadius(4);
                    radius.setMaxRadius(4);
                    send(context, radius);
                }
                case ItemComponentPacket items -> PacketCapture.registerDefinitions(packets.getHelper(), items);
                case PlayStatusPacket status -> {
                    switch (status.getStatus()) {
                        case LOGIN_SUCCESS -> send(context, new ClientCacheStatusPacket());
                        case LOGIN_FAILED_SERVER_OLD -> result.complete(null);
                        case PLAYER_SPAWN -> {
                            SetLocalPlayerAsInitializedPacket initialized = new SetLocalPlayerAsInitializedPacket();
                            initialized.setRuntimeEntityId(runtimeId);
                            send(context, initialized);
                        }
                        default -> throw new IOException("Login failed with " + status.getStatus());
                    }
                }
                case DisconnectPacket disconnect -> {
                    if (disconnect.getReason() == DisconnectFailReason.OUTDATED_SERVER) {
                        result.complete(null);
                    } else {
                        throw new IOException("Disconnected with " + disconnect.getReason() + " " + disconnect.getKickMessage());
                    }
                }
                default -> {
                }
            }
            if (capture.complete()) {
                result.complete(capture.build());
            }
        }

        private void respond(ChannelHandlerContext context, ResourcePackClientResponsePacket.Status status) {
            ResourcePackClientResponsePacket response = new ResourcePackClientResponsePacket();
            response.setStatus(status);
            send(context, response);
        }

        private void send(ChannelHandlerContext context, BedrockPacket packet) {
            context.writeAndFlush(BedrockPacketWrapper.create(0, 0, 0, packet, null))
                    .addListener(ChannelFutureListener.FIRE_EXCEPTION_ON_FAILURE);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
            result.completeExceptionally(cause);
        }

        @Override
        public void channelInactive(ChannelHandlerContext context) {
            result.completeExceptionally(new IOException("Server closed connection, missing " + capture.missing()));
        }
    }

    private static void enableEncryption(ChannelPipeline pipeline, KeyPair keyPair, String token)
            throws GeneralSecurityException, JoseException {
        JsonWebSignature jwt = new JsonWebSignature();
        jwt.setCompactSerialization(token);
        Base64.Decoder decoder = Base64.getDecoder();
        byte[] encoded = decoder.decode(jwt.getHeader("x5u"));
        PublicKey serverKey = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(encoded));
        jwt.setKey(serverKey);
        byte[] salt = decoder.decode((String) JsonUtil.parseJson(jwt.getPayload()).get("salt"));

        // The library key helper performs online discovery even for offline logins.
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(keyPair.getPrivate());
        agreement.doPhase(serverKey, true);
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        digest.update(salt);
        SecretKey secret = new SecretKeySpec(digest.digest(agreement.generateSecret()), "AES");
        byte[] iv = new byte[16];
        System.arraycopy(secret.getEncoded(), 0, iv, 0, 12);
        iv[15] = 2;
        Cipher encrypt = Cipher.getInstance("AES/CTR/NoPadding");
        Cipher decrypt = Cipher.getInstance("AES/CTR/NoPadding");
        encrypt.init(Cipher.ENCRYPT_MODE, secret, new IvParameterSpec(iv));
        decrypt.init(Cipher.DECRYPT_MODE, secret, new IvParameterSpec(iv));
        pipeline.addAfter(FrameIdCodec.NAME, BedrockEncryptionEncoder.NAME, new BedrockEncryptionEncoder(secret, encrypt));
        pipeline.addAfter(FrameIdCodec.NAME, BedrockEncryptionDecoder.NAME, new BedrockEncryptionDecoder(secret, decrypt));
    }

    /**
     * NetherNet carries a batch directly on its reliable data channel.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private static final class NetherFrames extends MessageToMessageCodec<ByteBuf, BedrockBatchWrapper> {
        @Override
        protected void encode(ChannelHandlerContext context, BedrockBatchWrapper batch, List<Object> out) {
            out.add(batch.getCompressed().retain());
        }

        @Override
        protected void decode(ChannelHandlerContext context, ByteBuf buffer, List<Object> out) {
            out.add(BedrockBatchWrapper.newInstance(buffer.retain(), null));
        }
    }
}
