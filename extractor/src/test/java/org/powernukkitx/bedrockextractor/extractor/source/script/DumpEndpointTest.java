package org.powernukkitx.bedrockextractor.extractor.source.script;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the local endpoint the dump script posts to.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
@Timeout(30)
class DumpEndpointTest {
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void acceptsOneDumpAndRejectsTheSecond() throws Exception {
        try (DumpEndpoint endpoint = DumpEndpoint.start(0)) {
            assertTrue(endpoint.port() > 0);
            assertEquals("http://127.0.0.1:" + endpoint.port() + "/dump", endpoint.dumpUrl());
            assertEquals("http://127.0.0.1:" + endpoint.port() + "/error", endpoint.errorUrl());

            assertEquals(200, post(endpoint.dumpUrl(), ScriptDumpTest.JSON));
            assertEquals(409, post(endpoint.dumpUrl(), "{\"blocks\":{},\"blockTags\":{},\"itemTags\":{}}"));

            ScriptDump dump = endpoint.await(Duration.ofSeconds(5));
            assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7), dump.blockStateValues().get("minecraft:wheat").get("growth"));
        }
    }

    @Test
    void awaitBlocksUntilThePostArrives() throws Exception {
        try (DumpEndpoint endpoint = DumpEndpoint.start(0)) {
            CompletableFuture<ScriptDump> waiting = CompletableFuture.supplyAsync(() -> {
                try {
                    return endpoint.await(Duration.ofSeconds(10));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
            Thread.sleep(300);
            assertTrue(!waiting.isDone(), "await returned before anything was posted");
            assertEquals(200, post(endpoint.dumpUrl(), ScriptDumpTest.JSON));
            assertEquals(4, waiting.get().blockStateValues().size());
        }
    }

    @Test
    void errorPostFailsAwaitWithTheText() throws Exception {
        try (DumpEndpoint endpoint = DumpEndpoint.start(0)) {
            assertEquals(200, post(endpoint.errorUrl(), "BlockPermutation blew up"));
            IllegalStateException e = assertThrows(IllegalStateException.class, () -> endpoint.await(Duration.ofSeconds(5)));
            assertTrue(e.getMessage().contains("BlockPermutation blew up"), e.getMessage());
        }
    }

    @Test
    void brokenDumpIsRejectedAndReported() throws Exception {
        try (DumpEndpoint endpoint = DumpEndpoint.start(0)) {
            assertEquals(400, post(endpoint.dumpUrl(), "{\"blocks\":{}}"));
            assertThrows(IllegalStateException.class, () -> endpoint.await(Duration.ofSeconds(5)));
        }
    }

    @Test
    void timesOutWhenNothingArrives() throws Exception {
        try (DumpEndpoint endpoint = DumpEndpoint.start(0)) {
            assertThrows(TimeoutException.class, () -> endpoint.await(Duration.ofMillis(300)));
        }
    }

    @Test
    void wrongMethodAndPath() throws Exception {
        try (DumpEndpoint endpoint = DumpEndpoint.start(0)) {
            HttpResponse<String> get = http.send(HttpRequest.newBuilder(URI.create(endpoint.dumpUrl())).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(405, get.statusCode());
            assertEquals(404, post("http://127.0.0.1:" + endpoint.port() + "/other", "{}"));
            assertThrows(TimeoutException.class, () -> endpoint.await(Duration.ofMillis(200)));
        }
    }

    @Test
    void listensOnLoopbackOnlyAndClosesTwice() throws Exception {
        DumpEndpoint endpoint = DumpEndpoint.start(0);
        int port = endpoint.port();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
        }
        endpoint.close();
        endpoint.close();
        assertThrows(IOException.class, () -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
            }
        });
    }

    private int post(String url, String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
