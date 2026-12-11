package org.natmp3.controller;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.conversion.ConversionService;
import org.natmp3.controller.services.conversion.ConversionResult;
import org.natmp3.controller.services.media.ThumbnailManager;
import org.natmp3.controller.services.playlist.PlaylistProcessor;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.controller.storage.HistoryManager;
import org.natmp3.controller.storage.HistoryService;
import org.natmp3.controller.storage.RunJournal;

/*
 * ConverterController manages the conversion of videos to audio or media formats.
 */
public class ConverterController {
    private final ObservableList<ConversionEntry> conversionHistory = FXCollections.observableArrayList();
    private final ListView<ConversionEntry> historyListView;
    private final HistoryManager historyManager;
    private final HistoryService historyService;
    private final ConversionService conversionService;

    /**
     * Constructor for ConverterController
     * 
     * @param historyListView - ListView to display conversion history
     * @param statusCallback  - Callback to update status messages
     */
    public ConverterController(ListView<ConversionEntry> historyListView, Consumer<String> statusCallback) {
        this(historyListView, statusCallback, new ToolPathService());
    }

    /**
     * Constructor for ConverterController with a specified ToolPathService.
     * 
     * @param historyListView - ListView to display conversion history
     * @param statusCallback  - Callback to update status messages
     * @param toolPathService - Service to manage tool paths
     */
    public ConverterController(ListView<ConversionEntry> historyListView, Consumer<String> statusCallback,
            ToolPathService toolPathService) {
        this.historyListView = historyListView;
        this.historyManager = new HistoryManager();
        this.historyService = new HistoryService(this.conversionHistory, this.historyListView, this.historyManager);
        // Initialize conversion service
        this.conversionService = new ConversionService(historyListView, conversionHistory, statusCallback, toolPathService);
        int cleaned = new RunJournal().sweepOrphans();
        if (cleaned > 0) {
            System.out.println("[ConverterController] Cleaned " + cleaned
                    + " interrupted conversion(s) from a previous session");
        }

        loadConversionHistory();

        if (historyListView != null) {
            historyListView.setOnKeyPressed(event -> {
                if (event.isControlDown() && event.getCode() == KeyCode.A) {
                    historyListView.getSelectionModel().selectAll();
                    event.consume();
                }
            });
        }
    }

    /**
     * Sets the listener for conversion results.
     * 
     * @param listener - Consumer to handle conversion results
     */
    public void setConversionResultListener(Consumer<ConversionResult> listener) {
        conversionService.setResultListener(listener);
    }

    /**
     * Convert video/playlist to audio
     * 
     * @param url               - Video or playlist URL
     * @param downloadDirectory - Directory to save the converted file
     * @param audioFormat       - Desired audio format
     */
    public void convertToAudio(String url, String downloadDirectory, String audioFormat) {
        conversionService.convertToAudio(url, downloadDirectory, audioFormat);
    }

    /**
     * Convert video/playlist to media (audio/video)
     * 
     * @param url               - Video or playlist URL
     * @param downloadDirectory - Directory to save the converted file
     * @param format            - Desired media format
     */
    public void convertToMedia(String url, String downloadDirectory, String format) {
        conversionService.convertToMedia(url, downloadDirectory, format);
    }

    /**
     * Convert video/playlist to audio with quality
     * 
     * @param url               - Video or playlist URL
     * @param downloadDirectory - Directory to save the converted file
     * @param audioFormat       - Desired audio format
     * @param quality           - Desired audio quality
     */
    public void convertToAudio(String url, String downloadDirectory, String audioFormat, String quality) {
        conversionService.convertToAudio(url, downloadDirectory, audioFormat, quality);
    }

    /**
     * Convert video/playlist to media (audio/video) with quality
     * 
     * @param url               - Video or playlist URL
     * @param downloadDirectory - Directory to save the converted file
     * @param format            - Desired media format
     * @param quality           - Desired media quality
     */
    public void convertToMedia(String url, String downloadDirectory, String format, String quality) {
        conversionService.convertToMedia(url, downloadDirectory, format, quality);
    }

    /**
     * Convert a single video to audio
     * 
     * @param url               - Video URL
     * @param downloadDirectory - Directory to save the converted file
     * @param audioFormat       - Desired audio format
     * @param quality           - Desired audio quality
     */
    public void convertToAudioSingle(String url, String downloadDirectory, String audioFormat, String quality) {
        conversionService.convertSingleToAudio(url, downloadDirectory, audioFormat, quality);
    }

    /**
     * Convert a single video to media format
     *
     * @param url               - Video URL
     * @param downloadDirectory - Directory to save the converted file
     * @param format            - Desired media format
     * @param quality           - Desired media quality
     */
    public void convertToMediaSingle(String url, String downloadDirectory, String format, String quality) {
        conversionService.convertSingleToMedia(url, downloadDirectory, format, quality);
    }

    /**
     * Check if the URL is a playlist or set
     * 
     * @param url - Source URL to check
     * @return true if it's a playlist, false otherwise
     */
    public boolean isPlaylistUrl(String url) {
        return conversionService.isPlaylistUrl(url);
    }

    /**
     * Gets the playlist processor instance
     * 
     * @return PlaylistProcessor instance
     */
    public PlaylistProcessor getPlaylistProcessor() {
        return conversionService.getPlaylistProcessor();
    }

    /**
     * Cancels a conversion
     */
    public void cancelConversion(ConversionEntry entry) {
        conversionService.cancelConversion(entry);
    }

