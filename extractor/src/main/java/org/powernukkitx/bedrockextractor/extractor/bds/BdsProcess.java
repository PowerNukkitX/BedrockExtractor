package org.powernukkitx.bedrockextractor.extractor.bds;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

/**
 * A running bedrock_server with its output captured line by line.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BdsProcess implements AutoCloseable {
    private static final Duration STOP_GRACE = Duration.ofSeconds(10);

    private final Process process;
    private final List<String> lines = new ArrayList<>();
    private boolean outputClosed;
    private boolean closed;

    private BdsProcess(Process process) {
        this.process = process;
        Thread reader = new Thread(this::readOutput, "bds-output");
        reader.setDaemon(true);
        reader.start();
    }

    public static BdsProcess start(Path serverDir, List<String> args) throws IOException {
        List<String> command = new ArrayList<>();
        command.add(serverDir.resolve("bedrock_server").toAbsolutePath().toString());
        command.addAll(args);
        ProcessBuilder builder = new ProcessBuilder(command)
                .directory(serverDir.toFile())
                .redirectErrorStream(true);
        builder.environment().put("LD_LIBRARY_PATH", serverDir.toAbsolutePath().toString());
        return new BdsProcess(builder.start());
    }

    public String awaitLine(Predicate<String> match, Duration timeout) throws TimeoutException, InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        int scanned = 0;
        synchronized (lines) {
            while (true) {
                for (; scanned < lines.size(); scanned++) {
                    String line = lines.get(scanned);
                    if (match.test(line)) {
                        return line;
                    }
                }
                if (outputClosed) {
                    throw new IllegalStateException("bedrock_server exited before the expected line appeared");
                }
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new TimeoutException("No matching bedrock_server line within " + timeout);
                }
                TimeUnit.NANOSECONDS.timedWait(lines, remaining);
            }
        }
    }

    public void send(String command) {
        try {
            OutputStream in = process.getOutputStream();
            in.write((command + "\n").getBytes(StandardCharsets.UTF_8));
            in.flush();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not send '" + command + "' to bedrock_server", e);
        }
    }

    public boolean isAlive() {
        return process.isAlive();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        List<ProcessHandle> descendants = process.descendants().toList();
        boolean exited = !process.isAlive();
        if (!exited) {
            try {
                send("stop");
            } catch (UncheckedIOException ignored) {
            }
            try {
                exited = process.waitFor(STOP_GRACE.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        descendants.forEach(ProcessHandle::destroyForcibly);
        if (exited) {
            return;
        }
        process.destroyForcibly();
        try {
            process.waitFor(STOP_GRACE.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void readOutput() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                synchronized (lines) {
                    lines.add(line);
                    lines.notifyAll();
                }
            }
        } catch (IOException ignored) {
            // well well well, stream closes when the process dies
        } finally {
            synchronized (lines) {
                outputClosed = true;
                lines.notifyAll();
            }
        }
    }
}
