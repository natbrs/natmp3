package org.natmp3.controller.services.conversion;

import org.natmp3.controller.models.ConversionEntry;

import java.net.URI;
import java.util.List;

/*
 * ConversionDuplicator checks for duplicate conversion entries in history.
 */
public class ConversionDuplicator {

    /**
     * Checks if a given URL and format combination is a duplicate in the conversion
     * history
     * 
     * @param history - List of ConversionEntry objects representing conversion
     *                history
     * @param url     - URL to check
     * @param format  - Desired format (e.g., "mp3", "mp4")
     * @return true if duplicate found, false otherwise
     */
    public boolean isDuplicate(List<ConversionEntry> history, String url, String format) {
        String normalizedUrl = normalizeUrlForComparison(url);
        for (ConversionEntry entry : history) {
            String entryUrl = normalizeUrlForComparison(entry.getYoutubeUrl());
            if (!normalizedUrl.equals(entryUrl))
                continue;

            String entryFormat = detectFormatFromEntry(entry);
            if (!sameFormat(format, entryFormat))
                continue;

            if (isFailedEntry(entry))
                continue;
            return true;
        }
        return false;
    }

    /**
     * Checks if a given URL, format, and quality combination is a duplicate in the
     * conversion history
     * 
     * @param history - List of ConversionEntry objects representing conversion
     *                history
     * @param url     - URL to check
     * @param format  - Desired format (e.g., "mp3", "mp4")
     * @param quality - Desired quality (e.g., "best", "128k")
     * @return true if duplicate found, false otherwise
     */
    public boolean isDuplicate(List<ConversionEntry> history, String url, String format, String quality) {
        String normalizedUrl = normalizeUrlForComparison(url);
        String wantedQ = normalizeQuality(quality);
        for (ConversionEntry entry : history) {
            String entryUrl = normalizeUrlForComparison(entry.getYoutubeUrl());
            if (!normalizedUrl.equals(entryUrl))
                continue;

            String entryFormat = detectFormatFromEntry(entry);
            if (!sameFormat(format, entryFormat))
                continue;

            String entryQ = normalizeQuality(entry.getQuality());
            if (!equalsIgnoreCaseSafe(wantedQ, entryQ))
                continue;

            if (!isFailedEntry(entry))
                return true;
        }
        return false;
    }

    /**
     * Normalizes quality string for comparison
     * 
     * @param q - Quality string
     * @return Normalized quality string
     */
    private String normalizeQuality(String q) {
        if (q == null || q.isBlank())
            return "default";
        String v = q.trim().toLowerCase();

        // Remove "+" from resolutions: "1080p+" -> "1080p"
        v = v.replaceAll("(\\d{3,4})p\\s*\\+$", "$1p");

        // Normalize whitespace
        v = v.replaceAll("\\s+", " ");

        // If "default", return "default"
        if (v.equals("default"))
            return "default";

        return v;
    }

    /**
     * Compares two strings for equality, handling nulls safely
     * 
     * @param a - first string
     * @param b - second string
     * @return true if strings are equal ignoring case, false otherwise
     */
    private boolean equalsIgnoreCaseSafe(String a, String b) {
        if (a == null && b == null)
            return true;
        if (a == null || b == null)
            return false;
        return a.equalsIgnoreCase(b);
    }

    /**
     * Extracts title from history for a given URL
     * 
     * @param history - List of ConversionEntry objects representing conversion
     *                history
     * @param url     - URL to check
     * @return Title if found, null otherwise
     */
    public String extractTitleFromUrl(List<ConversionEntry> history, String url) {
        String normalizedUrl = normalizeUrlForComparison(url);
        for (ConversionEntry entry : history) {
            String entryUrl = normalizeUrlForComparison(entry.getYoutubeUrl());
            if (normalizedUrl.equals(entryUrl) && entry.getTitle() != null && !entry.getTitle().isEmpty()) {
                if (!entry.getTitle().startsWith("Error:") && !entry.getTitle().startsWith("Error:")) {
                    return entry.getTitle();
                }
            }
        }
        return null;
    }

