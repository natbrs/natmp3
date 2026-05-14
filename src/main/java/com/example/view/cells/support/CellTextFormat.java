package com.example.view.cells.support;

import com.example.view.utils.MetadataText;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure view-level text/format helpers for cells (no JavaFX, no side effects).
 */
public final class CellTextFormat {

    /**
     * Private constructor to prevent instantiation since this class only contains static utility methods.
     */
    private CellTextFormat() {}

    private static final Pattern BEST_PAREN = Pattern.compile("(?i)^best\\s*\\(([^)]+)\\)\\s*$");

    /**
     * Returns localized "Unknown" when the value is missing.
     * Delegates to {@link MetadataText#textOrUnknown(String)}.
     */
    public static String safeGet(String s) {
        return MetadataText.textOrUnknown(s);
    }

    /**
     * Trims and converts blank strings to null.
     * 
     * @param s - The input string to normalize.
     * @return The normalized string, or null if the input is null or blank.
     */
    public static String normalizeBlankToNull(String s) {
        if (s == null) return null;
        String v = s.trim();
        return v.isEmpty() ? null : v;
    }

    /**
     * Formats the quality string for display in the cell.
     *
     * Examples:
     * - "Best (320 kbps)" -> "320 kbps"
     * - "Best (1080p+)"   -> "1080p+"
     * - "Best 192 kbps"   -> "192 kbps"
     * - "1080p"           -> "1080p"
     * 
     * @param q - The original quality string to format.
     * @return The formatted quality string for display, or null if the input is null
     */
    public static String formatQualityForCell(String q) {
        if (q == null) return null;

        String trimmed = q.trim();
        if (trimmed.isEmpty()) return null;

        Matcher m = BEST_PAREN.matcher(trimmed);
        if (m.find()) {
            String inner = m.group(1);
            return inner != null ? inner.trim() : null;
        }

        if (trimmed.regionMatches(true, 0, "best", 0, 4)) {
            String rest = trimmed.substring(4).trim();
            return rest.isEmpty() ? null : rest;
        }

        return trimmed;
    }
}
