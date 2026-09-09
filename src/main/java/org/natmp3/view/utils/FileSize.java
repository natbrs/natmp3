package org.natmp3.view.utils;

import java.io.File;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.natmp3.controller.services.media.MediaFileHelper;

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
            String targetExt = brokenLower.contains(".") ? brokenLower.substring(brokenLower.lastIndexOf('.')) : ".mp3";

            String cleanTarget = expectedTitle != null 
                    ? expectedTitle.replaceAll("(?i)[_-]?\\d+\\s*kbps", "").replaceAll("[^\\p{L}\\p{N}]", "").toLowerCase(Locale.ROOT) 
                    : "";

            File[] filesInDir = parentDir.listFiles();
            if (filesInDir == null) return brokenFile;

            File bestCandidate = null;
            double maxSimilarity = 0.0;

            for (File diskFile : filesInDir) {
                if (!diskFile.isFile()) continue;
                String diskNameLower = diskFile.getName().toLowerCase(Locale.ROOT);
                if (!targetExt.isBlank() && !diskNameLower.endsWith(targetExt)) continue;
                String diskBaseName = diskNameLower.contains(".") ? diskNameLower.substring(0, diskNameLower.lastIndexOf('.')) : diskNameLower;
                String diskWithoutQuality = diskBaseName.replaceAll("(?i)[_-]?\\d+\\s*kbps", "");
                String cleanDiskName = diskWithoutQuality.replaceAll("[^\\p{L}\\p{N}]", "");

                if (cleanTarget.isBlank() || cleanTarget.length() <= 2 || cleanDiskName.isBlank()) {
                    if (diskFile.length() > 0) return diskFile;
                    continue;
                }

                boolean isMatch = cleanTarget.length() > 4 
                        ? cleanDiskName.contains(cleanTarget) || cleanTarget.contains(cleanDiskName) 
                        : cleanDiskName.equals(cleanTarget);

                if (isMatch) {
                    return diskFile;
                }

                double similarity = MediaFileHelper.calculateJaccardSimilarity(cleanTarget, cleanDiskName);
                if (similarity > 0.60 && similarity > maxSimilarity) {
                    maxSimilarity = similarity;
                    bestCandidate = diskFile;
                }
            }
            if (bestCandidate != null) {
                return bestCandidate;
            }
        } catch (Exception ignored) {}
        return brokenFile;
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