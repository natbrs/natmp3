package com.example.controller.services.media;

import java.io.File;
import java.util.Comparator;

/*
 * MediaFileHelper provides utility methods for handling media files.
 */
public final class MediaFileHelper {
    public MediaFileHelper() {}

    /**
     * Finds the most recently modified file with the given extension in the specified directory
     * 
     * @param directory - Directory to search
     * @param extension - File extension to filter by
     */
    public static String findMostRecentFile(String directory, String extension) {
        File dir = new File(directory);
        if (!dir.exists() || !dir.isDirectory()) return null;
        File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith("." + extension.toLowerCase()));
        if (files == null || files.length == 0) return null;
        File newest = java.util.Arrays.stream(files)
            .max(Comparator.comparingLong(File::lastModified))
            .orElse(null);
        return (newest != null) ? newest.getAbsolutePath() : null;
    }

    /**
     * Extracts title from filename by removing path and extension
     * 
     * @param filePath - Full path to the media file
     * @return Title extracted from filename
     */
    public static String extractTitleFromFilename(String filePath) {
        if (filePath == null) return null;
        String name = new File(filePath).getName();
        int dot = name.lastIndexOf('.');
        return (dot > 0) ? name.substring(0, dot) : name;
    }

    /**
     * Checks if a ConversionEntry represents a failed conversion
     * 
     * @param entry - ConversionEntry object
     * @return true if entry indicates failure, false otherwise
     */
    public static void cleanupJsonFile(String jsonPath) {
        if (jsonPath == null || jsonPath.isBlank()) return;
        try { new File(jsonPath).delete(); } catch (Exception ignored) {}
    }

    /**
     * Gets file extension from file path
     * 
     * @param filePath - Path to the file
     * @return File extension or null if not found
     */
    public static String getFileExtension(String filePath) {
        if (filePath == null) return null;
        int dot = filePath.lastIndexOf('.');
        return (dot > 0 && dot < filePath.length() - 1) ? filePath.substring(dot + 1).toLowerCase() : null;
    }
}