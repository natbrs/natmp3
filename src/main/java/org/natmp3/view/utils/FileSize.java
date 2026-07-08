package org.natmp3.view.utils;

import java.io.File;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/*
 * Utility class for handling file size formatting and retrieval.
 */
public final class FileSize {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private FileSize() {}


    /**
     * Returns a human-readable file size for the given file path.
     * 
     * FIY: Keep logic out of ConversionEntry, it's simple data.
     * 
     * @param filePath - The path of the file for which to get the size.
     * @return A human-readable string representing the size of the file.
     */
    public static String getFileSize(String filePath) {
        return getFileSize(filePath, null);
    }

    /**
     * Returns a human-readable file size with fallback resolution for paths that can be
     * garbled by Windows filename encoding in persisted history.
     * 
     * @param filePath - The path of the file for which to get the size.
     * @param expectedTitle - The expected title of the file, used for fallback resolution.
     * @return A human-readable string representing the size of the file.
     */
    public static String getFileSize(String filePath, String expectedTitle) {
        if (filePath == null || filePath.isBlank()) return null;
        try {
            File f = new File(filePath);
            if ((!f.exists() || !f.isFile())) {
                f = resolveRealFileFallback(f, expectedTitle);
            }
            if (!f.exists() || !f.isFile()) return null;
            return humanReadable(f.length());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Returns a human-readable file size for the given file path. 
     * 
     * @param filePath The path of the file for which to get the size.
     * @return null 
     */
    public static String sizeForPath(String filePath) {
        return getFileSize(filePath, null);
    }

    /**
     * Attempts to resolve the real file path for a potentially broken file path, using the expected title as a fallback.
     * 
     * @param brokenFile The potentially broken file.
     * @param expectedTitle The expected title of the file, used for fallback resolution.
     * @return The resolved file, or the original broken file if resolution fails.
     */
    private static File resolveRealFileFallback(File brokenFile, String expectedTitle) {
        if (brokenFile == null) return null;
        try {
            File parentDir = brokenFile.getParentFile();
            if (parentDir == null || !parentDir.exists()) return brokenFile;

            String brokenName = brokenFile.getName();
            String brokenLower = brokenName.toLowerCase(Locale.ROOT);
            String targetExt = brokenLower.contains(".")
                ? brokenLower.substring(brokenLower.lastIndexOf('.'))
                : ".mp3";

            String targetBase = brokenLower.contains(".")
                ? brokenLower.substring(0, brokenLower.lastIndexOf('.'))
                : brokenLower;

            Matcher idRun = Pattern.compile(".*_([A-Za-z0-9_-]{11})_(\\d{10,})$").matcher(targetBase);
            String targetVideoId = idRun.matches() ? idRun.group(1).toLowerCase(Locale.ROOT) : null;
            String targetRunToken = idRun.matches() ? idRun.group(2) : null;

            String cleanTarget = expectedTitle != null
                ? expectedTitle.replaceAll("(?i)[_-]?\\d+\\s*kbps", "")
                    .replaceAll("[^\\p{L}\\p{N}]", "")
                    .toLowerCase(Locale.ROOT)
                : "";

            File[] filesInDir = parentDir.listFiles();
            if (filesInDir == null) return brokenFile;

            for (File diskFile : filesInDir) {
                if (!diskFile.isFile()) continue;

                String diskNameLower = diskFile.getName().toLowerCase(Locale.ROOT);
                if (!diskNameLower.endsWith(targetExt)) continue;

                if (targetVideoId != null
                    && targetRunToken != null
                    && diskNameLower.contains("_" + targetVideoId + "_")
                    && diskNameLower.endsWith("_" + targetRunToken + targetExt)) {
                    return diskFile;
                }

                String diskBaseName = diskNameLower.contains(".")
                    ? diskNameLower.substring(0, diskNameLower.lastIndexOf('.'))
                    : diskNameLower;
                String diskWithoutQuality = diskBaseName.replaceAll("(?i)[_-]?\\d+\\s*kbps", "");
                String cleanDiskName = diskWithoutQuality.replaceAll("[^\\p{L}\\p{N}]", "");

                if (cleanTarget.isBlank() || cleanTarget.length() <= 2 || cleanDiskName.isBlank()) {
                    continue;
                }

                boolean isMatch = cleanTarget.length() > 4
                    ? cleanDiskName.contains(cleanTarget) || cleanTarget.contains(cleanDiskName)
                    : cleanDiskName.equals(cleanTarget);

                if (isMatch || calculateJaccardSimilarity(cleanTarget, cleanDiskName) > 0.82) {
                    return diskFile;
                }
            }
        } catch (Exception ignored) {
            // Keep original path when fallback resolution fails.
        }
        return brokenFile;
    }

    /**
     * Calculates the Jaccard similarity between two strings, which is a measure of how similar the two strings are.
     * 
     * @param str1 - The first string to compare.
     * @param str2 - The second string to compare.
     * @return A double value representing the Jaccard similarity between the two strings.
     */
    private static double calculateJaccardSimilarity(String str1, String str2) {
        if (str1 == null || str2 == null) return 0.0;
        if (str1.equals(str2)) return 1.0;

        int matchingChars = 0;
        int minLength = Math.min(str1.length(), str2.length());
        if (minLength == 0) return 0.0;

        for (int i = 0; i < minLength; i++) {
            if (str1.charAt(i) == str2.charAt(i)) {
                matchingChars++;
            }
        }
        return (double) matchingChars / minLength;
    }

    /**
     * Converts a byte size into a human-readable string with appropriate units (B, KB, MB, GB, TB).
     * 
     * @param bytes - The size in bytes to be converted.
     * @return A human-readable string representing the size with appropriate units.
     */
    public static String humanReadable(long bytes) {
        if (bytes < 1000) return bytes + " B";
        final String[] units = { "KB", "MB", "GB", "TB" };
        double v = bytes / 1000.0;
        int i = 0;
        while (v >= 1000.0 && i < units.length - 1) { v /= 1000.0; i++; }
        return String.format(Locale.getDefault(), "%.1f %s", v, units[i]);
    }
}