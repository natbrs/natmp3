package org.natmp3.controller.services.preferences;

import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Helper class for managing application preferences such as supported languages and themes.
 */
public class PreferencesHelper {

    // Supported language and theme codes
    public static final String[] SUPPORTED_LANGUAGE_CODES = { "auto", "en", "pt", "es", "fr", "de", "ja", "ru", "zh" };
    public static final String[] SUPPORTED_THEME_CODES = { "system", "light", "dark" };

    /**
     * Checks whether a language code is one of the supported languages.
     * 
     * @param code - Lowercase language code
     * @return true if the application has translations for the language
     */
    public static boolean isSupportedLanguage(String code) {
        if (code == null) return false;
        String normalized = code.toLowerCase();
        for (String supported : SUPPORTED_LANGUAGE_CODES) {
            if (supported.equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Gets the default language code based on the system locale.
     * 
     * @return Lowercase language code of the default language
     */
    public static String getDefaultLanguage() {
        return "auto";
    }

    /**
     * Resolves the effective language code based on the given code and system settings.
     * If the code is "auto" or null, it returns the system's default language if supported, otherwise "en".
     * 
     * @param code - Language code, or "auto" to use the system default
     * @return Effective language code to be used by the application
     */
    public static String resolveEffectiveLanguage(String code) {
        if (code == null || code.equalsIgnoreCase("auto")) {
            String sysLang = Locale.getDefault().getLanguage().toLowerCase();
            return isSupportedLanguage(sysLang) ? sysLang : "en";
        }
        return code;
    }

    /**
     * Gets the language code corresponding to the given index in the supported languages array.
     * 
     * @param index - Index in the supported languages array
     * @return Lowercase language code, or "en" if the index is out of bounds
     */
    public static String languageCodeFromIndex(int index) {
        if (index >= 0 && index < SUPPORTED_LANGUAGE_CODES.length) {
            return SUPPORTED_LANGUAGE_CODES[index];
        }
        return "en";
    }

    /**
     * Gets the index of the given language code in the supported languages array.
     * 
     * @param code - Lowercase language code
     * @return Index of the language code, or 0 if not found
     */
    public static int languageIndexFromCode(String code) {
        if (code == null) return 0;
        String normalized = code.toLowerCase();
        for (int i = 0; i < SUPPORTED_LANGUAGE_CODES.length; i++) {
            if (SUPPORTED_LANGUAGE_CODES[i].equals(normalized)) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Gets the theme code corresponding to the given index in the supported themes array.
     * 
     * @param index - Index in the supported themes array
     * @return Theme code, or "system" if the index is out of bounds
     */
    public static String themeCodeFromIndex(int index) {
        if (index >= 0 && index < SUPPORTED_THEME_CODES.length) {
            return SUPPORTED_THEME_CODES[index];
        }
        return "system";
    }

    /**
     * Gets the index of the given theme code in the supported themes array.
     * 
     * @param code - Theme code
     * @return Index of the theme code, or 0 if not found
     */
    public static int themeIndexFromCode(String code) {
        if (code == null) return 0;
        String normalized = code.toLowerCase();
        for (int i = 0; i < SUPPORTED_THEME_CODES.length; i++) {
            if (SUPPORTED_THEME_CODES[i].equals(normalized)) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Safely retrieves a string value from a resource bundle, with a fallback if the key is missing or the value is blank.
     * 
     * @param bundle   - Resource bundle
     * @param key      - Key to look up
     * @param fallback - Fallback value if the key is missing or the value is blank
     * @return The value from the resource bundle, or the fallback if not available
     */
    public static String safeGet(ResourceBundle bundle, String key, String fallback) {
        try {
            if (bundle != null && bundle.containsKey(key)) {
                String value = bundle.getString(key);
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        } catch (Exception ignored) {}
        return fallback;
    }
}