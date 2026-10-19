package org.natmp3.controller.services.preferences;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;

import org.natmp3.model.BrowserEngine;

/**
 * Structurally validates browser profile directories by looking for the cookie stores yt-dlp reads.
 */
public class BrowserProfileValidator {

    private static final int MAX_SUBDIRECTORIES = 64;
    private static final String FIREFOX_COOKIES = "cookies.sqlite";
    private static final String CHROMIUM_COOKIES = "Cookies";
    private static final String CHROMIUM_NETWORK_DIR = "Network";

    /**
     * Detects which browser family a directory belongs to. The directory itself and its direct
     * subdirectories (e.g. "Default", "Profile 1", Firefox's "Profiles" entries) are inspected.
     * 
     * @param directory - The candidate browser data/profile directory
     * @return The detected engine, or empty if the directory is not a valid browser profile
     */
    public Optional<BrowserEngine> detectEngine(Path directory) {
        if (directory == null || !Files.isDirectory(directory) || !Files.isReadable(directory)) {
            return Optional.empty();
        }
        Optional<BrowserEngine> own = engineOf(directory);
        if (own.isPresent()) {
            return own;
        }
        try (Stream<Path> children = Files.list(directory)) {
            return children
                    .filter(Files::isDirectory)
                    .limit(MAX_SUBDIRECTORIES)
                    .map(this::engineOf)
                    .flatMap(Optional::stream)
                    .findFirst();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /**
     * Checks if the directory directly contains a known cookie store.
     * 
     * @param directory - The directory to inspect
     * @return The engine owning the cookie store, or empty
     */
    private Optional<BrowserEngine> engineOf(Path directory) {
        if (Files.isRegularFile(directory.resolve(FIREFOX_COOKIES))) {
            return Optional.of(BrowserEngine.FIREFOX);
        }
        if (Files.isRegularFile(directory.resolve(CHROMIUM_NETWORK_DIR).resolve(CHROMIUM_COOKIES))
                || Files.isRegularFile(directory.resolve(CHROMIUM_COOKIES))) {
            return Optional.of(BrowserEngine.CHROMIUM);
        }
        return Optional.empty();
    }
}
