package org.powernukkitx.bedrockextractor.extractor.source.script;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Local loopback HTTP endpoint receiving the script dump or an error report.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class DumpEndpoint implements AutoCloseable {
    private static final String DUMP_PATH = "/dump";
    private static final String ERROR_PATH = "/error";

    private final HttpServer server;
    private final Object lock = new Object();
    private ScriptDump dump;
    private String failure;
    private boolean closed;

    private DumpEndpoint(HttpServer server) {
        this.server = server;
    }

    public static DumpEndpoint start(int port) throws IOException {
        InetAddress loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        HttpServer server = HttpServer.create(new InetSocketAddress(loopback, port), 0);
        DumpEndpoint endpoint = new DumpEndpoint(server);
        server.createContext("/", endpoint::handle);
        server.start();
        return endpoint;
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public String dumpUrl() {
        return "http://127.0.0.1:" + port() + DUMP_PATH;
    }

    public String errorUrl() {
        return "http://127.0.0.1:" + port() + ERROR_PATH;
    }

    public ScriptDump await(Duration timeout) throws TimeoutException, InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        synchronized (lock) {
            while (true) {
                if (dump != null) {
                    return dump;
                }
                if (failure != null) {
                    throw new IllegalStateException(failure);
                }
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new TimeoutException("No script dump received within " + timeout);
                }
                TimeUnit.NANOSECONDS.timedWait(lock, remaining);
            }
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            boolean isDump = DUMP_PATH.equals(path);
            boolean isError = ERROR_PATH.equals(path);
            if (!isDump && !isError) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            if (!"POST".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            int status = isDump ? acceptDump(body) : acceptError(body);
            exchange.sendResponseHeaders(status, -1);
        }
    }

    private int acceptDump(String body) {
        synchronized (lock) {
            if (dump != null) {
                return 409;
            }
        }
        ScriptDump parsed;
        try {
            parsed = ScriptDump.fromJson(body);
        } catch (IllegalStateException e) {
            synchronized (lock) {
                if (dump != null) {
                    return 409;
                }
                failure = e.getMessage() != null ? e.getMessage() : "Invalid script dump";
                lock.notifyAll();
            }
            return 400;
        }
        synchronized (lock) {
            if (dump != null) {
                return 409;
            }
            dump = parsed;
            lock.notifyAll();
            return 200;
        }
    }

    private int acceptError(String body) {
        synchronized (lock) {
            if (dump == null) {
                failure = body.isBlank() ? "Script reported an error" : body;
                lock.notifyAll();
            }
        }
        return 200;
    }
}
