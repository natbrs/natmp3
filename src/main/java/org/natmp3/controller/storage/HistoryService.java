package org.natmp3.controller.storage;

import javafx.collections.ObservableList;
import javafx.application.Platform;
import javafx.scene.control.ListView;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import org.natmp3.controller.models.ConversionEntry;

/**
 * HistoryService handles add/remove/delete operations and persistence for conversion history.
 */
public class HistoryService {
    private final ObservableList<ConversionEntry> history;
    private final ListView<ConversionEntry> historyListView;
    private final HistoryManager historyManager;

    /**
     * Constructor for HistoryService
     * 
     * @param history - Observable conversion history
     * @param historyListView - ListView for refresh
     * @param historyManager - Persistence manager
     */
    public HistoryService(ObservableList<ConversionEntry> history,
        ListView<ConversionEntry> historyListView,
        HistoryManager historyManager) {
        this.history = history;
        this.historyListView = historyListView;
        this.historyManager = historyManager;
    }

    /**
     * Utility to run a task on the JavaFX Application Thread and wait for completion.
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
            try { action.run(); } finally { latch.countDown(); }
        });
        try { latch.await(); } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Delete selected entries and their files.
     * 
     * @param entries - Entries to delete
     */
    public void deleteEntries(List<ConversionEntry> entries) {
        if (entries == null || entries.isEmpty()) return;

        for (ConversionEntry e : entries) {
            try {
                String fp = e.getFilePath();
                if (fp != null && !fp.isBlank()) {
                    File f = new File(fp);
                    
                    if (!f.exists()) {
                        f = resolveRealFileFallback(f, e.getTitle());
                    }
                    
                    if (f.exists() && f.isFile()) {
                        boolean deleted = f.delete();
                        if (!deleted) {
                            try {
                                java.nio.file.Files.delete(f.toPath());
                            } catch (Exception ignore) {}
                        }
                    }
                }
                
                String thumb = e.getThumbnail();
                if (thumb != null && thumb.contains("_thumb.jpg")) {
                    File t = new File(thumb);
                    if (t.exists()) t.delete();
                }
            } catch (Exception ignore) {}
        }

        runOnFxAndWait(() -> {
            history.removeAll(entries);
            if (historyListView != null) historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Delete all files and clear entire history.
     */
    public void deleteAllFilesAndClearHistory() {
        List<ConversionEntry> completed = new ArrayList<>();
        for (ConversionEntry e : history) {
            if (e.isCompleted()) completed.add(e);
        }

        // I/O outside of FX thread
        for (ConversionEntry e : history) {
            try {
                String fp = e.getFilePath();
                if (fp != null && !fp.isBlank()) {
                    File f = new File(fp);
                    
                    if (!f.exists()) {
                        f = resolveRealFileFallback(f, e.getTitle());
                    }
                    
                    if (f.exists() && f.isFile()) {
                        boolean deleted = f.delete();
                        if (!deleted) {
                            try { Files.delete(f.toPath()); } catch (Exception ignore) {}
                        }
                    }
                }
                String thumb = e.getThumbnail();
                if (thumb != null && thumb.contains("_thumb.jpg")) {
                    File t = new File(thumb);
                    if (t.exists()) t.delete();
                }
            } catch (Exception ignore) {}
        }

        runOnFxAndWait(() -> {
            history.removeAll(completed);
            if (historyListView != null) historyListView.refresh();
            saveHistory();
        });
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
            if (historyListView != null) historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Scans the parent directory to find the actual file on disk if encoding is broken
     * 
     * @param brokenFile - The File object with the suspected broken name mapping
     * @return The real mapped File if found, or the original file reference if not found
     */
    public File resolveRealFileFallback(File brokenFile, String expectedTitle) {
        try {
            File parentDir = brokenFile.getParentFile();
            if (parentDir != null && parentDir.exists()) {
                String brokenName = brokenFile.getName();
                String brokenLower = brokenName.toLowerCase();
                String targetExt = brokenLower.contains(".")
                    ? brokenLower.substring(brokenLower.lastIndexOf('.'))
                    : ".mp3";

                String targetBase = brokenLower.contains(".")
                    ? brokenLower.substring(0, brokenLower.lastIndexOf('.'))
                    : brokenLower;

                // Prefer strict matching for generated names: ..._<videoId>_<runToken>.<ext>
                java.util.regex.Matcher idRun = java.util.regex.Pattern
                    .compile(".*_([A-Za-z0-9_-]{11})_(\\d{10,})$")
                    .matcher(targetBase);
                String targetVideoId = idRun.matches() ? idRun.group(1).toLowerCase() : null;
                String targetRunToken = idRun.matches() ? idRun.group(2) : null;

                String cleanTarget = expectedTitle != null
                    ? expectedTitle.replaceAll("(?i)[_-]?\\d+\\s*kbps", "")
                        .replaceAll("[^\\p{L}\\p{N}]", "")
                        .toLowerCase()
                    : "";

                File[] filesInDir = parentDir.listFiles();
                if (filesInDir != null) {
                    for (File diskFile : filesInDir) {
                        if (!diskFile.isFile()) {
                            continue;
                        }
                        String diskNameLower = diskFile.getName().toLowerCase();
                        if (!diskNameLower.endsWith(targetExt)) {
                            continue;
                        }

                        // Same video id + same run token + same extension
                        if (targetVideoId != null && targetRunToken != null
                                && diskNameLower.contains("_" + targetVideoId + "_")
                                && diskNameLower.endsWith("_" + targetRunToken + targetExt)) {
                            System.out.println("[HistoryService] Real file matched by id/token safely: " + diskFile.getName());
                            return diskFile;
                        }

                        String diskBaseName = diskNameLower.contains(".") ? diskNameLower.substring(0, diskNameLower.lastIndexOf('.')) : diskNameLower;
                        String diskWithoutQuality = diskBaseName.replaceAll("(?i)[_-]?\\d+\\s*kbps", "");
                        String cleanDiskName = diskWithoutQuality.replaceAll("[^\\p{L}\\p{N}]", "");
                        
                        if (cleanDiskName.isBlank()) continue;

                        // When no reliable title exists, avoid fuzzy matching to prevent cross-format/cross-track confusion.
                        if (cleanTarget.isBlank() || cleanTarget.length() <= 2) {
                            continue;
                        }

                        boolean isMatch = false;
                        // Strict length validation to avoid false positives
                        if (cleanTarget.length() > 4) {
                            isMatch = cleanDiskName.contains(cleanTarget) || cleanTarget.contains(cleanDiskName);
                        } else {
                            isMatch = cleanDiskName.equals(cleanTarget);
                        }
                        
                        if (isMatch || calculateJaccardSimilarity(cleanTarget, cleanDiskName) > 0.82) {
                            System.out.println("[HistoryService] Real file matched by similarity safely: " + diskFile.getName());
                            return diskFile;
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[HistoryService] Error while trying to resolve encoding fallback: " + e.getMessage());
        }
        return brokenFile;
    }

    /**
     * Helper method to calculate the similarity ratio between two strings based on matching positions
     * 
     * @param str1 - First cleaned string
     * @param str2 - Second cleaned string
     * @return A similarity score between 0.0 and 1.0
     */
    public static double calculateJaccardSimilarity(String str1, String str2) {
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
     * Remove entries without deleting files
     * 
     * @param entries - Entries to remove
     */
    public void removeFromHistory(List<ConversionEntry> entries) {
        if (entries == null || entries.isEmpty()) return;
        runOnFxAndWait(() -> {
            history.removeAll(entries);
            if (historyListView != null) historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Persist current history
     */
    public void saveHistory() {
        try {
            historyManager.saveConversionHistory(history);
        } catch (Exception ignore) {}
    }

    /**
     * Refresh ListView and save
     */
    public void refreshAndSave() {
        runOnFxAndWait(() -> {
            if (historyListView != null) historyListView.refresh();
            saveHistory();
        });
    }
}
