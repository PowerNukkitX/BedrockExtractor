package org.powernukkitx.bedrockextractor.extractor;

import org.powernukkitx.bedrockextractor.api.output.Manifest;
import org.powernukkitx.bedrockextractor.extractor.bds.BdsRelease;
import org.powernukkitx.bedrockextractor.extractor.protocol.ProtocolExtraction;

import java.io.PrintStream;

/**
 * Entry point for the extractor
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class Main {
    private Main() {
    }

    static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            if (args != null && args.length > 0 && "protocol".equals(args[0])) {
                return ProtocolExtraction.run(args, out, err);
            }
            ExtractorOptions options = ExtractorOptions.parse(args);
            return switch (options.command()) {
                case "resolve" -> {
                    BdsRelease release = Extractor.resolveRelease(options.channel(), options.version());
                    String tag = Manifest.releaseTag(release.version());
                    out.println("version=" + release.version());
                    out.println("tag=" + tag);
                    yield 0;
                }
                case "extract" -> {
                    Manifest manifest = Extractor.extract(options);
                    err.println("Extracted " + manifest.sha256().size() + " files for BDS " + manifest.bdsVersion()
                            + " (" + manifest.releaseTag() + ", protocol " + manifest.protocol() + ")");
                    yield 0;
                }
                default -> {
                    err.println("Unknown command " + options.command());
                    yield 2;
                }
            };
        } catch (IllegalArgumentException e) {
            err.println(e.getMessage());
            return 2;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            err.println("Interrupted " + e.getMessage());
            return 1;
        } catch (Exception e) {
            e.printStackTrace(err);
            return 1;
        }
    }
}
