package org.powernukkitx.bedrockextractor.extractor;

import org.powernukkitx.bedrockextractor.api.block.BlockPalette;
import org.powernukkitx.bedrockextractor.api.check.CheckResult;
import org.powernukkitx.bedrockextractor.api.output.Manifest;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsInstaller;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsProcess;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsProperties;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsReleaseResolver;
import org.powernukkitx.bedrockextractor.extractor.bds.Channel;
import org.powernukkitx.bedrockextractor.extractor.check.CrossSourceChecks;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorRunner;
import org.powernukkitx.bedrockextractor.extractor.generator.Generators;
import org.powernukkitx.bedrockextractor.extractor.generator.block.BlockPaletteBuilder;
import org.powernukkitx.bedrockextractor.extractor.generator.block.BlockStateVersion;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBiome;
import org.powernukkitx.bedrockextractor.extractor.source.docs.model.DocBlock;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsBiomes;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsBlocks;
import org.powernukkitx.bedrockextractor.extractor.source.docs.reader.DocsItems;
import org.powernukkitx.bedrockextractor.extractor.source.docs.runner.DocumentationRunner;
import org.powernukkitx.bedrockextractor.extractor.source.network.HeadlessClient;
import org.powernukkitx.bedrockextractor.extractor.source.network.PacketCapture;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDumpRunner;

import java.io.IOException;
import java.io.PrintStream;
import java.net.DatagramSocket;
import java.net.ServerSocket;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

/**
 * Runs the full extraction pipeline against a BDS build and writes the generated release tree.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class Extractor {
    private static final String LEVEL_NAME = "extractor";
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration DOCS_TIMEOUT = Duration.ofMinutes(2);
    private static final Duration START_TIMEOUT = Duration.ofMinutes(2);
    private static final Duration SCRIPT_TIMEOUT = Duration.ofMinutes(5);
    private static final Duration JOIN_TIMEOUT = Duration.ofMinutes(1);

    private Extractor() {
    }

    public static BdsRelease resolveRelease(Channel channel, Optional<String> version) throws IOException, InterruptedException {
        if (version.isPresent()) {
            return releaseForVersion(channel, version.get());
        }
        try (HttpClient http = newHttpClient()) {
            return BdsReleaseResolver.latest(http, channel);
        }
    }

    public static Manifest extract(ExtractorOptions options) throws IOException, InterruptedException {
        BdsRelease release;
        Path serverDir;
        try (HttpClient http = newHttpClient()) {
            release = options.version().isPresent()
                    ? releaseForVersion(options.channel(), options.version().get())
                    : BdsReleaseResolver.latest(http, options.channel());
            System.err.println("Using BDS " + release.version() + " (" + release.url() + ")");
            serverDir = BdsInstaller.install(http, release, options.work());
        }

        System.err.println("Generating BDS documentation");
        Path modulesDir = DocumentationRunner.generate(serverDir, DOCS_TIMEOUT);
        List<DocBlock> docBlocks = DocsBlocks.load(modulesDir);
        List<DocBiome> docBiomes = DocsBiomes.load(modulesDir);
        List<String> docItems = DocsItems.load(modulesDir);

        deleteRecursively(serverDir.resolve("worlds").resolve(LEVEL_NAME));
        int[] ports = freePorts();
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put("online-mode", "false");
        properties.put("allow-list", "false");
        // newer servers default to zstd, which the protocol library can't decompress
        properties.put("compression-algorithm", "zlib");
        properties.put("level-name", LEVEL_NAME);
        properties.put("server-port", Integer.toString(ports[0]));
        properties.put("server-portv6", Integer.toString(ports[1]));
        BdsProperties.apply(serverDir.resolve("server.properties"), properties);

        System.err.println("Collecting script dump");
        ScriptDump script = ScriptDumpRunner.run(serverDir, LEVEL_NAME, SCRIPT_TIMEOUT);

        System.err.println("Starting BDS on port " + ports[0] + " for the client");
        BdsProcess server = BdsProcess.start(serverDir, List.of());
        PacketCapture capture;
        try {
            server.awaitLine(line -> line.contains("Server started."), START_TIMEOUT);
            System.err.println("Capturing network registries");
            capture = HeadlessClient.join(new InetSocketAddress("127.0.0.1", ports[0]), JOIN_TIMEOUT);
        } catch (TimeoutException e) {
            server.close();
            throw new IOException("Timed out while running BDS", e);
        } catch (IOException | RuntimeException | InterruptedException e) {
            server.close();
            throw e;
        }
        if (!options.keepServer()) {
            server.close();
        }

        BlockPalette palette = BlockPaletteBuilder.build(docBlocks, script,BlockStateVersion.read(serverDir));
        GeneratorContext context = new GeneratorContext(
                release,
                capture.protocolVersion(),
                serverDir,
                docBlocks,
                docBiomes,
                docItems,
                script,
                capture,
                palette
        );
        runCrossSourceChecks(context, System.err);
        return GeneratorRunner.run(context, Generators.all(), options.only(), options.output());
    }

    static void runCrossSourceChecks(GeneratorContext context, PrintStream err) throws IOException {
        boolean failed = false;
        for (CheckResult result : CrossSourceChecks.run(context)) {
            if (result.passed()) {
                err.println("PASS " + result.name());
            } else {
                err.println("FAIL " + result.name() + " " + result.detail());
                failed = true;
            }
        }
        if (failed) {
            throw new IOException("Cross source checks failed");
        }
    }

    private static BdsRelease releaseForVersion(Channel channel, String version) {
        String directory = channel == Channel.PREVIEW ? "bin-linux-preview" : "bin-linux";
        URI url = URI.create("https://www.minecraft.net/bedrockdedicatedserver/" + directory + "/bedrock-server-" + version + ".zip");
        return new BdsRelease(version, url);
    }

    private static HttpClient newHttpClient() {
        return HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(HTTP_TIMEOUT)
                .build();
    }

    private static int[] freePorts() throws IOException {
        return new int[]{freePort(), freePort()};
    }

    // NetherNet signals over TCP and RakNet runs over UDP, so the port has to be free on both
    private static int freePort() throws IOException {
        for (int attempt = 0; attempt < 50; attempt++) {
            try (ServerSocket tcp = new ServerSocket(0)) {
                int port = tcp.getLocalPort();
                try (DatagramSocket udp = new DatagramSocket(port)) {
                    return port;
                } catch (IOException ignored) {
                    // taken on UDP, try another one
                }
            }
        }
        throw new IOException("No port free on both TCP and UDP");
    }

    private static void deleteRecursively(Path root) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> paths = walk.sorted(Comparator.reverseOrder()).toList();
            for (Path path : paths) {
                Files.deleteIfExists(path);
            }
        }
    }
}
