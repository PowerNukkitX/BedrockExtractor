package org.powernukkitx.bedrockextractor.api.output;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Describes one release with the BDS build it came from, the hash of every file and the files we could not extract.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record Manifest(String bdsVersion, String releaseTag, int protocol, SortedMap<String, String> sha256, List<String> skipped) {
    private static final Pattern FOUR_PART = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)\\.(\\d+)");
    private static final Pattern THREE_PART = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)");

    public Manifest {
        sha256 = new TreeMap<>(sha256);
        skipped = List.copyOf(skipped);
    }

    /**
     * Drops the hotfix part, so 1.26.71.1 gives 1.26.70 and 26.32.2 gives 26.30.
     */
    public static String releaseTag(String bdsVersion) {
        if (bdsVersion == null) {
            throw new IllegalArgumentException("Version is null");
        }
        Matcher four = FOUR_PART.matcher(bdsVersion);
        if (four.matches()) {
            return four.group(1) + "." + four.group(2) + "." + roundDown(four.group(3));
        }
        Matcher three = THREE_PART.matcher(bdsVersion);
        if (three.matches()) {
            return three.group(1) + "." + roundDown(three.group(2));
        }
        throw new IllegalArgumentException("Unsupported version: " + bdsVersion);
    }

    public static Manifest of(String bdsVersion, int protocol, List<OutputFile> files, List<String> skipped) {
        SortedMap<String, String> hashes = new TreeMap<>();
        for (OutputFile file : files) {
            if (hashes.put(file.path(), sha256(file.content())) != null) {
                throw new IllegalArgumentException("Duplicate output path: " + file.path());
            }
        }
        return new Manifest(bdsVersion, releaseTag(bdsVersion), protocol, hashes, skipped);
    }

    public byte[] toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("bdsVersion", bdsVersion);
        root.addProperty("releaseTag", releaseTag);
        root.addProperty("protocol", protocol);
        JsonObject hashes = new JsonObject();
        sha256.forEach(hashes::addProperty);
        root.add("sha256", hashes);
        JsonArray skippedArray = new JsonArray();
        skipped.forEach(skippedArray::add);
        root.add("skipped", skippedArray);
        return JsonWriter.write(root, true);
    }

    private static int roundDown(String part) {
        return Integer.parseInt(part) / 10 * 10;
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
