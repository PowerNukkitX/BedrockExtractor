package org.powernukkitx.bedrockextractor.extractor.generator.tag;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.powernukkitx.bedrockextractor.api.output.JsonWriter;
import org.powernukkitx.bedrockextractor.api.output.OutputFile;
import org.powernukkitx.bedrockextractor.extractor.generator.Generator;
import org.powernukkitx.bedrockextractor.extractor.generator.GeneratorContext;
import org.powernukkitx.bedrockextractor.extractor.source.script.ScriptDump;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Turns the script dump's per type tags into a tag to sorted members table.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class TagsGenerator implements Generator {
    private static final String NAMESPACE = "minecraft:";

    private final String path;
    private final Function<ScriptDump, Map<String, List<String>>> source;

    private TagsGenerator(String path, Function<ScriptDump, Map<String, List<String>>> source) {
        this.path = path;
        this.source = source;
    }

    public static TagsGenerator blocks() {
        return new TagsGenerator("gamedata/block_tags.json", ScriptDump::blockTags);
    }

    public static TagsGenerator items() {
        return new TagsGenerator("gamedata/item_tags.json", ScriptDump::itemTags);
    }

    @Override
    public String path() {
        return path;
    }

    @Override
    public OutputFile generate(GeneratorContext context) throws IOException {
        if (context.script() == null) {
            throw new IOException("No script dump for " + path);
        }
        Map<String, SortedSet<String>> tags = new TreeMap<>();
        source.apply(context.script()).forEach((member, memberTags) -> {
            for (String tag : memberTags) {
                tags.computeIfAbsent(namespaced(tag), key -> new TreeSet<>()).add(member);
            }
        });
        JsonObject json = new JsonObject();
        tags.forEach((tag, members) -> {
            JsonArray array = new JsonArray();
            members.forEach(array::add);
            json.add(tag, array);
        });
        return new OutputFile(path, JsonWriter.write(json, true));
    }

    // older vanilla tags like "wood" come back without a namespace
    private static String namespaced(String tag) {
        return tag.indexOf(':') < 0 ? NAMESPACE + tag : tag;
    }
}
