package org.natmp3.controller.services.preferences;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.natmp3.controller.storage.AuthPreferencesRepository;

/**
 * Business service for application preferences related to authentication setup.
 */
public class PreferencesService {

    // Constants for platform keys
    public static final String PLATFORM_YOUTUBE = "youtube";
    public static final String PLATFORM_TIKTOK = "tiktok";
    public static final String PLATFORM_VIMEO = "vimeo";
    public static final String PLATFORM_SOUNDCLOUD = "soundcloud";
    public static final String PLATFORM_INSTAGRAM = "instagram";
    public static final String PLATFORM_FACEBOOK = "facebook";
    public static final String PLATFORM_TWITTER = "twitter";

    // Constant for "none" browser option
    public static final String BROWSER_NONE = "none";
    private final AuthPreferencesRepository authRepo;

    /**
     * Supported platform keys for authentication preferences.
     */
    public static final List<String> PLATFORM_KEYS = List.of(
        PLATFORM_YOUTUBE,
        PLATFORM_TIKTOK,
        PLATFORM_VIMEO,
        PLATFORM_SOUNDCLOUD,
        PLATFORM_INSTAGRAM,
        PLATFORM_FACEBOOK,
        PLATFORM_TWITTER
    );
    
    /**
     * Constructor for PreferencesService.
     */
    public PreferencesService() {
        this(new AuthPreferencesRepository());
    }

    /**
     * Constructor for PreferencesService with dependency injection.
     * 
     * @param authRepo - Repository for authentication preferences storage.
     */
    public PreferencesService(AuthPreferencesRepository authRepo) {
        this.authRepo = authRepo;
    }

    /**
     * Checks if the first-run authentication setup is required based on stored preferences.
     * 
     * @return boolean - True if the first-run authentication setup is required, false otherwise.
     */
    public boolean isFirstRunAuthSetupRequired() {
        return !authRepo.isFirstRunCompleted();
    }

    /**
     * Marks the first-run authentication setup as completed in the preferences repository.
     */
    public void markFirstRunAuthSetupCompleted() {
        authRepo.setFirstRunCompleted(true);
    }

    /**
     * Retrieves the current platform authentication preferences from the repository.
     * 
     * @return Map<String, String> - A map of platform keys to their configured browsers.
     */
    public Map<String, String> getPlatformBrowsers() {
        return authRepo.loadPlatformBrowsers();
    }

    /**
     * Sets the platform authentication preferences in the repository.
     * 
     * @param browsers - A map of platform keys to their configured browsers.
     */
    public void setPlatformBrowsers(Map<String, String> browsers) {
        Map<String, String> normalized = new HashMap<>();
        for (String key : PLATFORM_KEYS) {
            String raw = browsers != null ? browsers.get(key) : null;
            normalized.put(key, normalizeBrowser(raw));
        }
        authRepo.savePlatformBrowsers(normalized);
    }

    /**
     * Sets the browser for a specific platform in the authentication preferences.
     * 
     * @param platformKey - The key of the platform for which to set the browser.
     * @param browser - The browser to set for the specified platform.
     */
    public void setPlatformBrowser(String platformKey, String browser) {
        if (platformKey == null || platformKey.isBlank()) return;
        Map<String, String> map = getPlatformBrowsers();
        map.put(platformKey.trim().toLowerCase(Locale.ROOT), normalizeBrowser(browser));
        setPlatformBrowsers(map);
    }

    /**
     * Retrieves the configured browser for a specific platform from the authentication preferences.
     * 
     * @param platformKey - The key of the platform for which to retrieve the browser.
     * @return String - The configured browser for the specified platform, or "none" if not set.
     */
    public String getPlatformBrowser(String platformKey) {
        if (platformKey == null || platformKey.isBlank()) return BROWSER_NONE;
        Map<String, String> map = getPlatformBrowsers();
        return normalizeBrowser(map.get(platformKey.trim().toLowerCase(Locale.ROOT)));
    }

    /**
     * Clears all platform authentication preferences by setting their browsers to "none".
     */
    public void clearAuthBrowsersToNone() {
        Map<String, String> noneMap = new HashMap<>();
        for (String key : PLATFORM_KEYS) {
            noneMap.put(key, BROWSER_NONE);
        }
        setPlatformBrowsers(noneMap);
    }

    /**
     * Normalizes the browser name by delegating to the AuthPreferencesRepository.
     * 
     * @param browser - The browser name to normalize.
     * @return String - The normalized browser name.
     */
    private String normalizeBrowser(String browser) {
        return authRepo.normalizeBrowser(browser);
    }
}
