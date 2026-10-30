package org.natmp3.view.utils;

import java.io.File;
import java.util.Locale;

import org.natmp3.controller.services.media.MediaFileHelper;

/*
 * Utility class for handling file size formatting and retrieval.
 */
public final class FileSize {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private FileSize() {
    }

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
     * Returns a human-readable file size with fallback resolution for paths that
     * can be
     * garbled by Windows filename encoding in persisted history.
     * 
     * @param filePath      - The path of the file for which to get the size.
     * @param expectedTitle - The expected title of the file, used for fallback
     *                      resolution.
     * @return A human-readable string representing the size of the file.
     */
    public static String getFileSize(String filePath, String expectedTitle) {
        if (filePath == null || filePath.isBlank())
            return null;
        try {
            File f = new File(filePath);
            if ((!f.exists() || !f.isFile())) {
                f = MediaFileHelper.resolveRealFile(f, expectedTitle);
            }
            if (!f.exists() || !f.isFile())
                return null;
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
     * Converts a byte size into a human-readable string with appropriate units (B,
     * KB, MB, GB, TB).
     * 
     * @param bytes - The size in bytes to be converted.
     * @return A human-readable string representing the size with appropriate units.
     */
    public static String humanReadable(long bytes) {
        if (bytes < 1000)
            return bytes + " B";
        final String[] units = { "KB", "MB", "GB", "TB" };
        double v = bytes / 1000.0;
        int i = 0;
        while (v >= 1000.0 && i < units.length - 1) {
            v /= 1000.0;
            i++;
        }
        return String.format(Locale.getDefault(), "%.1f %s", v, units[i]);
    }
}