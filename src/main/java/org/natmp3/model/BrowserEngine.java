package org.natmp3.model;

import java.util.Optional;

/**
 * Browser families supported by yt-dlp's cookie extraction.
 */
public enum BrowserEngine {
    CHROMIUM("chromium"),
    FIREFOX("firefox"),
    WEBKIT("safari");

    private final String ytDlpName;

    BrowserEngine(String ytDlpName) {
        this.ytDlpName = ytDlpName;
    }

    /**
     * Gets the browser name understood by yt-dlp's {@code --cookies-from-browser}.
     * 
     * @return The yt-dlp browser name
     */
    public String ytDlpName() {
        return ytDlpName;
    }

    /**
     * Resolves an engine from its yt-dlp name.
     * 
     * @param name - The yt-dlp browser name
     * @return The matching engine, or empty if unknown
     */
    public static Optional<BrowserEngine> fromYtDlpName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        for (BrowserEngine engine : values()) {
            if (engine.ytDlpName.equalsIgnoreCase(name.trim())) {
                return Optional.of(engine);
            }
        }
        return Optional.empty();
    }
}
