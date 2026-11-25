package org.natmp3.controller.storage;

import javafx.collections.ObservableList;
import javafx.application.Platform;
import javafx.scene.control.ListView;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CountDownLatch;

import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.controller.services.media.ThumbnailManager;

/**
 * HistoryService handles add/remove/delete operations and persistence for
 * conversion history.
 */
public class HistoryService {

    private static final long UNUSED_THUMB_MIN_AGE_MS = 2 * 60 * 1000L;

    private final ObservableList<ConversionEntry> history;
    private final ListView<ConversionEntry> historyListView;
    private final HistoryManager historyManager;

    /**
     * Constructor for HistoryService
     * 
     * @param history         - Observable conversion history
     * @param historyListView - ListView for refresh
     * @param historyManager  - Persistence manager
     */
    public HistoryService(ObservableList<ConversionEntry> history,
            ListView<ConversionEntry> historyListView,
            HistoryManager historyManager) {
        this.history = history;
        this.historyListView = historyListView;
        this.historyManager = historyManager;
    }

    /**
     * Utility to run a task on the JavaFX Application Thread and wait for
     * completion.
     * 
     * @param action - The Runnable task to execute on the FX thread
     */
    private void runOnFxAndWait(Runnable action) {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Delete selected entries and their files.
     * 
     * @param entries - Entries to delete
     */
    public void deleteEntries(List<ConversionEntry> entries) {
        if (entries == null || entries.isEmpty())
            return;
        for (ConversionEntry e : entries) {
            deleteMediaFileOf(e);
        }
        deleteThumbnailsOf(entries);
        runOnFxAndWait(() -> {
            history.removeAll(entries);
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Deletes the media file associated with the given conversion entry.
     * 
     * @param e - The conversion entry whose media file should be deleted.
     */
    private void deleteMediaFileOf(ConversionEntry e) {
        try {
            String fp = e.getFilePath();
            if (fp == null || fp.isBlank())
                return;
            File f = new File(fp);
            if (!f.exists()) {
                f = resolveRealFileFallback(f, e.getTitle());
            }
            if (f.exists() && f.isFile() && !f.delete()) {
                try {
                    Files.delete(f.toPath());
                } catch (Exception ignore) {
                }
            }
        } catch (Exception ignore) {
        }
    }

    /**
     * Delete all files and clear entire history.
     */
    public void deleteAllFilesAndClearHistory() {
        List<ConversionEntry> completed = new ArrayList<>();
        runOnFxAndWait(() -> {
            for (ConversionEntry e : history) {
                if (e.isCompleted())
                    completed.add(e);
            }
        });
        for (ConversionEntry e : completed) {
            deleteMediaFileOf(e);
        }
        deleteThumbnailsOf(completed);
        runOnFxAndWait(() -> {
            history.removeAll(completed);
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Deletes the managed thumbnails of the removed entries, unless a remaining
     * entry uses the
     * same file.
     * 
     * @param removed - The list of conversion entries that have been removed and
     *                whose thumbnails should be deleted if not used by remaining
     *                entries
     */
    private void deleteThumbnailsOf(List<ConversionEntry> removed) {
        Set<ConversionEntry> removedSet = new HashSet<>(removed);
        Set<Path> stillUsed = new HashSet<>();
        runOnFxAndWait(() -> {
            for (ConversionEntry e : history) {
                if (!removedSet.contains(e)) {
                    addPath(stillUsed, e.getThumbnail());
                }
            }
        });
        for (ConversionEntry e : removed) {
            String thumb = e.getThumbnail();
            if (!ThumbnailManager.isManaged(thumb))
                continue;
            if (stillUsed.contains(Paths.get(thumb).toAbsolutePath().normalize()))
                continue;
            ThumbnailManager.deleteManaged(thumb);
        }
    }

    /**
     * Adds the given path to the target set after normalizing it.
     * 
     * @param target - The set to which the normalized path will be added
     * @param path   - The path string to normalize and add to the set
     */
    private static void addPath(Set<Path> target, String path) {
        if (path == null || path.isBlank())
            return;
        try {
            target.add(Paths.get(path).toAbsolutePath().normalize());
        } catch (Exception ignored) {
        }
    }

    /**
     * Updates history and saves to storage.
     * 
     * @param entry - Specific entry to update (optional)
     */
    public void updateHistoryAndSave(ConversionEntry entry) {
        runOnFxAndWait(() -> {
            if (entry != null) {
                int idx = history.indexOf(entry);
                if (idx >= 0) {
                    history.set(idx, entry);
                }
            }
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Scans the parent directory to find the actual file on disk if encoding is
     * broken
     * 
     * @param brokenFile - The File object with the suspected broken name mapping
     * @return The real mapped File if found, or the original file reference if not
     *         found
     */
    public File resolveRealFileFallback(File brokenFile, String expectedTitle) {
        return MediaFileHelper.resolveRealFile(brokenFile, expectedTitle);
    }

    /**
     * Remove entries without deleting files
     * 
     * @param entries - Entries to remove
     */
    public void removeFromHistory(List<ConversionEntry> entries) {
        if (entries == null || entries.isEmpty())
            return;
        deleteThumbnailsOf(entries);
        runOnFxAndWait(() -> {
            history.removeAll(entries);
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Clears the whole history, keeping the media files, and deletes the
     * thumbnails.
     */
    public void clearHistory() {
        List<ConversionEntry> all = new ArrayList<>();
        runOnFxAndWait(() -> all.addAll(history));
        deleteThumbnailsOf(all);
        runOnFxAndWait(() -> {
            history.clear();
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Lists the managed thumbnails that no entry of the history uses. Nothing is
     * deleted.
     * Safe to call from a background thread.
     * 
     * @return List of unused thumbnail files
     */
    public List<File> findUnusedThumbnails() {
        List<String> referenced = new ArrayList<>();
        runOnFxAndWait(() -> {
            for (ConversionEntry e : history) {
                referenced.add(e.getThumbnail());
            }
        });
        return ThumbnailManager.findUnused(referenced, UNUSED_THUMB_MIN_AGE_MS);
    }

    /**
     * Deletes thumbnails found by {@link #findUnusedThumbnails()}. Files that
     * became used in the
     * meantime are skipped.
     * 
     * @param files - List of thumbnail files to delete
     * @return CleanupResult indicating the outcome of the deletion
     */
    public ThumbnailManager.CleanupResult deleteThumbnails(List<File> files) {
        Set<Path> stillReferenced = new HashSet<>();
        runOnFxAndWait(() -> {
            for (ConversionEntry e : history) {
                addPath(stillReferenced, e.getThumbnail());
            }
        });
        List<File> safe = new ArrayList<>();
        if (files != null) {
            for (File f : files) {
                if (!stillReferenced.contains(f.toPath().toAbsolutePath().normalize())) {
                    safe.add(f);
                }
            }
        }
        return ThumbnailManager.deleteFiles(safe);
    }

    /**
     * Result of cleaning up unused log files.
     */
    public record LogCleanupResult(int deleted, int failed, long bytesFreed) {
    }

    /**
     * Finds managed error logs not referenced by any current history entry.
     */
    public List<File> findUnusedLogs() throws IOException {
        Set<Path> referenced = new HashSet<>();
        runOnFxAndWait(() -> {
            synchronized (HistoryManager.ERROR_LOG_LOCK) {
                for (ConversionEntry entry : history) {
                    addLogPath(referenced, entry.getErrorLogPath());
                }
            }
        });
        List<File> unused = new ArrayList<>();
        Set<Path> directories = new HashSet<>(List.of(HistoryManager.ERROR_LOG_DIRECTORY,
                HistoryManager.LEGACY_ERROR_LOG_DIRECTORY));
        for (Path directory : directories) {
            if (Files.notExists(directory)) {
                continue;
            }
            try (var files = Files.newDirectoryStream(directory)) {
                for (Path file : files) {
                    if (isManagedLog(file) && !referenced.contains(logIdentity(file))) {
                        unused.add(file.toFile());
                    }
                }
            }
        }
        return unused;
    }

    /**
     * Rechecks each candidate on the FX thread while excluding concurrent log
     * writes.
     * 
     * @param files - List of candidate log files to delete
     * @return LogCleanupResult indicating the outcome of the deletion
     */
    public LogCleanupResult deleteUnusedLogs(List<File> files) {
        int[] counts = new int[2];
        long[] bytes = new long[1];
        if (files == null) {
            return new LogCleanupResult(0, 0, 0);
        }
        for (File file : files) {
            if (file == null) {
                continue;
            }
            runOnFxAndWait(() -> {
                synchronized (HistoryManager.ERROR_LOG_LOCK) {
                    Path path = file.toPath().toAbsolutePath().normalize();
                    if (!isManagedLog(path)) {
                        return;
                    }
                    Set<Path> referenced = new HashSet<>();
                    for (ConversionEntry entry : history) {
                        addLogPath(referenced, entry.getErrorLogPath());
                    }
                    if (referenced.contains(logIdentity(path))) {
                        return;
                    }
                    try {
                        long size = Files.size(path);
                        if (Files.deleteIfExists(path)) {
                            counts[0]++;
                            bytes[0] += size;
                        }
                    } catch (IOException | SecurityException e) {
                        counts[1]++;
                        System.err.println("[HistoryService] Could not delete log " + path + ": " + e.getMessage());
                    }
                }
            });
        }
        return new LogCleanupResult(counts[0], counts[1], bytes[0]);
    }

    /**
     * Checks if the specified path corresponds to a managed log file.
     * 
     * @param path - Path to check
     * @return true if the path is a managed log file
     */
    private static boolean isManagedLog(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        return (HistoryManager.ERROR_LOG_DIRECTORY.equals(normalized.getParent())
                || HistoryManager.LEGACY_ERROR_LOG_DIRECTORY.equals(normalized.getParent()))
                && normalized.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".log")
                && Files.isRegularFile(normalized, LinkOption.NOFOLLOW_LINKS);
    }

    /**
     * Returns the canonical identity of a log file path.
     * 
     * @param path - Path to the log file
     * @return The canonical path if available, otherwise the normalized absolute
     *         path
     */
    private static Path logIdentity(Path path) {
        try {
            return path.toRealPath();
        } catch (IOException e) {
            return path.toAbsolutePath().normalize();
        }
    }

    /**
     * Adds the canonical identity of a log file path to the target set.
     * 
     * @param target - Set to which the log path should be added
     * @param path   - Path to the log file
     */
    private static void addLogPath(Set<Path> target, String path) {
        if (path == null || path.isBlank()) {
            return;
        }
        try {
            target.add(logIdentity(Paths.get(path)));
        } catch (InvalidPathException e) {
            System.err.println("[HistoryService] Invalid log path in history: " + e.getMessage());
        }
    }

    /**
     * Persist current history
     */
    public void saveHistory() {
        try {
            historyManager.saveConversionHistory(history);
        } catch (Exception ignore) {
        }
    }

    /**
     * Refresh ListView and save
     */
    public void refreshAndSave() {
        runOnFxAndWait(() -> {
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
    }
}