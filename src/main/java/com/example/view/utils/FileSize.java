package com.example.view.utils;

import java.io.File;
import java.util.Locale;

public final class FileSize {
    private FileSize() {}

    public static String sizeForPath(String filePath) {
        if (filePath == null || filePath.isBlank()) return null;
        try {
            File f = new File(filePath);
            if (!f.exists() || !f.isFile()) return null;
            return humanReadable(f.length());
        } catch (Exception e) {
            return null;
        }
    }

    // Usa unidades decimais (base 1000) para bater com o explorador (ex.: 60,068,295 bytes -> 60.1 MB)
    public static String humanReadable(long bytes) {
        if (bytes < 1000) return bytes + " B";
        final String[] units = { "KB", "MB", "GB", "TB" };
        double v = bytes / 1000.0;
        int i = 0;
        while (v >= 1000.0 && i < units.length - 1) { v /= 1000.0; i++; }
        return String.format(Locale.getDefault(), "%.1f %s", v, units[i]);
    }
}