package org.powernukkitx.bedrockextractor.extractor.bds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the current BDS build of a channel through Mojang's download links API.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public final class BdsReleaseResolver {
    public static final URI LINKS_URI = URI.create("https://net-secondary.web.minecraft-services.net/api/v1.0/download/links");
    private static final Pattern FILE_NAME = Pattern.compile("bedrock-server-(\\d+(?:\\.\\d+)+)\\.zip");

    private BdsReleaseResolver() {
    }

    public static BdsRelease latest(HttpClient http, Channel channel) throws IOException, InterruptedException {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(LINKS_URI).GET().build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("Download links API answered " + response.statusCode());
        }
        return parse(response.body(), channel);
    }

    public static BdsRelease parse(String json, Channel channel) {
        URI url = findUrl(json, channel);
        String path = url.getPath();
        Matcher matcher = FILE_NAME.matcher(path.substring(path.lastIndexOf('/') + 1));
        if (!matcher.matches()) {
            throw new IllegalStateException("Unexpected BDS file name in " + url);
        }
        return new BdsRelease(matcher.group(1), url);
    }

    private static URI findUrl(String json, Channel channel) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            for (JsonElement element : root.getAsJsonObject("result").getAsJsonArray("links")) {
                JsonObject link = element.getAsJsonObject();
                if (channel.downloadType().equals(link.get("downloadType").getAsString())) {
                    return URI.create(link.get("downloadUrl").getAsString());
                }
            }
        } catch (RuntimeException e) {
            throw new IllegalStateException("Malformed download links response", e);
        }
        throw new IllegalStateException("No " + channel.downloadType() + " link in download links response");
    }
}
