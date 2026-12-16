package org.powernukkitx.bedrockextractor.extractor.bds;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Downloads and unpacks a BDS build into a per version directory, reusing it when it is already there.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BdsInstaller {
    private static final String COMPLETE_MARKER = ".installed";

    private BdsInstaller() {
    }

    public static Path install(HttpClient http, BdsRelease release, Path work) throws IOException, InterruptedException {
        Path serverDir = work.resolve("bds-" + release.version());
        if (Files.exists(serverDir.resolve(COMPLETE_MARKER))) {
            return serverDir;
        }
        Files.createDirectories(work);
        Path zip = work.resolve("bedrock-server-" + release.version() + ".zip");
        if (!Files.exists(zip)) {
            Path partial = work.resolve(zip.getFileName() + ".part");
            // the CDN refuses requests without a browser like user agent
            HttpRequest request = HttpRequest.newBuilder(release.url()).header("User-Agent", "Mozilla/5.0").GET().build();
            HttpResponse<Path> response = http.send(request, HttpResponse.BodyHandlers.ofFile(partial));
            if (response.statusCode() != 200) {
                Files.deleteIfExists(partial);
                throw new IOException("BDS download answered " + response.statusCode() + " for " + release.url());
            }
            Files.move(partial, zip, StandardCopyOption.REPLACE_EXISTING);
        }
        unzip(zip, serverDir);
        Files.createFile(serverDir.resolve(COMPLETE_MARKER));
        return serverDir;
    }

    public static void unzip(Path zip, Path target) throws IOException {
        Path root = target.toAbsolutePath().normalize();
        Files.createDirectories(root);
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                Path out = root.resolve(entry.getName()).normalize();
                if (!out.startsWith(root) || out.equals(root)) {
                    throw new IOException("Zip entry escapes target: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
        Path binary = root.resolve("bedrock_server");
        if (Files.exists(binary) && !binary.toFile().setExecutable(true)) {
            throw new IOException("Could not mark " + binary + " executable");
        }
    }
}
