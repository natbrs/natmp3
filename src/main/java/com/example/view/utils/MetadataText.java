package com.example.view.utils;

import com.example.config.LanguageConfig;

/*
 * Utility class for handling metadata text.
 */
public final class MetadataText {
    /**
     * Private constructor to prevent instantiation.
     */
    private MetadataText() {}

    /*
     * Checks if the given string is considered "missing".
     * 
     * @param s the string to check
     * @return true if the string is null, empty, or equals "unknown" (case insensitive), false otherwise
     */
    public static boolean isMissing(String s) {
        if (s == null) return true;
        String v = s.trim();
        if (v.isEmpty()) return true;
        if (v.equalsIgnoreCase("unknown")) return true; // legado
        try {
            String i18nUnknown = LanguageConfig.getInstance().getString("metadata.unknown");
            if (v.equalsIgnoreCase(i18nUnknown)) return true;
        } catch (Exception ignored) {}
        return false;
    }

    /**
     * Returns the given string or a localized "unknown" string if it is missing.
     * 
     * @param s the string to check
     * @return the original string if not missing, otherwise the localized "unknown" string
     */
    public static String textOrUnknown(String s) {
        String unknown = LanguageConfig.getInstance().getString("metadata.unknown");
        return !isMissing(s) ? s : unknown;
    }
}