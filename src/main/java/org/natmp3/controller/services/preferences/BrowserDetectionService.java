package org.natmp3.controller.services.preferences;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.natmp3.config.UserDirs;
import org.natmp3.model.BrowserEngine;
import org.natmp3.model.BrowserProfile;

/**
 * Scans the operating system for the browsers whose cookies yt-dlp can read.
 */
public class BrowserDetectionService {

    private enum Os { WINDOWS, MACOS, LINUX }

    /**
     * A browser and the locations where its data may live on the current system.
     * 
     * @param key - The key identifying the browser
     * @param engine - The browser engine used by the browser
     * @param locations - The possible locations where the browser's data may reside
     */
    private record Candidate(String key, BrowserEngine engine, List<Path> locations) {
    }

    // The profile validator used to confirm the presence of browser profiles at given locations.
    private final BrowserProfileValidator validator;
    private final Os os;
    private final Path home;

    /**
     * Creates the service with a default profile validator.
     */
    public BrowserDetectionService() {
        this(new BrowserProfileValidator());
    }

    /**
     * Creates the service with the given profile validator.
     * 
     * @param validator - Validator used to confirm a location holds a browser profile
     */
    public BrowserDetectionService(BrowserProfileValidator validator) {
        this.validator = validator;
        this.os = currentOs();
        this.home = Paths.get(UserDirs.getUserHome());
    }

    /**
     * Detects the supported browsers installed (and used) on the current system.
     * 
     * @return The detected browsers, in display order
     */
    public List<BrowserProfile> detectInstalled() {
        List<BrowserProfile> detected = new ArrayList<>();
        for (Candidate candidate : candidates()) {
            for (Path location : candidate.locations()) {
                if (isPresent(candidate.engine(), location)) {
                    detected.add(BrowserProfile.builtIn(candidate.key(), candidate.engine(), location));
                    break;
                }
            }
        }
        return detected;
    }

    /**
     * Checks if a browser profile is present at the given location for the specified engine.
     * 
     * @param engine - The browser engine to check for.
     * @param location - The location to check for the browser profile.
     * @return True if a browser profile for the specified engine is present at the location, false otherwise.
     */
    private boolean isPresent(BrowserEngine engine, Path location) {
        if (engine == BrowserEngine.WEBKIT) {
            return Files.exists(location);
        }
        Optional<BrowserEngine> found = validator.detectEngine(location);
        return found.isPresent() && found.get() == engine;
    }

    /**
     * Returns the list of candidate browsers for the current operating system.
     * 
     * @return A list of candidate browsers specific to the current OS.
     */
    private List<Candidate> candidates() {
        return switch (os) {
            case WINDOWS -> windowsCandidates();
            case MACOS -> macCandidates();
            case LINUX -> linuxCandidates();
        };
    }

    /**
     * Returns the list of candidate browsers for Windows.
     * 
     * @return A list of candidate browsers specific to Windows.
     */
    private List<Candidate> windowsCandidates() {
        Path local = envPath("LOCALAPPDATA", home.resolve("AppData").resolve("Local"));
        Path roaming = envPath("APPDATA", home.resolve("AppData").resolve("Roaming"));
        return List.of(
                new Candidate("chrome", BrowserEngine.CHROMIUM, List.of(local.resolve("Google").resolve("Chrome").resolve("User Data"))),
                new Candidate("firefox", BrowserEngine.FIREFOX, List.of(roaming.resolve("Mozilla").resolve("Firefox").resolve("Profiles"))),
                new Candidate("brave", BrowserEngine.CHROMIUM, List.of(local.resolve("BraveSoftware").resolve("Brave-Browser").resolve("User Data"))),
                new Candidate("edge", BrowserEngine.CHROMIUM, List.of(local.resolve("Microsoft").resolve("Edge").resolve("User Data"))),
                new Candidate("opera", BrowserEngine.CHROMIUM, List.of(roaming.resolve("Opera Software").resolve("Opera Stable"))),
                new Candidate("vivaldi", BrowserEngine.CHROMIUM, List.of(local.resolve("Vivaldi").resolve("User Data"))),
                new Candidate("opera-gx", BrowserEngine.CHROMIUM, List.of(roaming.resolve("Opera Software").resolve("Opera GX Stable"))),
                new Candidate("librewolf", BrowserEngine.FIREFOX, List.of(roaming.resolve("LibreWolf").resolve("Profiles"))),
                new Candidate("chromium", BrowserEngine.CHROMIUM, List.of(local.resolve("Chromium").resolve("User Data")))
        );
    }

