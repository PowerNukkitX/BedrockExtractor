package org.powernukkitx.bedrockextractor.extractor;

import org.powernukkitx.bedrockextractor.extractor.bds.Channel;
import org.powernukkitx.bedrockextractor.extractor.protocol.ProtocolExtraction;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Parsed command line arguments for the extractor CLI.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record ExtractorOptions(
        String command,
        Path output,
        Path work,
        Channel channel,
        Optional<String> version,
        Set<String> only,
        boolean keepServer
) {
    private static final Path DEFAULT_OUTPUT = Path.of("generated");
    private static final Path DEFAULT_WORK = Path.of(".work");
    private static final String USAGE = """
            Usage:
              resolve [--channel=stable|preview] [--version=<version>]
              extract [--output=<dir>] [--work=<dir>] [--channel=stable|preview] [--version=<version>] [--only=<path,path>] [--keep-server]
            """ + ProtocolExtraction.USAGE;

    public ExtractorOptions {
        version = version == null ? Optional.empty() : version;
        only = only == null ? Set.of() : Set.copyOf(only);
    }

    public static ExtractorOptions parse(String[] args) {
        if (args == null || args.length == 0 || args[0] == null || args[0].isBlank()) {
            throw invalid("Missing command");
        }
        String command = args[0];
        if (!"resolve".equals(command) && !"extract".equals(command)) {
            throw invalid("Unknown command " + command);
        }

        Path output = DEFAULT_OUTPUT;
        Path work = DEFAULT_WORK;
        Channel channel = Channel.STABLE;
        Optional<String> version = Optional.empty();
        Set<String> only = new LinkedHashSet<>();
        boolean keepServer = false;

        boolean isExtract = "extract".equals(command);
        for (int i = 1; i < args.length; i++) {
            String arg = args[i];
            if (arg == null || arg.isBlank()) {
                throw invalid("Empty argument");
            }
            if ("--keep-server".equals(arg)) {
                if (!isExtract) {
                    throw invalid("Option --keep-server is only valid for extract");
                }
                keepServer = true;
                continue;
            }
            if (!arg.startsWith("--")) {
                throw invalid("Unexpected argument " + arg);
            }
            int eq = arg.indexOf('=');
            if (eq < 0) {
                throw invalid("Unknown option " + arg);
            }
            String key = arg.substring(0, eq);
            String value = arg.substring(eq + 1);
            switch (key) {
                case "--channel" -> channel = parseChannel(value);
                case "--version" -> version = Optional.of(requireNonBlank(key, value));
                case "--output" -> {
                    requireExtract(isExtract, key);
                    output = Path.of(requireNonBlank(key, value));
                }
                case "--work" -> {
                    requireExtract(isExtract, key);
                    work = Path.of(requireNonBlank(key, value));
                }
                case "--only" -> {
                    requireExtract(isExtract, key);
                    parseOnly(value, only);
                }
                default -> throw invalid("Unknown option " + key);
            }
        }
        return new ExtractorOptions(command, output, work, channel, version, only, keepServer);
    }

    private static void requireExtract(boolean isExtract, String option) {
        if (!isExtract) {
            throw invalid("Option " + option + " is only valid for extract");
        }
    }

    private static String requireNonBlank(String option, String value) {
        if (value.isBlank()) {
            throw invalid("Missing value for " + option);
        }
        return value;
    }

    private static Channel parseChannel(String value) {
        return switch (value) {
            case "stable" -> Channel.STABLE;
            case "preview" -> Channel.PREVIEW;
            default -> throw invalid("Invalid channel " + value);
        };
    }

    private static void parseOnly(String value, Set<String> target) {
        if (value.isBlank()) {
            throw invalid("Missing value for --only");
        }
        for (String raw : value.split(",", -1)) {
            String path = raw.strip();
            if (path.isEmpty()) {
                throw invalid("Empty path in --only " + value);
            }
            target.add(path);
        }
    }

    private static IllegalArgumentException invalid(String detail) {
        return new IllegalArgumentException(detail + "\n" + USAGE);
    }
}
