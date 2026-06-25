package org.natmp3.controller.services.metadata;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;

import java.io.File;
import java.nio.file.Paths;
import java.text.Normalizer;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;

import org.natmp3.controller.models.AudioMetadata;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.CoverArtService;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.controller.storage.HistoryManager;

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

            Path path = Paths.get(filePath);
            Path parentDir = path.getParent();
            String fileName = path.getFileName().toString();
            String baseName = fileName.contains(".") ? fileName.substring(0, fileName.lastIndexOf('.')) : fileName;
            
            // Attempt to locate the corresponding .info.json file in the same directory
            Path jsonAbsolutePath = parentDir.resolve(baseName + ".info.json");
            File jf = jsonAbsolutePath.toFile();
            
            // Find the JSON file in the same directory if it doesn't exist directly
            if (!jf.exists() && parentDir.toFile().exists()) {
                String cleanBase = baseName.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
                
                File[] matches = parentDir.toFile().listFiles((dir, name) -> {
                    if (!name.endsWith(".info.json")) return false;
                    String cleanName = name.replace(".info.json", "").replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
                    return cleanName.contains(cleanBase) || cleanBase.contains(cleanName);
                });

                if (matches != null && matches.length > 0) {
                    jf = matches[0];
                }
            }
            
            System.out.println("[NatMP3 Debug] Searching JSON: " + jf.getAbsolutePath() + " | Exists: " + jf.exists());

            AudioMetadata metadata = null;
            if (jf.exists()) {
                metadata = metadataProcessor.extractMetadataFromJson(jf.getAbsolutePath());
            }
            
            if (metadata != null) {
                if (entry.getFilePath() != null && !entry.getFilePath().equals(filePath)) {
                    return;
                }
                metadataProcessor.updateEntryWithMetadata(entry, metadata);
                if (entry.getTitle() == null || entry.getTitle().isBlank() || entry.getTitle().equals("Loading...")) {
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

                // Delete the JSON file after processing to clean up
                try { jf.delete(); } catch (Exception ignored) {}

                Platform.runLater(() -> {
                    refreshEntry(entry);
                    saveHistory();
                });
                
            } else {
                System.out.println("[NatMP3 Warning] JSON could not be read. Applying fallback with the physical file name.");
                
                String cleanTitle = baseName.replaceAll("_320_kbps", "").replace("_", " ").trim();
                entry.setTitle(cleanTitle);
                entry.setProgress(100.0);
                entry.setCompleted(true);
                
                Platform.runLater(() -> {
                    refreshEntry(entry);
                    saveHistory();
                });
            }
        } catch (Exception e) {
            if (entry != null) {
                entry.setProgress(100.0);
                entry.setCompleted(true);
                if (entry.getTitle() == null || entry.getTitle().equals("Loading...")) {
                    entry.setTitle("Converted Media");
                }
                Platform.runLater(() -> refreshEntry(entry));
            }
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
