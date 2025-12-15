package com.example.controller.services.metadata;

import com.example.controller.models.AudioMetadata;
import com.example.controller.models.ConversionEntry;
import com.example.controller.services.media.CoverArtService;
import com.example.controller.services.media.MediaFileHelper;
import com.example.controller.storage.HistoryManager;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;

import java.io.File;
import java.util.concurrent.ExecutorService;

/**
 * Service that orchestrates metadata extraction, update and persistence for conversion entries.
 */
public class MetadataService {

    private final MetadataProcessor metadataProcessor;
    private final MetadataEdit metadataEdit;
    private final CoverArtService coverArtService;
    private final ListView<ConversionEntry> historyListView;
    private final ObservableList<ConversionEntry> conversionHistory;
    private final HistoryManager historyManager;
    private final ExecutorService executor;

    /**
     * Constructs the metadata service.
     * 
     * @param metadataProcessor processor to extract/update metadata
     * @param metadataEdit tag writer helper
     * @param coverArtService cover art processing service
     * @param historyListView UI list view for refresh
     * @param conversionHistory observable history list
     * @param historyManager persistence manager
     * @param executor async executor
     */
    public MetadataService(MetadataProcessor metadataProcessor,
        MetadataEdit metadataEdit,
        CoverArtService coverArtService,
        ListView<ConversionEntry> historyListView,
        ObservableList<ConversionEntry> conversionHistory,
        HistoryManager historyManager,
        ExecutorService executor) {
        this.metadataProcessor = metadataProcessor;
        this.metadataEdit = metadataEdit;
        this.coverArtService = coverArtService;
        this.historyListView = historyListView;
        this.conversionHistory = conversionHistory;
        this.historyManager = historyManager;
        this.executor = executor;
    }

    /**
     * Handles a yt-dlp output line to capture destination and trigger metadata processing.
     * 
     * @param outputLine - yt-dlp output line
     * @param entry - Target conversion entry
     * @param downloadDirectory - Downloads directory
     * @param audioFormat - Format (unused here, kept for future)
     */
    public void handleMetadataProcessing(String outputLine, ConversionEntry entry,
        String downloadDirectory, String audioFormat) {
        if (outputLine == null || entry == null) {
            return;
        }
        int q1 = outputLine.indexOf('"');
        int q2 = outputLine.lastIndexOf('"');
        if (q1 != -1 && q2 > q1) {
            String filePath = outputLine.substring(q1 + 1, q2);
            entry.setFilePath(filePath);
            executor.submit(() -> processMetadataInBackground(filePath, entry, downloadDirectory));
        }
    }

    /**
     * Extracts metadata from info JSON, updates entry and processes thumbnail.
     * 
     * @param filePath - Final media file path
     * @param entry - Conversion entry
     * @param downloadDirectory - Downloads directory
     */
    public void processMetadataInBackground(String filePath, ConversionEntry entry, String downloadDirectory) {
        if (entry.getTitle() != null && entry.getTitle().startsWith("Error:")) return;

        try {
            if (filePath == null || entry == null) return;
            if (entry.getFilePath() != null && !entry.getFilePath().equals(filePath)) {
                return; 
            }
            String jsonPath = filePath.substring(0, filePath.lastIndexOf('.')) + ".info.json";
            File jf = new File(jsonPath);
            if (!jf.exists() && entry.isCompleted() && entry.getTitle() != null) {
                return;
            }
            AudioMetadata metadata = jf.exists() ? metadataProcessor.extractMetadataFromJson(jsonPath) : null;
            if (metadata != null) {
                if (entry.getFilePath() != null && !entry.getFilePath().equals(filePath)) {
                    return;
                }
                metadataProcessor.updateEntryWithMetadata(entry, metadata);
                if (entry.getTitle() == null || entry.getTitle().isBlank()) {
                    entry.setTitle(MediaFileHelper.extractTitleFromFilename(filePath));
                }
                String thumb = coverArtService.processThumbnailForEntry(metadata, downloadDirectory, entry);
                if (thumb != null && !thumb.isBlank()) {
                    entry.setThumbnail(thumb);
                    if (entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
                        coverArtService.embedThumbnailIntoAudio(entry.getFilePath(), thumb, entry);
                    }
                }
                entry.setProgress(100.0);
                entry.setCompleted(true);
                Platform.runLater(() -> {
                    refreshEntry(entry);
                    saveHistory();
                });
                try { jf.delete(); } catch (Exception ignored) {}
            } else {
                if (entry.getTitle() == null || entry.getArtist() == null) {
                    handleMetadataExtractionFailure(entry);
                }
            }
        } catch (Exception e) {
            handleMetadataProcessingError(entry, e);
        }
    }

    /**
     * Handles failure when metadata JSON cannot be read.
     * 
     * @param entry - Conversion entry
     */
    public void handleMetadataExtractionFailure(ConversionEntry entry) {
        Platform.runLater(() -> {
            entry.setTitle("Error: Failed to extract metadata");
            entry.setCompleted(true);
            refreshEntry(entry);
            saveHistory();
        });
    }

    /**
     * Handles unexpected error during metadata processing.
     * 
     * @param entry - Conversion entry
     * @param e - Thrown exception
     */
    public void handleMetadataProcessingError(ConversionEntry entry, Exception e) {
        Platform.runLater(() -> {
            entry.setTitle("Error: Processing failed - " + (e != null && e.getMessage() != null ? e.getMessage() : "Unknown"));
            entry.setCompleted(true);
            refreshEntry(entry);
            saveHistory();
        });
    }

    /**
     * Updates a single metadata field and optionally writes tags to file.
     * 
     * @param entry - Conversion entry
     * @param field - Field name (title, artist, album, year, genre, comment)
     * @param value - New value
     * @param writeToFile - Whether to write tags to disk
     */
    public void updateMetadataField(ConversionEntry entry, String field, String value, boolean writeToFile) {
        if (entry == null || field == null) {
            return;
        }
        String v = (value != null && !value.trim().isEmpty()) ? value.trim() : null;
        switch (field.toLowerCase()) {
            case "title" -> entry.setTitle(v);
            case "artist" -> entry.setArtist(v);
            case "album" -> entry.setAlbum(v);
            case "year" -> entry.setYear(v);
            case "genre" -> entry.setGenre(v);
            case "comment" -> entry.setComment(v);
            default -> { return; }
        }
        Platform.runLater(this::refreshListOnly);
        saveHistory();

        if (writeToFile && entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
            executor.submit(() -> {
                try { metadataEdit.writeTagsOnly(entry.getFilePath(), entry); } catch (Exception ignored) {}
            });
        }
    }

    /**
     * Refreshes one entry in the observable list.
     * 
     * @param entry - Conversion entry
     */
    private void refreshEntry(ConversionEntry entry) {
        if (conversionHistory != null) {
            int idx = conversionHistory.indexOf(entry);
            if (idx >= 0) {
                conversionHistory.set(idx, entry);
            }
        }
        refreshListOnly();
    }

    /**
     * Refreshes only the ListView UI.
     */
    private void refreshListOnly() {
        if (historyListView != null) {
            historyListView.refresh();
        }
    }

    /**
     * Persists conversion history to disk.
     */
    private void saveHistory() {
        if (historyManager != null) {
            try { historyManager.saveConversionHistory(conversionHistory); } catch (Exception ignored) {}
        }
    }
}
