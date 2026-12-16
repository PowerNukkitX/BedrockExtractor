package org.powernukkitx.bedrockextractor.extractor.source.network;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Probes the server for RakNet and HTTP signaling.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class TransportSelector {
    private static final byte[] MAGIC = HexFormat.of().parseHex("00ffff00fefefefefdfdfdfd12345678");

    private TransportSelector() {
    }

    public static Transport select(InetSocketAddress server, Duration timeout) throws IOException {
        return probe(server, timeout).transport();
    }

    static Probe probe(InetSocketAddress server, Duration timeout) throws IOException {
        long deadline = System.nanoTime() + timeout.toNanos();
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(server);
            byte[] ping = ByteBuffer.allocate(33).put((byte) 1).putLong(System.currentTimeMillis())
                    .put(MAGIC).putLong(ThreadLocalRandom.current().nextLong()).array();
            socket.send(new DatagramPacket(ping, ping.length));
            socket.setSoTimeout(millis(timeout.dividedBy(2)));
            DatagramPacket pong = new DatagramPacket(new byte[2048], 2048);
            socket.receive(pong);
            if (pong.getLength() > 0 && pong.getData()[0] == 0x1c) {
                return new Probe(Transport.RAKNET, protocol(pong));
            }
        } catch (IOException ignored) {
            // HTTP signaling servers may reject UDP outright.
        }

        HttpURLConnection http;
        try {
            URI uri = new URI("http", null, server.getHostString(), server.getPort(), "/", null, null);
            http = (HttpURLConnection) uri.toURL().openConnection(Proxy.NO_PROXY);
        } catch (URISyntaxException e) {
            throw new IOException("Invalid server address " + server, e);
        }
        try {
            http.setInstanceFollowRedirects(false);
            http.setConnectTimeout(millis(Duration.ofNanos(deadline - System.nanoTime())));
            http.setReadTimeout(millis(Duration.ofNanos(deadline - System.nanoTime())));
            if (http.getResponseCode() < 0) {
                throw new IOException("Invalid HTTP response");
            }
            return new Probe(Transport.NETHERNET, null);
        } catch (IOException e) {
            throw new IOException("No Bedrock transport answered at " + server, e);
        } finally {
            http.disconnect();
        }
    }

    private static int millis(Duration timeout) {
        return (int) Math.clamp(timeout.toMillis(), 1, Integer.MAX_VALUE);
    }

    private static Integer protocol(DatagramPacket pong) {
        if (pong.getLength() <= 35) {
            return null;
        }
        String[] fields = new String(pong.getData(), 35, pong.getLength() - 35, StandardCharsets.UTF_8).split(";", 4);
        if (fields.length > 2) {
            try {
                return Integer.valueOf(fields[2]);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    /**
     * The detected transport and optional advertised protocol.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    record Probe(Transport transport, Integer protocol) {
    }
}
