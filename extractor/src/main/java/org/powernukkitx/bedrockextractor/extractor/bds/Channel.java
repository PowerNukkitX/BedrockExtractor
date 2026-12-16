package org.powernukkitx.bedrockextractor.extractor.bds;

/**
 * BDS release channel, mapped to its Linux download type.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public enum Channel {
    STABLE("serverBedrockLinux"),
    PREVIEW("serverBedrockPreviewLinux");

    private final String downloadType;

    Channel(String downloadType) {
        this.downloadType = downloadType;
    }

    public String downloadType() {
        return downloadType;
    }
}