    /**
     * Normalizes URL for comparison by removing extraneous parameters
     * 
     * @param url - URL to normalize
     * @return Normalized URL
     */
    public String normalizeUrlForComparison(String url) {
        if (url == null)
            return "";
        String s = url.trim();
        try {
            URI u = new URI(s);
            String host = (u.getHost() != null ? u.getHost().toLowerCase() : "");
            String path = (u.getPath() != null ? u.getPath() : "");
            if (host.startsWith("www."))
                host = host.substring(4);
            if (host.startsWith("m."))
                host = host.substring(2);

            // Normalize youtu.be to watch?v=ID and remove common parameters
            if (host.contains("youtube.com") || host.contains("youtu.be")) {
                String normalized = s.toLowerCase();
                if (normalized.contains("youtu.be/")) {
                    String videoId = normalized.substring(normalized.lastIndexOf('/') + 1);
                    int q = videoId.indexOf('?');
                    if (q != -1)
                        videoId = videoId.substring(0, q);
                    normalized = "https://www.youtube.com/watch?v=" + videoId;
                }
                normalized = normalized.replaceAll("[&?]t=\\d+", "");
                normalized = normalized.replaceAll("[&?]feature=[^&]*", "");
                int listIdx = normalized.indexOf("list=");
                if (listIdx != -1) {
                    int sep = normalized.indexOf('&', listIdx);
                    normalized = sep != -1 ? normalized.substring(0, listIdx - 1)
                            : normalized.substring(0, listIdx - 6);
                }
                int hash = normalized.indexOf('#');
                if (hash != -1)
                    normalized = normalized.substring(0, hash);
                if (normalized.endsWith("/"))
                    normalized = normalized.substring(0, normalized.length() - 1);
                return normalized;
            }

            // SoundCloud and others: remove query and fragment, trailing slash
            String base = "https://" + host + (path != null ? path : "");
            if (base.endsWith("/"))
                base = base.substring(0, base.length() - 1);
            return base;
        } catch (Exception ignore) {
            String normalized = s.toLowerCase();
            int qm = normalized.indexOf('?');
            if (qm != -1)
                normalized = normalized.substring(0, qm);
            int hash = normalized.indexOf('#');
            if (hash != -1)
                normalized = normalized.substring(0, hash);
            if (normalized.endsWith("/"))
                normalized = normalized.substring(0, normalized.length() - 1);
            return normalized;
        }
    }

    /**
     * Detects format from ConversionEntry based on file extension or title hints
     * 
     * @param entry - ConversionEntry object
     * @return Detected format (e.g., "mp3", "mp4")
     */
    public static String detectFormatFromEntry(ConversionEntry entry) {
        String filePath = entry.getFilePath();
        if (filePath != null && !filePath.isEmpty()) {
            int dot = filePath.lastIndexOf('.');
            if (dot > 0 && dot < filePath.length() - 1) {
                return filePath.substring(dot + 1).toLowerCase();
            }
        }
        String title = entry.getTitle();
        if (title != null) {
            String lowerTitle = title.toLowerCase();
            if (lowerTitle.contains("mp4"))
                return "mp4";
            if (lowerTitle.contains("mkv"))
                return "mkv";
            if (lowerTitle.contains("avi"))
                return "avi";
            if (lowerTitle.contains("mov"))
                return "mov";
            if (lowerTitle.contains("wav"))
                return "wav";
            if (lowerTitle.contains("flac"))
                return "flac";
            if (lowerTitle.contains("aac"))
                return "aac";
        }
        return "mp3";
    }

    /**
     * Checks if a ConversionEntry represents a failed conversion
     * 
     * @param entry - ConversionEntry object
     * @return true if entry indicates failure, false otherwise
     */
    private boolean isFailedEntry(ConversionEntry entry) {
        if (entry.hasError()) {
            return true;
        }
        if (!entry.isCompleted()) {
            return false;
        }
        String title = entry.getTitle();
        return title != null && (title.startsWith("Error:") || title.startsWith("Erro:") || title.startsWith("ERROR:"));
    }

    /**
     * Checks duplicate excluding a specific entry (e.g., the failed one being
     * retried)
     */
    public boolean isDuplicateExcludingEntry(List<ConversionEntry> history, ConversionEntry exclude,
            String url, String format, String quality) {
        String normalizedUrl = normalizeUrlForComparison(url);
        String wantedQ = normalizeQuality(quality);
        for (ConversionEntry entry : history) {
            if (entry == exclude)
                continue;

            String entryUrl = normalizeUrlForComparison(entry.getYoutubeUrl());
            if (!normalizedUrl.equals(entryUrl))
                continue;

            String entryFormat = detectFormatFromEntry(entry);
            if (!sameFormat(format, entryFormat))
                continue;

            String entryQ = normalizeQuality(entry.getQuality());
            if (!equalsIgnoreCaseSafe(wantedQ, entryQ))
                continue;

            if (!isFailedEntry(entry))
                return true;
        }
        return false;
    }

    /**
     * Checks if the requested format and existing format are considered the same.
     *
     * @param requested - The requested format.
     * @param existing  - The existing format.
     * @return true if the formats are considered the same, false otherwise.
     */
    private static boolean sameFormat(String requested, String existing) {
        return requested != null && existing != null
                && (requested.equalsIgnoreCase(existing)
                        || ("aac".equalsIgnoreCase(requested) && "m4a".equalsIgnoreCase(existing)));
    }
}