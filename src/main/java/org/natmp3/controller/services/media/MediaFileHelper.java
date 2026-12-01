package org.natmp3.controller.services.media;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.model.ConversionTask;

/*
 * MediaFileHelper provides utility methods for handling media files.
 */
public final class MediaFileHelper {
    private static String outputPath;
    private static final ConcurrentHashMap<String, Object> MEDIA_MUTATION_LOCKS = new ConcurrentHashMap<>();
    private static final Pattern RUN_TOKEN_SUFFIX = Pattern.compile(".*_(\\d{10,})$");

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private MediaFileHelper() {
    }

    /**
     * Finds the most recently modified file with the given extension in the
     * specified directory
     * 
     * @param directory - Directory to search
     * @param extension - File extension to filter by
     */
    public static String findMostRecentFile(String directory, String extension) {
        File dir = new File(directory);
        if (!dir.exists() || !dir.isDirectory())
            return null;
        File[] files = dir.listFiles((d, name) -> name.toLowerCase().endsWith("." + extension.toLowerCase()));
        if (files == null || files.length == 0)
            return null;
        File newest = Arrays.stream(files)
                .max(Comparator.comparingLong(File::lastModified))
                .orElse(null);
        return (newest != null) ? newest.getAbsolutePath() : null;
    }

    /**
     * Extracts the run token that makes generated file names unique
     * ("..._<runToken>.<ext>").
     *
     * @param fileName - A file name, with or without extension
     * @return The run token, or null if the name does not carry one
     */
    public static String extractRunToken(String fileName) {
        if (fileName == null)
            return null;
        String base = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
        Matcher m = RUN_TOKEN_SUFFIX.matcher(base);
        return m.matches() ? m.group(1) : null;
    }

    /**
     * Finds the real file of the same conversion run: same folder, same run token,
     * same extension.
     * Immune to differences in special characters of the title and to other
     * conversions of the
     * same video.
     *
     * @param brokenFile - The path stored in the entry (may not exist as written)
     * @return The real file, or null if the name has no run token or no file
     *         matches
     */
    public static File findByRunToken(File brokenFile) {
        if (brokenFile == null)
            return null;
        File dir = brokenFile.getParentFile();
        if (dir == null || !dir.isDirectory())
            return null;

        String name = brokenFile.getName();
        String token = extractRunToken(name);
        if (token == null)
            return null;

        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot).toLowerCase(Locale.ROOT) : "";
        String suffix = ("_" + token + ext).toLowerCase(Locale.ROOT);

