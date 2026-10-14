package org.natmp3.controller.storage;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import org.natmp3.model.BrowserSpec;

/**
 * Repository responsible only for persisting authentication preferences.
 */
public class AuthPreferencesRepository {

    private static final String KEY_FIRST_RUN_DONE = "auth.firstRunCompleted";
    private static final String KEY_PREFIX = "auth.browser.";
    private static final String KEY_CUSTOM_PREFIX = "auth.customBrowser.";

    /**
     * Array of supported platform keys for authentication preferences.
     */
    private static final String[] PLATFORM_KEYS = {
        "youtube", "tiktok", "vimeo", "soundcloud", "instagram", "facebook", "twitter"
    };

    private static final String DEFAULT_BROWSER = "none";
    private final File settingsFile;

    /**
     * Constructor for AuthPreferencesRepository. Initializes the settings file path.
     */
    public AuthPreferencesRepository() {
        this.settingsFile = resolveSettingsFile();
    }

    /**
     * Checks if the first-run authentication setup is completed based on stored preferences.
     * 
     * @return true if the first-run authentication setup is completed, false otherwise.
     */
    public boolean isFirstRunCompleted() {
        Properties p = load();
        return Boolean.parseBoolean(p.getProperty(KEY_FIRST_RUN_DONE, "false"));
    }

    /**
     * Sets the first-run authentication setup completion status in the stored preferences.
     * 
     * @param completed - true if the first-run authentication setup is completed, false otherwise.
     */
    public void setFirstRunCompleted(boolean completed) {
        Properties p = load();
        p.setProperty(KEY_FIRST_RUN_DONE, Boolean.toString(completed));
        save(p);
    }

    /**
     * Loads the preferred browsers for each supported platform from the stored preferences.
     * 
     * @return A map where the keys are platform keys and the values are the corresponding preferred browsers.
     */
    public Map<String, String> loadPlatformBrowsers() {
        Properties p = load();
        Map<String, String> map = new HashMap<>();
        for (String key : PLATFORM_KEYS) {
            String raw = p.getProperty(KEY_PREFIX + key, DEFAULT_BROWSER);
            map.put(key, normalizeBrowser(raw));
        }
        return map;
    }

    /**
     * Saves the preferred browsers for each supported platform to the stored preferences.
     * 
     * @param platformBrowsers A map where the keys are platform keys and the values are the corresponding preferred browsers.
     */
    public void savePlatformBrowsers(Map<String, String> platformBrowsers) {
        Properties p = load();
        for (String key : PLATFORM_KEYS) {
            String raw = platformBrowsers != null ? platformBrowsers.get(key) : null;
            p.setProperty(KEY_PREFIX + key, normalizeBrowser(raw));
        }
        save(p);
    }

    /**
     * Loads the custom browser profiles added by the user.
     * 
     * @return The stored custom browser values, in insertion order.
     */
    public List<String> loadCustomBrowsers() {
        Properties p = load();
        List<String> values = new ArrayList<>();
        for (int i = 0; p.getProperty(KEY_CUSTOM_PREFIX + i) != null; i++) {
            String value = p.getProperty(KEY_CUSTOM_PREFIX + i).trim();
            if (BrowserSpec.isCustom(value)) {
                values.add(value);
            }
        }
        return values;
    }

    /**
     * Replaces the stored custom browser profiles.
     * 
     * @param values - The custom browser values to store.
     */
    public void saveCustomBrowsers(List<String> values) {
        Properties p = load();
        for (String key : p.stringPropertyNames()) {
            if (key.startsWith(KEY_CUSTOM_PREFIX)) {
                p.remove(key);
            }
        }
        int index = 0;
        for (String value : values) {
            if (BrowserSpec.isCustom(value)) {
                p.setProperty(KEY_CUSTOM_PREFIX + index++, value.trim());
            }
        }
        save(p);
    }

    /**
     * Normalizes the browser name to a standard format. If the input is null or blank, it defaults to "none".
     * Custom profile values keep their path untouched.
     * 
     * @param browser The browser name to normalize.
     * @return The normalized browser name, or "none" if the input is null or blank.
     */
    public String normalizeBrowser(String browser) {
        if (browser == null || browser.isBlank()) return DEFAULT_BROWSER;
        if (BrowserSpec.isCustom(browser)) return browser.trim();
        String b = browser.trim().toLowerCase(Locale.ROOT);
        return switch (b) {
            case "chrome", "firefox", "safari", "brave", "edge", 
                 "opera", "vivaldi", "opera-gx", "librewolf", "arc", "chromium", 
                 "cookies_file", "none" -> b;
            default -> DEFAULT_BROWSER;
        };
    }

    /**
     * Loads the properties from the settings file. If the file does not exist, returns an empty Properties object.
     * 
     * @return Properties object containing the loaded preferences.
     */
    private Properties load() {
        Properties p = new Properties();
        if (!settingsFile.exists()) return p;
        try (FileInputStream in = new FileInputStream(settingsFile)) {
            p.load(in);
        } catch (IOException ignored) {}
        return p;
    }

    /**
     * Saves the given properties to the settings file. Creates the parent directories if they do not exist.
     * 
     * @param p - Properties object containing the preferences to save.
     */
    private void save(Properties p) {
        File parent = settingsFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (FileOutputStream out = new FileOutputStream(settingsFile)) {
            p.store(out, "NatMP3 auth preferences");
        } catch (IOException ignored) {}
    }

    /**
     * Resolves the settings file path for storing authentication preferences. 
     * The file is located in the user's home directory under ".natmp3/auth-preferences.properties".
     * 
     * @return File object representing the settings file path.
     */
    private File resolveSettingsFile() {
        String userHome = System.getProperty("user.home", System.getProperty("java.io.tmpdir"));
        File dir = new File(userHome, ".natmp3");
        return new File(dir, "auth-preferences.properties");
    }
}
