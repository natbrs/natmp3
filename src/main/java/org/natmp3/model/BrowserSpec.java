package org.natmp3.model;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Optional;

/**
 * Helpers for the browser value stored in preferences. A value is either a built-in browser name
 * (e.g. "chrome") or a custom profile in yt-dlp syntax: {@code <engine>:<profile directory>}.
 */
public final class BrowserSpec {

    private static final char SEPARATOR = ':';

    private BrowserSpec() {
    }

    /**
     * Checks whether the value points to a custom browser profile directory.
     * 
     * @param value - The stored browser value
     * @return true for a valid {@code <engine>:<directory>} value
     */
    public static boolean isCustom(String value) {
        return customEngine(value).isPresent() && profilePath(value).isPresent();
    }

    /**
     * Gets the browser name without the profile part, used to identify the browser family.
     * 
     * @param value - The stored browser value
     * @return The lowercase browser name, or an empty string for null
     */
    public static String name(String value) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        int idx = trimmed.indexOf(SEPARATOR);
        String name = idx > 0 ? trimmed.substring(0, idx) : trimmed;
        return name.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Gets the engine of a custom browser value.
     * 
     * @param value - The stored browser value
     * @return The engine for chromium/firefox custom values, otherwise empty
     */
    public static Optional<BrowserEngine> customEngine(String value) {
        if (value == null || value.indexOf(SEPARATOR) <= 0) {
            return Optional.empty();
        }
        return BrowserEngine.fromYtDlpName(name(value))
                .filter(engine -> engine != BrowserEngine.WEBKIT);
    }

    /**
     * Gets the profile directory of a custom browser value.
     * 
     * @param value - The stored browser value
     * @return The directory, or empty when the value has none
     */
    public static Optional<Path> profilePath(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String trimmed = value.trim();
        int idx = trimmed.indexOf(SEPARATOR);
        if (idx <= 0 || idx == trimmed.length() - 1) {
            return Optional.empty();
        }
        try {
            return Optional.of(Paths.get(trimmed.substring(idx + 1).trim()));
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
    }

    /**
     * Builds the stored value of a custom browser profile.
     * 
     * @param engine    - The browser family
     * @param directory - The profile directory
     * @return The value in {@code <engine>:<directory>} format
     */
    public static String custom(BrowserEngine engine, Path directory) {
        return engine.ytDlpName() + SEPARATOR + directory.toAbsolutePath().normalize();
    }

    /**
     * Converts a stored value to the argument passed to {@code --cookies-from-browser}. Custom
     * values keep their path untouched, since file systems can be case-sensitive.
     * 
     * @param value - The stored browser value
     * @return The yt-dlp argument
     */
    public static String toYtDlpArgument(String value) {
        if (isCustom(value)) {
            return value.trim();
        }
        return name(value);
    }
}
