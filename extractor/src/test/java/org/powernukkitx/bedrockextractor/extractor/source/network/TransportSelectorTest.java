package org.powernukkitx.bedrockextractor.extractor.source.network;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.BindException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks transport detection against local UDP and HTTP fakes.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
@Timeout(20)
class TransportSelectorTest {
    private static final byte[] OFFLINE_MAGIC = {
            0x00, (byte) 0xff, (byte) 0xff, 0x00,
            (byte) 0xfe, (byte) 0xfe, (byte) 0xfe, (byte) 0xfe,
            (byte) 0xfd, (byte) 0xfd, (byte) 0xfd, (byte) 0xfd,
            0x12, 0x34, 0x56, 0x78
    };
    private static final byte ID_UNCONNECTED_PING = 0x01;
    private static final byte ID_UNCONNECTED_PONG = 0x1c;

    @Test
    void selectsRakNetWhenUdpAnswersWithValidPong() throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        CompletableFuture<byte[]> receivedPing = new CompletableFuture<>();
        try (DatagramSocket udp = new DatagramSocket(0, loopback)) {
            udp.setSoTimeout(5_000);
            Thread responder = Thread.ofVirtual().start(() -> {
                try {
                    byte[] buffer = new byte[256];
                    DatagramPacket request = new DatagramPacket(buffer, buffer.length);
                    udp.receive(request);
                    byte[] ping = Arrays.copyOf(request.getData(), request.getLength());
                    receivedPing.complete(ping);

                    byte[] pong = buildPong(Arrays.copyOfRange(ping, 1, 9));
                    udp.send(new DatagramPacket(pong, pong.length, request.getSocketAddress()));
                } catch (IOException e) {
                    receivedPing.completeExceptionally(e);
                }
            });

            InetSocketAddress server = new InetSocketAddress(loopback, udp.getLocalPort());
            Transport selected = TransportSelector.select(server, Duration.ofSeconds(2));
            responder.join(5_000);

            assertEquals(Transport.RAKNET, selected);
            byte[] ping = receivedPing.get(2, TimeUnit.SECONDS);
            assertEquals(33, ping.length);
            assertEquals(ID_UNCONNECTED_PING, ping[0]);
            assertArrayEquals(OFFLINE_MAGIC, Arrays.copyOfRange(ping, 9, 25));
        }
    }

    @Test
    void selectsNetherNetWhenHttpAnswersWithoutUdp() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpAndUdp pair = startHttpAndUdp(200, hits);
        try (DatagramSocket udp = pair.udp()) {
            Thread drainer = drainUdp(udp);
            InetSocketAddress server = new InetSocketAddress(InetAddress.getLoopbackAddress(), pair.port());
            Transport selected = TransportSelector.select(server, Duration.ofMillis(500));

            assertEquals(Transport.NETHERNET, selected);
            assertTrue(hits.get() >= 1);
            udp.close();
            drainer.join(2_000);
        } finally {
            pair.http().stop(0);
        }
    }

    @Test
    void selectsNetherNetOnNonSuccessHttpStatus() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpAndUdp pair = startHttpAndUdp(404, hits);
        try (DatagramSocket udp = pair.udp()) {
            Thread drainer = drainUdp(udp);
            InetSocketAddress server = new InetSocketAddress(InetAddress.getLoopbackAddress(), pair.port());
            Transport selected = TransportSelector.select(server, Duration.ofMillis(500));

            assertEquals(Transport.NETHERNET, selected);
            assertTrue(hits.get() >= 1);
            udp.close();
            drainer.join(2_000);
        } finally {
            pair.http().stop(0);
        }
    }

    @Test
    void ignoresNonPongUdpPacketAndFallsBackToNetherNet() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        HttpAndUdp pair = startHttpAndUdp(200, hits);
        try (DatagramSocket udp = pair.udp()) {
            udp.setSoTimeout(5_000);
            Thread responder = Thread.ofVirtual().start(() -> {
                try {
                    byte[] buffer = new byte[256];
                    DatagramPacket request = new DatagramPacket(buffer, buffer.length);
                    udp.receive(request);
                    byte[] invalid = {0x10, 0x00, 0x01, 0x02};
                    udp.send(new DatagramPacket(invalid, invalid.length, request.getSocketAddress()));
                } catch (IOException ignored) {
                }
            });

            InetSocketAddress server = new InetSocketAddress(InetAddress.getLoopbackAddress(), pair.port());
            Transport selected = TransportSelector.select(server, Duration.ofMillis(500));

            assertEquals(Transport.NETHERNET, selected);
            assertTrue(hits.get() >= 1);
            udp.close();
            responder.join(2_000);
        } finally {
            pair.http().stop(0);
        }
    }

    @Test
    void throwsIOExceptionNamingAddressWithinTimeoutWhenNeitherAnswers() throws Exception {
        SilentPair pair = startSilentPair();
        try (ServerSocket tcp = pair.tcp(); DatagramSocket udp = pair.udp()) {
            Thread udpDrainer = drainUdp(udp);
            Thread tcpAcceptor = Thread.ofVirtual().start(() -> {
                try (Socket ignored = tcp.accept()) {
                    Thread.sleep(5_000);
                } catch (IOException | InterruptedException ignored) {
                }
            });

            int port = pair.port();
            InetSocketAddress server = new InetSocketAddress("127.0.0.1", port);
            Duration timeout = Duration.ofMillis(250);
            long startNanos = System.nanoTime();
            IOException thrown = assertThrows(IOException.class, () -> TransportSelector.select(server, timeout));
            Duration elapsed = Duration.ofNanos(System.nanoTime() - startNanos);

            assertTrue(elapsed.compareTo(Duration.ofSeconds(2)) < 0, "Took too long to fail: " + elapsed);
            assertNotNull(thrown.getMessage());
            assertTrue(thrown.getMessage().contains("127.0.0.1"), "Message omitted host: " + thrown.getMessage());
            assertTrue(thrown.getMessage().contains(Integer.toString(port)), "Message omitted port: " + thrown.getMessage());

            tcp.close();
            udp.close();
            tcpAcceptor.interrupt();
            udpDrainer.join(2_000);
            tcpAcceptor.join(2_000);
        }
    }

    private static byte[] buildPong(byte[] pingTime) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeByte(ID_UNCONNECTED_PONG);
            out.write(pingTime);
            out.writeLong(0x0102030405060708L);
            out.write(OFFLINE_MAGIC);
            byte[] motd = "MCPE;Dedicated Server;2259;1.26.70;0;10;1;Bedrock level;Survival;1;19132;19133;"
                    .getBytes(StandardCharsets.UTF_8);
            out.writeShort(motd.length);
            out.write(motd);
        }
        return raw.toByteArray();
    }

    private static Thread drainUdp(DatagramSocket socket) {
        return Thread.ofVirtual().start(() -> {
            byte[] buffer = new byte[256];
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            while (!socket.isClosed()) {
                try {
                    socket.receive(packet);
                } catch (IOException e) {
                    return;
                }
            }
        });
    }

    private static HttpAndUdp startHttpAndUdp(int status, AtomicInteger hits) throws IOException {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        for (int attempt = 0; attempt < 16; attempt++) {
            HttpServer http = HttpServer.create(new InetSocketAddress(loopback, 0), 0);
            int port = http.getAddress().getPort();
            try {
                DatagramSocket udp = new DatagramSocket(port, loopback);
                http.createContext("/", exchange -> {
                    hits.incrementAndGet();
                    byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(status, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
                http.start();
                return new HttpAndUdp(http, udp, port);
            } catch (BindException e) {
                http.stop(0);
            }
        }
        throw new IOException("Could not allocate a matching loopback TCP and UDP port");
    }

    private static SilentPair startSilentPair() throws IOException {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        for (int attempt = 0; attempt < 16; attempt++) {
            ServerSocket tcp = new ServerSocket(0, 1, loopback);
            int port = tcp.getLocalPort();
            try {
                DatagramSocket udp = new DatagramSocket(port, loopback);
                return new SilentPair(tcp, udp, port);
            } catch (BindException e) {
                tcp.close();
            }
        }
        throw new IOException("Could not allocate a matching loopback TCP and UDP port");
    }

    private record HttpAndUdp(HttpServer http, DatagramSocket udp, int port) {
    }

    private record SilentPair(ServerSocket tcp, DatagramSocket udp, int port) {
    }
}
