package org.natmp3.model;

import java.nio.file.Path;

/**
 * A browser the user can link to a platform: either detected on the system or added manually.
 *
 * @param value     - The value stored in preferences and passed to yt-dlp
 * @param engine    - The browser family
 * @param directory - The data/profile directory (may be null for built-in browsers)
 * @param custom    - true when the user added the browser manually
 */
public record BrowserProfile(String value, BrowserEngine engine, Path directory, boolean custom) {

    /**
     * Creates a browser detected on the system.
     * 
     * @param key       - The built-in browser key (e.g. "chrome")
     * @param engine    - The browser family
     * @param directory - The directory where the browser data was found
     * @return The profile
     */
    public static BrowserProfile builtIn(String key, BrowserEngine engine, Path directory) {
        return new BrowserProfile(key, engine, directory, false);
    }

    /**
     * Creates a browser added manually from a profile directory.
     * 
     * @param engine    - The browser family
     * @param directory - The profile directory
     * @return The profile
     */
    public static BrowserProfile custom(BrowserEngine engine, Path directory) {
        return new BrowserProfile(BrowserSpec.custom(engine, directory), engine, directory, true);
    }
}