    /**
     * Save conversion history to disk
     */
    public void saveConversionHistory() {
        conversionService.saveHistory();
    }

    /**
     * Clear conversion history from memory and disk
     */
    public void clearHistory() {
        conversionService.clearHistory();
    }

    /**
     * Find unused thumbnail files
     * 
     * @return List of unused thumbnail files
     */
    public List<File> findUnusedThumbnails() {
        return conversionService.findUnusedThumbnails();
    }

    /**
     * Delete specified thumbnail files
     * 
     * @param files - List of thumbnail files to delete
     * @return CleanupResult indicating the outcome of the deletion
     */
    public ThumbnailManager.CleanupResult deleteThumbnails(List<File> files) {
        return conversionService.deleteThumbnails(files);
    }

    /**
     * Find unused log files
     * 
     * @return List of unused log files
     * @throws IOException if an error occurs while scanning for unused logs
     */
    public List<File> findUnusedLogs() throws IOException {
        return conversionService.findUnusedLogs();
    }

    /**
     * Delete specified unused log files
     * 
     * @param files - List of log files to delete
     * @return LogCleanupResult indicating the outcome of the deletion
     */
    public HistoryService.LogCleanupResult deleteUnusedLogs(List<File> files) {
        return conversionService.deleteUnusedLogs(files);
    }

    /**
     * Load conversion history from disk
     */
    private void loadConversionHistory() {
        List<ConversionEntry> loadedHistory = historyManager.loadConversionHistory();
        conversionHistory.setAll(loadedHistory);
    }

    /**
     * Delete selected conversion entries and associated files
     * 
     * @param entries - List of ConversionEntry objects to delete
     */
    public void deleteEntries(List<ConversionEntry> entries) {
        conversionService.deleteEntries(entries);
    }

    /*
     * Delete all files and clear conversion history
     */
    public void deleteAllFilesAndClearHistory() {
        conversionService.deleteAllFilesAndClearHistory();
    }

    /**
     * Retry a failed conversion
     * 
     * @param entry             - ConversionEntry to retry
     * @param downloadDirectory - Directory to save the converted file
     */
    public void retryConversion(ConversionEntry entry, String downloadDirectory) {
        conversionService.retryConversion(entry, downloadDirectory);
    }

    /**
     * Remove entries from conversion history without deleting files
     * 
     * @param entries - List of ConversionEntry objects to remove
     */
    public void removeFromHistory(List<ConversionEntry> entries) {
        conversionService.removeFromHistory(entries);
    }

    /**
     * Update metadata field for a conversion entry
     * 
     * @param entry       - ConversionEntry to update
     * @param field       - Metadata field to update
     * @param value       - New value for the metadata field
     * @param writeToFile - Whether to write the changes to the media file
     */
    public void updateMetadataField(ConversionEntry entry, String field, String value, boolean writeToFile) {
        conversionService.updateMetadataField(entry, field, value, writeToFile);
    }

    /**
     * Persists all current metadata fields of an entry in one write pass.
     * 
     * @param entry - The conversion entry whose metadata should be persisted
     */
    public void persistMetadata(ConversionEntry entry) {
        conversionService.persistMetadata(entry);
    }

    /**
     * Persists all current metadata fields and an optional updated cover in one
     * save flow.
     * 
     * @param entry     - The conversion entry whose metadata should be persisted
     * @param coverPath - Optional cover art path to embed
     */
    public void persistMetadataWithCover(ConversionEntry entry, String coverPath) {
        conversionService.persistMetadataWithCover(entry, coverPath);
    }

    /**
     * Update cover art for a conversion entry
     * 
     * @param entry        - ConversionEntry to update
     * @param newImagePath - Path to the new cover art image
     * @param embed        - Whether to embed the cover art into the media file
     */
    public void updateCoverArt(ConversionEntry entry, String newImagePath, boolean embed) {
        conversionService.updateCoverArt(entry, newImagePath, embed);
        if (historyListView != null) {
            Platform.runLater(historyListView::refresh);
        }
    }

    /**
     * Get conversion history
     * 
     * @return ObservableList of ConversionEntry objects
     */
    public ObservableList<ConversionEntry> getConversionHistory() {
        return conversionHistory;
    }

    /**
     * Get the ConversionService instance
     * 
     * @return ConversionService instance
     */
    public ConversionService getConversionService() {
        return conversionService;
    }

    /**
     * Check if the given URL can be converted
     * 
     * @param url - The URL to check
     * @return true if the URL can be converted, false otherwise
     */
    public boolean canConvertUrl(String url) {
        return conversionService.canConvertUrl(url);
    }

    /**
     * Resolve the real file path for a potentially broken file reference
     * 
     * @param brokenFile - The File object with the suspected broken name mapping
     * @return The real mapped File if found, or the original file reference if not
     *         found
     */
    public File resolveRealFileFallback(File brokenFile, String expectedTitle) {
        if (this.historyService != null) {
            return this.historyService.resolveRealFileFallback(brokenFile, expectedTitle);
        }
        return brokenFile;
    }

    /**
     * Fail the extraction of a playlist when no single track can be resolved
     * 
     * @param url     - Playlist URL
     * @param format  - Media format
     * @param quality - Quality setting
     */
    public void failPlaylistExtraction(String url, String format, String quality) {
        conversionService.reportPlaylistFailure(url, format, quality,
                "Could not resolve a single track from this playlist.");
    }

    /**
     * Shutdown the controller services
     */
    public void shutdown() {
        conversionService.shutdown();
    }
}