    /**
     * Returns the list of candidate browsers for macOS.
     * 
     * @return A list of candidate browsers specific to macOS.
     */
    private List<Candidate> macCandidates() {
        Path support = home.resolve("Library").resolve("Application Support");
        return List.of(
                new Candidate("chrome", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("Google").resolve("Chrome"))),
                new Candidate("firefox", BrowserEngine.FIREFOX, List.of(
                        support.resolve("Firefox").resolve("Profiles"),
                        support.resolve("Firefox"))),
                // new Candidate("safari", BrowserEngine.WEBKIT, List.of(
                //         Paths.get("/Applications/Safari.app"),
                //         Paths.get("/System/Volumes/Preboot/Cryptexes/App/System/Applications/Safari.app"),
                //         home.resolve("Library").resolve("Cookies").resolve("Cookies.binarycookies"))),
                new Candidate("brave", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("BraveSoftware").resolve("Brave-Browser"))),
                new Candidate("edge", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("Microsoft Edge"))),
                new Candidate("opera", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("com.operasoftware.Opera"))),
                new Candidate("vivaldi", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("Vivaldi"))),
                new Candidate("opera-gx", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("com.operasoftware.OperaGX"))),
                new Candidate("librewolf", BrowserEngine.FIREFOX, List.of(
                        support.resolve("LibreWolf").resolve("Profiles"))),
                new Candidate("arc", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("Arc"))),
                new Candidate("chromium", BrowserEngine.CHROMIUM, List.of(
                        support.resolve("Chromium")))
        );
    }

    /**
     * Returns the list of candidate browsers for Linux.
     * 
     * @return A list of candidate browsers specific to Linux.
     */
    private List<Candidate> linuxCandidates() {
        Path config = envPath("XDG_CONFIG_HOME", home.resolve(".config"));
        return List.of(
                new Candidate("chrome", BrowserEngine.CHROMIUM, List.of(config.resolve("google-chrome"))),
                new Candidate("firefox", BrowserEngine.FIREFOX, List.of(
                        home.resolve(".mozilla").resolve("firefox"),
                        home.resolve("snap").resolve("firefox").resolve("common").resolve(".mozilla").resolve("firefox"),
                        home.resolve(".var").resolve("app").resolve("org.mozilla.firefox").resolve(".mozilla").resolve("firefox"))),
                new Candidate("brave", BrowserEngine.CHROMIUM, List.of(config.resolve("BraveSoftware").resolve("Brave-Browser"))),
                new Candidate("edge", BrowserEngine.CHROMIUM, List.of(config.resolve("microsoft-edge"))),
                new Candidate("opera", BrowserEngine.CHROMIUM, List.of(config.resolve("opera"))),
                new Candidate("vivaldi", BrowserEngine.CHROMIUM, List.of(config.resolve("vivaldi"))),
                new Candidate("librewolf", BrowserEngine.FIREFOX, List.of(
                        home.resolve(".librewolf"),
                        home.resolve(".var").resolve("app").resolve("io.gitlab.librewolf-community").resolve(".librewolf"))),
                new Candidate("chromium", BrowserEngine.CHROMIUM, List.of(
                        config.resolve("chromium"),
                        home.resolve("snap").resolve("chromium").resolve("common").resolve(".chromium")))
        );
    }

    /**
     * Resolves the path from an environment variable, falling back to a default if the variable is not set or is blank.
     * 
     * @param variable - The name of the environment variable
     * @param fallback - The fallback path to use if the environment variable is not set or is blank
     * @return The resolved path
     */
    private Path envPath(String variable, Path fallback) {
        String value = System.getenv(variable);
        return value == null || value.isBlank() ? fallback : Paths.get(value);
    }

    /**
     * Determines the current operating system.
     * 
     * @return The current OS as an Os enum value.
     */
    private static Os currentOs() {
        String name = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (name.contains("win")) {
            return Os.WINDOWS;
        }
        if (name.contains("mac") || name.contains("darwin")) {
            return Os.MACOS;
        }
        return Os.LINUX;
    }
}
