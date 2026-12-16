package org.powernukkitx.bedrockextractor.api.check;

/**
 * Outcome of one verification or cross source check.
 *
 * @author xRookieFight
 * @since 16/12/26
 */
public record CheckResult(String name, boolean passed, String detail) {
    public static CheckResult pass(String name) {
        return new CheckResult(name, true, "");
    }

    public static CheckResult fail(String name, String detail) {
        return new CheckResult(name, false, detail);
    }
}
