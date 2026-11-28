package org.natmp3.controller.services.metadata;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.models.AudioMetadata;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.models.EntryError;
import org.natmp3.controller.services.media.CoverArtService;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.controller.storage.HistoryManager;
import org.natmp3.view.utils.FileSize;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.control.TextInputControl;

import java.io.File;
import java.nio.file.Paths;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service that orchestrates metadata extraction, update and persistence for
 * conversion entries.
 */
public class MetadataService {

    /**
     * Executor for delayed refresh to catch late file-size visibility.
     */
    private static final ScheduledExecutorService POST_REFRESH_EXECUTOR = Executors
            .newSingleThreadScheduledExecutor(r -> {
                Thread thread = new Thread(r, "natmp3-metadata-refresh");
                thread.setDaemon(true);
                return thread;
            });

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
     * @param metadataEdit      tag writer helper
     * @param coverArtService   cover art processing service
     * @param historyListView   UI list view for refresh
     * @param conversionHistory observable history list
     * @param historyManager    persistence manager
     * @param executor          async executor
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
     * Handles a yt-dlp output line to capture destination and trigger metadata
     * processing.
     * 
     * @param outputLine        - yt-dlp output line
     * @param entry             - Target conversion entry
     * @param downloadDirectory - Downloads directory
     * @param audioFormat       - Format (unused here, kept for future)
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
     * @param filePath          - Final media file path
     * @param entry             - Conversion entry
     * @param downloadDirectory - Downloads directory
     */
    public void processMetadataInBackground(String filePath, ConversionEntry entry, String downloadDirectory) {
        if (entry.getTitle() != null && entry.getTitle().startsWith("Error:"))
            if (hasFailure(entry))
                return;

        try {
            if (filePath == null || entry == null)
                return;
            if (entry.getFilePath() != null && !entry.getFilePath().equals(filePath)) {
                return;
            }
            entry.setStageKey("status.stage.metadata");
            entry.setDownloadSpeed(null);
            entry.setEta(null);
            refreshEntryNowAndSoon(entry);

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
                String expectedVideoId = extractVideoIdFromBase(baseName);
                String expectedRunToken = extractRunTokenFromBase(baseName);

                File[] matches;
                if (cleanBase.trim().isEmpty()) {
                    System.out.println("[MetadataService] Name is empty after cleaning. Skipping JSON search.");
                    matches = new File[0];
                } else {
                    matches = parentDir.toFile().listFiles((dir, name) -> {
                        if (!name.endsWith(".info.json"))
                            return false;
                        String candidateBase = name.substring(0, name.length() - ".info.json".length());

                        // Strongest rule: exact base match when available
                        if (candidateBase.equalsIgnoreCase(baseName)) {
                            return true;
                        }

                        // When output template has video id and run token, keep matches in the same run
                        // only
                        if (expectedVideoId != null && expectedRunToken != null) {
                            return candidateBase.contains("_" + expectedVideoId + "_")
                                    && candidateBase.endsWith("_" + expectedRunToken);
                        }

                        // If we only have video id, at least keep same video
                        if (expectedVideoId != null) {
                            return candidateBase.contains("_" + expectedVideoId + "_");
                        }

                        String cleanName = candidateBase.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
                        return cleanName.contains(cleanBase) || cleanBase.contains(cleanName);
                    });
                }
                if (matches != null && matches.length > 0) {
                    File best = matches[0];
                    for (int i = 1; i < matches.length; i++) {
                        if (matches[i].lastModified() > best.lastModified()) {
                            best = matches[i];
                        }
                    }
                    jf = best;
                }
            }
            // System.out.println("[MetadataService] Searching JSON: " +
            // jf.getAbsolutePath() + " | Exists: " + jf.exists());

            AudioMetadata metadata = null;
            if (jf.exists()) {
                metadata = metadataProcessor.extractMetadataFromJson(jf.getAbsolutePath());
            }

            if (metadata != null) {
                if (entry.getFilePath() != null && !entry.getFilePath().equals(filePath)) {
                    return;
                }
                metadataProcessor.updateEntryWithMetadata(entry, metadata);
                String metadataTitle = metadata.getTitle();
                if (isPlaceholderTitle(entry.getTitle()) && metadataTitle != null && !metadataTitle.isBlank()) {
                    entry.setTitle(metadataTitle);
                } else if (isPlaceholderTitle(entry.getTitle())) {
                    entry.setTitle(MediaFileHelper.extractTitleFromFilename(filePath));
                }
                String thumb = coverArtService.processThumbnailForEntry(metadata, downloadDirectory, entry);
                if (thumb != null && !thumb.isBlank()) {
                    entry.setThumbnail(thumb);
                    if (entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
                        coverArtService.embedThumbnailIntoAudio(entry.getFilePath(), thumb, entry);
                    }
                }
                entry.clearStageState();
                entry.setProgress(100.0);
                entry.setCompleted(true);
                String resolvedSize = FileSize.sizeForPath(entry.getFilePath());
                if (resolvedSize != null && !resolvedSize.isBlank()) {
                    entry.setSizeDisplay(resolvedSize);
                }

                // Delete the JSON file after processing to clean up
                if (jf != null && jf.exists()) {
                    if (!jf.delete()) {
                        final File toDelete = jf;
                        new Thread(() -> {
                            try {
                                Thread.sleep(600);
                                if (toDelete.exists()) {
                                    toDelete.delete();
                                }
                            } catch (Exception ignored) {
                            }
                        }).start();
                    }
                }

                refreshEntryNowAndSoon(entry);

            } else {
                // System.out.println("[MetadataService] JSON could not be read. Applying
                // fallback with the physical file name.");

                String cleanTitle = baseName.replaceAll("_320_kbps", "").replace("_", " ").trim();
                entry.setTitle(cleanTitle);

                String thumb = coverArtService.fetchAndCropThumbnail(entry);
                if (thumb != null && !thumb.isBlank()) {
                    entry.setThumbnail(thumb);
                    if (entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
                        coverArtService.embedThumbnailIntoAudio(entry.getFilePath(), thumb, entry);
                    }
                }
                entry.clearStageState();
                entry.setProgress(100.0);
                entry.setCompleted(true);

                refreshEntryNowAndSoon(entry);
            }
        } catch (Exception e) {
            handleMetadataProcessingError(entry, e);
        } finally {
            MediaFileHelper.deleteThumbnailSidecars(filePath);
        }
    }

    /**
     * Checks if the given title is a placeholder title (e.g., "Loading...").
     * 
     * @param title - The title to check if it is a placeholder.
     * @return true if the title is a placeholder, false otherwise.
     */
    private static boolean isPlaceholderTitle(String title) {
        if (title == null || title.isBlank())
            return true;
        String normalized = title.trim().toLowerCase().replaceAll("\\.+$", "");
        String loading;
        try {
            loading = LanguageConfig.getInstance().getString("status.loading");
        } catch (Exception e) {
            loading = "Loading";
        }
        String normalizedLoading = loading.trim().toLowerCase().replaceAll("\\.+$", "");
        return normalized.equals(normalizedLoading) || normalized.equals("loading");
    }

    /**
     * Handles failure when metadata JSON cannot be read.
     * 
     * @param entry - Conversion entry
     */
    public void handleMetadataExtractionFailure(ConversionEntry entry) {
        if (entry == null)
            return;
        Platform.runLater(() -> {
            entry.setErrorCode(EntryError.NO_METADATA);
            entry.setTitle(message("error.no_metadata", "ERROR: No metadata"));
            entry.clearStageState();
            entry.setCompleted(true);
            entry.setProgress(100.0);
            refreshEntry(entry);
            saveHistory();
        });
    }

    /**
     * Handles unexpected error during metadata processing.
     * 
     * @param entry - Conversion entry
     * @param e     - Thrown exception
     */
    public void handleMetadataProcessingError(ConversionEntry entry, Exception e) {
        if (entry == null)
            return;
        String detail = (e != null && e.getMessage() != null && !e.getMessage().isBlank())
                ? e.getMessage()
                : "Unknown";
        Platform.runLater(() -> {
            entry.setErrorCode(EntryError.PROCESSING_FAILED);
            entry.setErrorLog(detail);
            entry.setTitle(message("error.processing_failed", "ERROR: Processing failed"));
            entry.clearStageState();
            entry.setCompleted(true);
            entry.setProgress(100.0);
            refreshEntry(entry);
            saveHistory();
        });
    }

    /**
     * Checks if the conversion entry has encountered a failure.
     * 
     * @param entry - Conversion entry to check for failure
     * @return true if the entry has encountered a failure, false otherwise
     */
    private static boolean hasFailure(ConversionEntry entry) {
        if (entry == null)
            return false;
        if (entry.hasError())
            return true;
        String title = entry.getTitle();
        if (title == null || title.isBlank())
            return false;
        String value = title.trim().toLowerCase();
        return value.startsWith("error:") || value.startsWith("erro:");
    }

    /**
     * Retrieves a localized message for the given key, or returns the fallback if
     * not found.
     * 
     * @param key      - Message key
     * @param fallback - Fallback message if key is not found
     * @return Localized message or fallback
     */
    private static String message(String key, String fallback) {
        try {
            String value = LanguageConfig.getInstance().getString(key);
            if (value != null && !value.isBlank())
                return value;
        } catch (Exception ignored) {
        }
        return fallback;
    }

    /**
     * Updates a single metadata field and optionally writes tags to file.
     * 
     * @param entry       - Conversion entry
     * @param field       - Field name (title, artist, album, year, genre, comment)
     * @param value       - New value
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
            default -> {
                return;
            }
        }
        Platform.runLater(this::refreshListOnly);
        saveHistory();

        if (writeToFile && entry.getFilePath() != null && !entry.getFilePath().isBlank()) {
            persistMetadata(entry);
        }
    }

    /**
     * Persists the current in-memory metadata state of the entry to disk.
     * 
     * @param entry - Conversion entry
     */
    public void persistMetadata(ConversionEntry entry) {
        if (entry == null || entry.getFilePath() == null || entry.getFilePath().isBlank()) {
            return;
        }
        executor.submit(() -> {
            try {
                metadataEdit.writeTagsOnly(entry.getFilePath(), entry);
            } catch (Exception e) {
                System.out.println("[MetadataService] Failed to persist metadata: " + e.getMessage());
            }
            Platform.runLater(this::refreshListOnly);
            saveHistory();
        });
    }

    /**
     * Persists metadata and optional cover art in a single background operation.
     * 
     * @param entry     - Conversion entry
     * @param coverPath - Optional cover art path to embed
     */
    public void persistMetadataWithCover(ConversionEntry entry, String coverPath) {
        if (entry == null || entry.getFilePath() == null || entry.getFilePath().isBlank()) {
            return;
        }
        executor.submit(() -> {
            try {
                if (coverPath != null && !coverPath.isBlank()) {
                    coverArtService.updateCoverArt(entry, coverPath, true);
                } else {
                    metadataEdit.writeTagsOnly(entry.getFilePath(), entry);
                }
            } catch (Exception e) {
                System.out.println("[MetadataService] Failed to persist metadata/cover: " + e.getMessage());
            }
            Platform.runLater(this::refreshListOnly);
            saveHistory();
        });
    }

    /**
     * Extracts an 11-char YouTube ID from generated base names, when present.
     * 
     * @param baseName - The base name of the file
     * @return The YouTube ID if present, otherwise null
     */
    private String extractVideoIdFromBase(String baseName) {
        if (baseName == null || baseName.isBlank())
            return null;
        Matcher m = Pattern
                .compile(".*_([A-Za-z0-9_-]{11})_\\d{10,}$")
                .matcher(baseName);
        return m.matches() ? m.group(1) : null;
    }

    /**
     * Extracts the run token (timestamp suffix) from generated base names, when
     * present.
     * 
     * @param baseName - The base name of the file
     * @return The run token if present, otherwise null
     */
    private String extractRunTokenFromBase(String baseName) {
        if (baseName == null || baseName.isBlank())
            return null;
        Matcher m = Pattern
                .compile(".*_[A-Za-z0-9_-]{11}_(\\d{10,})$")
                .matcher(baseName);
        return m.matches() ? m.group(1) : null;
    }

    /**
     * Refreshes immediately and once again after a short delay to catch late
     * file-size visibility.
     * 
     * @param entry - Conversion entry
     */
    private void refreshEntryNowAndSoon(ConversionEntry entry) {
        Platform.runLater(() -> {
            refreshEntry(entry);
            saveHistory();
        });
        POST_REFRESH_EXECUTOR.schedule(() -> Platform.runLater(() -> {
            refreshEntry(entry);
            saveHistory();
        }), 900, TimeUnit.MILLISECONDS);
        POST_REFRESH_EXECUTOR.schedule(() -> Platform.runLater(() -> {
            refreshEntry(entry);
            saveHistory();
        }), 2200, TimeUnit.MILLISECONDS);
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
        if (historyListView == null)
            return;
        Scene scene = historyListView.getScene();
        Node focus = scene != null ? scene.getFocusOwner() : null;
        if (focus instanceof TextInputControl) {
            Node node = focus;
            while (node != null) {
                if (node == historyListView)
                    return;
                node = node.getParent();
            }
        }
        historyListView.refresh();
    }

    /**
     * Persists conversion history to disk.
     */
    private void saveHistory() {
        if (historyManager != null) {
            try {
                historyManager.saveConversionHistory(conversionHistory);
            } catch (Exception ignored) {
            }
        }
    }
}
