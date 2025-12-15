package com.example.controller.storage;

import com.example.controller.models.ConversionEntry;
import javafx.collections.ObservableList;
import javafx.application.Platform;
import javafx.scene.control.ListView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * HistoryService handles add/remove/delete operations and persistence for conversion history.
 */
public class HistoryService {
    private final ObservableList<ConversionEntry> history;
    private final ListView<ConversionEntry> historyListView;
    private final HistoryManager historyManager;

    /**
     * Constructor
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
     * Delete selected entries and their files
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
                    if (f.exists() && f.isFile()) {
                        if (!f.delete()) {
                            File bak = new File(f.getParentFile(), f.getName() + ".bak");
                            f.renameTo(bak);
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
        history.removeAll(entries);
        refreshAndSave();
    }

    /**
     * Delete all files and clear entire history
     */
    public void deleteAllFilesAndClearHistory() {
        List<ConversionEntry> completed = new ArrayList<>();
        for (ConversionEntry e : history) {
            if (e.isCompleted()) completed.add(e);
        }
        for (ConversionEntry e : history) {
            try {
                String fp = e.getFilePath();
                if (fp != null && !fp.isBlank()) {
                    File f = new File(fp);
                    if (f.exists() && f.isFile()) f.delete();
                }
                String thumb = e.getThumbnail();
                if (thumb != null && thumb.contains("_thumb.jpg")) {
                    File t = new File(thumb);
                    if (t.exists()) t.delete();
                }
            } catch (Exception ignore) {}
        }
        history.removeAll(completed);
        refreshAndSave();
    }

    /**
     * Updates history and saves to storage
     * 
     * @param entry - Specific entry to update (optional)
     */
    public void updateHistoryAndSave(ConversionEntry entry) {
        if (entry != null) {
            int idx = history.indexOf(entry);
            if (idx >= 0) {
                history.set(idx, entry);
            }
        }
        refreshAndSave();
    }

    /**
     * Remove entries without deleting files
     * 
     * @param entries - Entries to remove
     */
    public void removeFromHistory(List<ConversionEntry> entries) {
        if (entries == null || entries.isEmpty()) return;
        history.removeAll(entries);
        refreshAndSave();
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
        Platform.runLater(() -> {
            if (historyListView != null) historyListView.refresh();
        });
        saveHistory();
    }
}
