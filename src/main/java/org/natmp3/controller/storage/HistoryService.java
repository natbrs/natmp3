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
import org.natmp3.controller.services.media.MediaFileHelper;

/**
 * HistoryService handles add/remove/delete operations and persistence for
 * conversion history.
 */
public class HistoryService {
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
                                Files.delete(f.toPath());
                            } catch (Exception ignore) {
                            }
                        }
                    }
                }

                String thumb = e.getThumbnail();
                if (thumb != null && thumb.contains("_thumb.jpg")) {
                    File t = new File(thumb);
                    if (t.exists())
                        t.delete();
                }
            } catch (Exception ignore) {
            }
        }

        runOnFxAndWait(() -> {
            history.removeAll(entries);
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
    }

    /**
     * Delete all files and clear entire history.
     */
    public void deleteAllFilesAndClearHistory() {
        List<ConversionEntry> completed = new ArrayList<>();
        for (ConversionEntry e : history) {
            if (e.isCompleted())
                completed.add(e);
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
                            try {
                                Files.delete(f.toPath());
                            } catch (Exception ignore) {
                            }
                        }
                    }
                }
                String thumb = e.getThumbnail();
                if (thumb != null && thumb.contains("_thumb.jpg")) {
                    File t = new File(thumb);
                    if (t.exists())
                        t.delete();
                }
            } catch (Exception ignore) {
            }
        }

        runOnFxAndWait(() -> {
            history.removeAll(completed);
            if (historyListView != null)
                historyListView.refresh();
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
        runOnFxAndWait(() -> {
            history.removeAll(entries);
            if (historyListView != null)
                historyListView.refresh();
            saveHistory();
        });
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