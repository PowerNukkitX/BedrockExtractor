package org.powernukkitx.bedrockextractor.verification;

import org.powernukkitx.bedrockextractor.api.check.CheckResult;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * Entry point for the verification CLI.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class Main {
    private static final String USAGE =
            "Usage: verify --output=<dir> --work=<dir> [--previous=<dir>] [--allowlist=<file>] [--live]";

    private Main() {
    }

    public static void main(String[] args) {
        int code = run(args, System.out, System.err);
        if (code != 0) {
            System.exit(code);
        }
    }

    public static int run(String[] args, PrintStream out, PrintStream err) {
        Options options;
        try {
            options = parse(args);
        } catch (IllegalArgumentException e) {
            err.println(e.getMessage());
            return 2;
        }

        try {
            boolean allPassed = true;
            allPassed &= report(Invariants.run(options.output()), out);
            if (options.previous() != null) {
                allPassed &= report(HistoryDiff.run(options.previous(), options.output(), options.allowlist()), out);
            }
            if (options.live()) {
                Path serverDir = findServerDir(options.work());
                allPassed &= report(LiveVerifier.run(serverDir, options.output()), out);
            }
            return allPassed ? 0 : 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            err.println("Interrupted " + e.getMessage());
            return 1;
        } catch (Exception e) {
            err.println(e.getMessage() != null ? e.getMessage() : e.toString());
            return 1;
        }
    }

    private static boolean report(List<CheckResult> results, PrintStream out) {
        boolean passed = true;
        for (CheckResult result : results) {
            if (result.passed()) {
                out.println("PASS " + result.name());
            } else {
                passed = false;
                if (result.detail() == null || result.detail().isEmpty()) {
                    out.println("FAIL " + result.name());
                } else {
                    out.println("FAIL " + result.name() + " " + result.detail());
                }
            }
        }
        return passed;
    }

    private static Path findServerDir(Path work) throws IOException {
        if (!Files.isDirectory(work)) {
            throw new IOException("Work directory does not exist " + work);
        }
        List<Path> matches;
        try (Stream<Path> children = Files.list(work)) {
            matches = children
                    .filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString().startsWith("bds-"))
                    .sorted()
                    .toList();
        }
        if (matches.size() != 1) {
            throw new IOException("Expected exactly one bds-* directory under " + work + ", found " + matches.size());
        }
        return matches.getFirst();
    }

    private static Options parse(String[] args) {
        if (args == null || args.length == 0 || args[0] == null || args[0].isBlank()) {
            throw invalid("Missing command");
        }
        if (!"verify".equals(args[0])) {
            throw invalid("Unknown command " + args[0]);
        }

        Path output = null;
        Path work = null;
        Path previous = null;
        Path allowlist = null;
        boolean live = false;

        for (int i = 1; i < args.length; i++) {
            String arg = args[i];
            if (arg == null || arg.isBlank()) {
                throw invalid("Empty argument");
            }
            if ("--live".equals(arg)) {
                live = true;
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
                case "--output" -> output = Path.of(requireNonBlank(key, value));
                case "--work" -> work = Path.of(requireNonBlank(key, value));
                case "--previous" -> previous = Path.of(requireNonBlank(key, value));
                case "--allowlist" -> allowlist = Path.of(requireNonBlank(key, value));
                default -> throw invalid("Unknown option " + key);
            }
        }

        if (output == null) {
            throw invalid("Missing required option --output");
        }
        if (work == null) {
            throw invalid("Missing required option --work");
        }
        return new Options(output, work, previous, allowlist, live);
    }

    private static String requireNonBlank(String option, String value) {
        if (value.isBlank()) {
            throw invalid("Missing value for " + option);
        }
        return value;
    }

    private static IllegalArgumentException invalid(String detail) {
        return new IllegalArgumentException(detail + "\n" + USAGE);
    }

    /**
     * Parsed command line arguments for the verification command.
     *
     * @author xRookieFight
     * @since 16/12/26
     */
    private record Options(Path output, Path work, Path previous, Path allowlist, boolean live) {
    }
}
