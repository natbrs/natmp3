package org.natmp3.controller.services.preferences;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

import org.natmp3.config.AppConfig;
import org.natmp3.controller.storage.AuthPreferencesRepository;

import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;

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
    private final Preferences prefs;
    private final ReadOnlyObjectWrapper<UpdateMode> updateMode;
    private static final String PREF_DOWNLOAD_DIR = "download_directory";
    private static final String PREF_LAST_FORMAT = "last_format";
    private static final String PREF_LAST_QUALITY = "last_quality";
    private static final String PREF_LANGUAGE = "app_language";
    private static final String PREF_THEME = "app_theme";
    private static final String PREF_CLOSE_BEHAVIOR = "close_behavior";
    private static final String PREF_SHOW_FILTERS = "show_filters";
    private static final String PREF_SHOW_COUNTERS = "show_counters";
    private static final String PREF_NOTIFICATION_MODE = "notification_mode";
    private static final String PREF_UPDATE_MODE = "update_mode";
    private static final String PREF_PLATFORM_WARNING_PREFIX = "platform_warning_shown.";

    /**
     * Constructor for PreferencesService with full dependency injection.
     * 
     * @param authRepo - Repository for authentication preferences storage.
     * @param prefs    - Preferences node for storing application preferences.
     */
    PreferencesService(AuthPreferencesRepository authRepo, Preferences prefs) {
        this.authRepo = authRepo;
        this.prefs = prefs;
        this.updateMode = new ReadOnlyObjectWrapper<>(getUpdateMode());
    }

    /**
     * Retrieves the application's current download directory.
     * 
     * @return The download directory currently set for the application.
     */
    public String getDownloadDirectory() {
        return prefs.get(PREF_DOWNLOAD_DIR, AppConfig.getDownloadDir());
    }

    /**
     * Sets the application's download directory.
     * 
     * @param dir - The download directory to set for the application.
     */
    public void setDownloadDirectory(String dir) {
        if (dir != null && !dir.isBlank()) {
            prefs.put(PREF_DOWNLOAD_DIR, dir.trim());
        }
    }

    /**
     * Retrieves the last format used for downloads.
     * 
     * @return The last format used for downloads (e.g., "mp3").
     */
    public String getLastFormat() {
        return prefs.get(PREF_LAST_FORMAT, "mp3");
    }

    /**
     * Sets the last format used for downloads.
     * 
     * @param format - The format to set for the last download (e.g., "mp3").
     */
    public void setLastFormat(String format) {
        if (format == null || format.isBlank())
            return;
        prefs.put(PREF_LAST_FORMAT, format.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Retrieves the last quality used for downloads.
     * 
     * @return The last quality used for downloads (e.g., "320k").
     */
    public String getLastQuality() {
        return prefs.get(PREF_LAST_QUALITY, "");
    }

    /**
     * Sets the last quality used for downloads.
     * 
     * @param quality - The quality to set for the last download (e.g., "320k").
     */
    public void setLastQuality(String quality) {
        if (quality == null || quality.isBlank())
            return;
        prefs.put(PREF_LAST_QUALITY, quality.trim());
    }

    /**
     * Sets the application's language preference.
     * 
     * @param languageCode - The language code to set for the application (e.g.,
     *                     "en", "pt", "auto").
     */
    public void setAppLanguage(String languageCode) {
        if (languageCode == null || languageCode.isBlank()) {
            languageCode = "auto";
        }
        prefs.put(PREF_LANGUAGE, languageCode.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Retrieves the application's current language preference.
     * 
     * @return The language code currently set for the application (e.g., "en",
     *         "pt", "auto").
     */
    public String getAppLanguage() {
        return prefs.get(PREF_LANGUAGE, "auto");
    }

    /**
     * Sets the application's theme preference.
     * 
     * @param themeCode - The theme code to set for the application (e.g., "system",
     *                  "light", "dark").
     */
    public void setAppTheme(String themeCode) {
        if (themeCode == null || themeCode.isBlank()) {
            themeCode = "system";
        }
        prefs.put(PREF_THEME, themeCode.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Retrieves the application's current theme preference (returns "system" by
     * default).
     * 
     * @return The theme code currently set for the application (e.g., "system",
     *         "light", "dark").
     */
    public String getAppTheme() {
        return prefs.get(PREF_THEME, "system");
    }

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
            PLATFORM_TWITTER);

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
        this(authRepo, Preferences.userNodeForPackage(PreferencesService.class));
    }

    /**
     * Checks if the platform warning for the given platform key has been shown.
     * 
     * @param platformKey - The platform key to check.
     * @return boolean - True if the platform warning has been shown, false
     *         otherwise.
     */
    public boolean isPlatformWarningShown(String platformKey) {
        return prefs.getBoolean(platformWarningKey(platformKey), false);
    }

    /**
     * Marks the platform warning for the given platform key as shown.
     * 
     * @param platformKey - The platform key for which to mark the warning as shown.
     */
    public void markPlatformWarningShown(String platformKey) {
        prefs.putBoolean(platformWarningKey(platformKey), true);
        try {
            prefs.flush();
        } catch (BackingStoreException e) {
            System.err.println("[PreferencesService] Could not save platform warning preference: " + e.getMessage());
        }
    }

    /**
     * Constructs the preference key for storing the platform warning status.
     * 
     * @param platformKey - The platform key for which to construct the preference
     *                    key.
     * @return The preference key for the platform warning.
     */
    private String platformWarningKey(String platformKey) {
        String key = Objects.requireNonNull(platformKey, "platformKey").trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) {
            throw new IllegalArgumentException("platformKey must not be blank");
        }
        return PREF_PLATFORM_WARNING_PREFIX + key;
    }

    /**
     * Retrieves the application's close behavior preference.
     * 
     * @return The close behavior currently set for the application (e.g., "tray",
     *         "prompt", "exit").
     */
    public String getCloseBehavior() {
        return prefs.get(PREF_CLOSE_BEHAVIOR, "exit");
    }

    /**
     * Retrieves the current notification mode preference.
     * 
     * @return The notification mode currently set for the application.
     */
    public NotificationMode getNotificationMode() {
        String value = prefs.get(PREF_NOTIFICATION_MODE, NotificationMode.DISABLED.name());
        try {
            return NotificationMode.valueOf(value);
        } catch (IllegalArgumentException e) {
            System.err.println("[PreferencesService] Invalid notification mode: " + value);
            return NotificationMode.DISABLED;
        }
    }

    /**
     * Sets the current notification mode preference.
     * 
     * @param mode - The notification mode to set for the application.
     */
    public void setNotificationMode(NotificationMode mode) {
        prefs.put(PREF_NOTIFICATION_MODE, Objects.requireNonNull(mode, "mode").name());
    }

    /**
     * Retrieves the current update mode preference.
     *
     * @return The update mode currently set for the application.
     */
    public UpdateMode getUpdateMode() {
        String value = prefs.get(PREF_UPDATE_MODE, UpdateMode.MANUAL.name());
        try {
            return UpdateMode.valueOf(value);
        } catch (IllegalArgumentException e) {
            System.err.println("[PreferencesService] Invalid update mode: " + value);
            return UpdateMode.MANUAL;
        }
    }

    /**
     * Sets the current update mode preference.
     *
     * @param mode - The update mode to set for the application.
     */
    public void setUpdateMode(UpdateMode mode) {
        prefs.put(PREF_UPDATE_MODE, Objects.requireNonNull(mode, "mode").name());
        updateMode.set(mode);
    }

    /**
     * Retrieves the read-only property for the current update mode.
     *
     * @return ReadOnlyObjectProperty<UpdateMode> - The read-only property
     *         representing the current update mode.
     */
    public ReadOnlyObjectProperty<UpdateMode> updateModeProperty() {
        return updateMode.getReadOnlyProperty();
    }

    /**
     * Sets the application's close behavior preference.
     * 
     * @param behavior - The close behavior to set for the application (e.g.,
     *                 "tray",
     *                 "prompt", "exit").
     */
    public void setCloseBehavior(String behavior) {
        if (behavior == null || behavior.isBlank()) {
            behavior = "exit";
        }
        prefs.put(PREF_CLOSE_BEHAVIOR, behavior.trim().toLowerCase(Locale.ROOT));
    }

    /**
     * Checks if the first-run authentication setup is required based on stored
     * preferences.
     * 
     * @return boolean - True if the first-run authentication setup is required,
     *         false otherwise.
     */
    public boolean isFirstRunAuthSetupRequired() {
        return !authRepo.isFirstRunCompleted();
    }

    /**
     * Marks the first-run authentication setup as completed in the preferences
     * repository.
     */
    public void markFirstRunAuthSetupCompleted() {
        authRepo.setFirstRunCompleted(true);
    }

    /**
     * Retrieves the current platform authentication preferences from the
     * repository.
     * 
     * @return Map<String, String> - A map of platform keys to their configured
     *         browsers.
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
     * @param browser     - The browser to set for the specified platform.
     */
    public void setPlatformBrowser(String platformKey, String browser) {
        if (platformKey == null || platformKey.isBlank())
            return;
        Map<String, String> map = getPlatformBrowsers();
        map.put(platformKey.trim().toLowerCase(Locale.ROOT), normalizeBrowser(browser));
        setPlatformBrowsers(map);
    }

    /**
     * Retrieves the configured browser for a specific platform from the
     * authentication preferences.
     * 
     * @param platformKey - The key of the platform for which to retrieve the
     *                    browser.
     * @return String - The configured browser for the specified platform, or "none"
     *         if not set.
     */
    public String getPlatformBrowser(String platformKey) {
        if (platformKey == null || platformKey.isBlank())
            return BROWSER_NONE;
        Map<String, String> map = getPlatformBrowsers();
        return normalizeBrowser(map.get(platformKey.trim().toLowerCase(Locale.ROOT)));
    }

    /**
     * Clears all platform authentication preferences by setting their browsers to
     * "none".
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

    /**
     * Return whether the filter buttons should be displayed.
     * 
     * @return boolean - Whether the filter buttons should be displayed.
     */
    public boolean isShowFilters() {
        return prefs.getBoolean(PREF_SHOW_FILTERS, true);
    }

    /**
     * Define whether the filter buttons should be displayed.
     * 
     * @param show - Whether the filter buttons should be displayed.
     */
    public void setShowFilters(boolean show) {
        prefs.putBoolean(PREF_SHOW_FILTERS, show);
    }

    /**
     * Return whether the counters should be displayed.
     * 
     * @return boolean - Whether the counters should be displayed.
     */
    public boolean isShowCounters() {
        return prefs.getBoolean(PREF_SHOW_COUNTERS, true);
    }

    /**
     * Define whether the counters should be displayed.
     * 
     * @param show - Whether the counters should be displayed.
     */
    public void setShowCounters(boolean show) {
        prefs.putBoolean(PREF_SHOW_COUNTERS, show);
    }
}