        File[] files = dir.listFiles();
        if (files == null)
            return null;
        for (File f : files) {
            if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(suffix)) {
                return f;
            }
        }
        return null;
    }

    /**
     * Extracts title from filename by removing path and extension
     * 
     * @param filePath - Full path to the media file
     * @return Title extracted from filename
     */
    public static String extractTitleFromFilename(String filePath) {
        if (filePath == null)
            return null;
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
        if (jsonPath == null || jsonPath.isBlank())
            return;
        try {
            new File(jsonPath).delete();
        } catch (Exception ignored) {
        }
    }

    /**
     * Gets file extension from file path
     * 
     * @param filePath - Path to the file
     * @return File extension or null if not found
     */
    public static String getFileExtension(String filePath) {
        if (filePath == null)
            return null;
        int dot = filePath.lastIndexOf('.');
        return (dot > 0 && dot < filePath.length() - 1) ? filePath.substring(dot + 1).toLowerCase() : null;
    }

    /**
     * Returns a stable lock object for serializing ffmpeg-based writes to the same
     * media file.
     * 
     * @param filePath - The path of the media file to lock
     * @return A lock object for synchronizing access to the media file
     */
    public static Object getMediaMutationLock(String filePath) {
        String key = filePath != null ? new File(filePath).getAbsolutePath().toLowerCase() : "";
        return MEDIA_MUTATION_LOCKS.computeIfAbsent(key, ignored -> new Object());
    }

    /**
     * Waits until the file exists, has content, and can be opened for read/write.
     * 
     * @param file     - The file to check
     * @param attempts - Number of attempts to check
     * @param delayMs  - Delay between attempts in milliseconds
     * @return true if the file is writable, false otherwise
     */
    public static boolean waitUntilWritable(File file, int attempts, long delayMs) {
        if (file == null)
            return false;
        for (int i = 0; i < attempts; i++) {
            if (file.exists() && file.isFile() && file.length() > 0) {
                try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
                    return true;
                } catch (IOException ignored) {
                }
            }

            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    /**
     * Replaces the target file with the source file, retrying to survive transient
     * Windows locks.
     * 
     * @param source   - The source file path
     * @param target   - The target file path
     * @param attempts - Number of attempts to try
     * @param delayMs  - Delay between attempts in milliseconds
     * @throws IOException          - If the operation fails after all attempts
     * @throws InterruptedException - If the thread is interrupted during sleep
     */
    public static void replaceFileWithRetry(Path source, Path target, int attempts, long delayMs)
            throws IOException, InterruptedException {
        IOException last = null;
        for (int i = 0; i < attempts; i++) {
            try {
                File targetFile = target != null ? target.toFile() : null;
                if (targetFile != null && targetFile.exists() && !waitUntilWritable(targetFile, 1, 0)) {
                    Thread.sleep(delayMs);
                    continue;
                }
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
                return;
            } catch (IOException e) {
                last = e;
                Thread.sleep(delayMs);
            }
        }
        if (last != null) {
            throw last;
        }
    }

    /**
     * Resolves the real file of an entry whose stored path does not exist as
     * written (special
     * characters, encoding differences). Single source of truth for every caller.
     *
     * @param brokenFile    - The path stored in the entry
     * @param expectedTitle - The entry title, used only for legacy names without a
     *                      run token
     * @return The real file, or brokenFile itself when nothing can be matched
     *         safely
     */
    public static File resolveRealFile(File brokenFile, String expectedTitle) {
        if (brokenFile == null)
            return null;
        if (brokenFile.isFile())
            return brokenFile;

        File byToken = findByRunToken(brokenFile);
        if (byToken != null)
            return byToken;

        // The name carries a token but no file of that run exists: never guess by
        // title, as other conversions of the same video share it
        if (extractRunToken(brokenFile.getName()) != null)
            return brokenFile;

        try {
            File dir = brokenFile.getParentFile();
            if (dir == null || !dir.isDirectory())
                return brokenFile;

            String brokenLower = brokenFile.getName().toLowerCase(Locale.ROOT);
            String ext = brokenLower.contains(".") ? brokenLower.substring(brokenLower.lastIndexOf('.')) : "";

            String cleanTarget = normalizeForResolve(expectedTitle);
            if (cleanTarget.length() <= 2)
                return brokenFile;

            File[] files = dir.listFiles();
            if (files == null)
                return brokenFile;

            File best = null;
            double bestScore = 0.0;
            boolean ambiguous = false;

            for (File f : files) {
                if (!f.isFile())
                    continue;
                String name = f.getName().toLowerCase(Locale.ROOT);
                if (!ext.isEmpty() && !name.endsWith(ext))
                    continue;

                String stem = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
                String cleanDisk = normalizeForResolve(stem);
                if (cleanDisk.isBlank())
                    continue;

                boolean contained = cleanTarget.length() > 4
                        ? cleanDisk.contains(cleanTarget) || cleanTarget.contains(cleanDisk)
                        : cleanDisk.equals(cleanTarget);
                double score = contained ? 1.0 : calculateJaccardSimilarity(cleanTarget, cleanDisk);
                if (score < 0.82)
                    continue;

                if (score > bestScore) {
                    best = f;
                    bestScore = score;
                    ambiguous = false;
                } else if (score == bestScore) {
                    ambiguous = true;
                }
            }
            return (best != null && !ambiguous) ? best : brokenFile;
        } catch (Exception e) {
            return brokenFile;
        }
    }

    /**
     * Normalizes a value for file resolution.
     * 
     * @param value - The value to normalize
     * @return The normalized value
     */
    private static String normalizeForResolve(String value) {
        if (value == null)
            return "";
        return value.replaceAll("(?i)[_-]?\\d+\\s*kbps", "")
                .replaceAll("[^\\p{L}\\p{N}]", "")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Returns true when a file is currently locked by another process on Windows or
     * macOS.
     * 
     * @param file - The file to check
     * @return true if the file is locked, false otherwise
     */
    public static boolean isLockedOnWindowsMac(File file) {
        if (file == null || !file.exists() || !file.isFile())
            return false;
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win") && !os.contains("mac"))
            return false;

        boolean lockDetected = false;
        try (RandomAccessFile raf = new RandomAccessFile(file, "rw");
                FileChannel channel = raf.getChannel()) {
            try (FileLock lock = channel.tryLock()) {
                if (lock == null) {
                    lockDetected = true;
                }
            }
        } catch (Exception ex) {
            lockDetected = true;
        }

        if (!lockDetected) {
            File testBak = new File(file.getParentFile(),
                    "locktest_" + System.currentTimeMillis() + "_" + file.getName());
            if (file.renameTo(testBak)) {
                testBak.renameTo(file);
            } else {
                lockDetected = true;
            }
        }
        return lockDetected;
    }

    /**
     * Resolves the real file for a ConversionEntry, using the supplied fallback
     * resolver when the
     * stored path does not exist (e.g., special-character encoding issues on
     * Windows).
     * Updates entry.filePath in-place when a resolved file is found.
     *
     * @param entry            - The ConversionEntry whose file should be resolved
     * @param fallbackResolver - Optional BiFunction(brokenFile, title) → resolved
     *                         file; may be null
     * @return The resolved File, or the raw File from entry.getFilePath() if
     *         resolution fails
     */
    public static File resolveEntryFile(
            ConversionEntry entry,
            BiFunction<File, String, File> fallbackResolver) {
        if (entry == null || entry.getFilePath() == null || entry.getFilePath().isBlank())
            return null;
        File f = new File(entry.getFilePath());
        if (!f.exists() && fallbackResolver != null) {
            File resolved = fallbackResolver.apply(f, entry.getTitle());
            if (resolved != null && resolved.exists()) {
                entry.setFilePath(resolved.getAbsolutePath());
                return resolved;
            }
        }
        return f;
    }

    /**
     * Cleans up temporary sidecar files (.jpg, .webp, .png, .image, .ytdl, .part)
     * associated with a media file.
     * 
     * @param mediaPath - Path to the media file (e.g., .mp3, .mp4)
     */
    public static void cleanupTempSidecarsOnly(String mediaPath) {
        if (mediaPath == null || mediaPath.isBlank())
            return;
        try {
            String base = mediaPath.replaceAll("\\.[^.]+$", "");
            deleteQuietly(new File(base + ".image"));
            deleteQuietly(new File(base + ".ytdl"));
            deleteQuietly(new File(base + ".part"));
        } catch (Exception ignored) {
        }
    }

    /**
     * Deletes thumbnail sidecar images (.jpg/.jpeg/.webp/.png) next to a media
     * file.
     * 
     * @param mediaPath - Path to the media file
     */
    public static void deleteThumbnailSidecars(String mediaPath) {
        if (mediaPath == null || mediaPath.isBlank())
            return;
        String base = mediaPath.replaceAll("\\.[^.]+$", "");
        String[] exts = { ".jpg", ".jpeg", ".webp", ".png", ".image" };
        for (String ext : exts) {
            deleteQuietly(new File(base + ext));
        }
        try {
            File media = new File(mediaPath);
            File dir = media.getParentFile();
            if (dir == null || !dir.isDirectory())
                return;
            String target = normalizeSidecarName(media.getName().replaceAll("\\.[^.]+$", ""));
            if (target.isEmpty())
                return;
            File[] candidates = dir.listFiles((d, name) -> {
                String lower = name.toLowerCase();
                for (String ext : exts) {
                    if (lower.endsWith(ext))
                        return true;
                }
                return false;
            });
            if (candidates == null)
                return;
            for (File c : candidates) {
                String n = c.getName().replaceAll("\\.[^.]+$", "");
                if (normalizeSidecarName(n).equals(target)) {
                    deleteQuietly(c);
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Normalizes a sidecar file name by removing non-alphanumeric characters and
     * converting to lowercase.
     * 
     * @param name - The original sidecar file name
     * @return The normalized sidecar file name
     */
    private static String normalizeSidecarName(String name) {
        return name == null ? "" : name.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
    }

    /**
     * Extracts the playlist title from a given URL using yt-dlp.
     * 
     * @param playlistUrl - The URL of the playlist
     * @return The extracted playlist title, or null if extraction fails
     */
    private static void deleteQuietly(File f) {
        try {
            if (f != null && f.exists() && f.isFile()) {
                if (!f.delete()) {
                    new Thread(() -> {
                        try {
                            Thread.sleep(500);
                            if (f.exists())
                                f.delete();
                        } catch (Exception ignored) {
                        }
                    }).start();
                }
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Cleans up temporary files associated with a specific run token.
     * 
     * @param runToken - The run token identifying temporary files to clean up.
     */
    public static void cleanupTempRunTokenArtifacts(String runToken) {
        if (runToken == null || runToken.isBlank())
            return;
        try {
            File dir = new File(outputPath);
            if (!dir.isDirectory())
                return;

            File[] files = dir.listFiles((d, name) -> {
                if (name == null || !name.contains(runToken))
                    return false;
                String lower = name.toLowerCase();
                return lower.endsWith(".ytdl")
                        || lower.endsWith(".part")
                        || lower.endsWith(".image");
            });
            if (files == null)
                return;
            for (File f : files) {
                ConversionTask.safeDelete(f);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Returns true when the media file of a ConversionEntry is currently locked on
     * Windows or macOS.
     * 
     * No-op on non-Windows and non-macOS platforms (always returns false).
     *
     * @param entry            - The ConversionEntry to check
     * @param fallbackResolver - Optional BiFunction(brokenFile, title) → resolved
     *                         file; may be null
     * @return true if the file is locked on Windows or macOS, false otherwise
     */
    public static boolean isEntryLockedOnWindowsMac(
            ConversionEntry entry,
            BiFunction<File, String, File> fallbackResolver) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win") && !os.contains("mac"))
            return false;
        File f = resolveEntryFile(entry, fallbackResolver);
        return isLockedOnWindowsMac(f);
    }

    /**
     * Calculates the Jaccard similarity between two strings based on character
     * sets.
     * 
     * @param str1 - The first string to compare
     * @param str2 - The second string to compare
     * @return A double value representing the Jaccard similarity between the two
     *         strings
     */
    public static double calculateJaccardSimilarity(String str1, String str2) {
        if (str1 == null || str2 == null)
            return 0.0;
        if (str1.equals(str2))
            return 1.0;

        int matchingChars = 0;
        int minLength = Math.min(str1.length(), str2.length());
        if (minLength == 0)
            return 0.0;

        for (int i = 0; i < minLength; i++) {
            if (str1.charAt(i) == str2.charAt(i)) {
                matchingChars++;
            }
        }
        return (double) matchingChars / minLength;
    }
}