package com.example.controller.services.conversion;

import com.example.model.ConversionTask;
import com.example.view.dialogs.DuplicateDialog;
import com.example.view.utils.OsActions;
import com.example.controller.models.ConversionEntry;
import com.example.controller.services.media.CoverArtService;
import com.example.controller.services.media.MediaFileHelper;
import com.example.controller.services.media.ThumbnailManager;
import com.example.controller.services.metadata.MetadataProcessor;
import com.example.controller.services.metadata.MetadataEdit;
import com.example.controller.services.playlist.PlaylistProcessor;
import com.example.controller.services.validation.UrlValidator;
import com.example.controller.storage.HistoryManager;  
import com.example.controller.storage.HistoryService;
import com.example.controller.services.metadata.MetadataService;
import com.example.config.LanguageConfig;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;

import java.io.File;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/*
 * ConversionService orchestrates all conversion operations using specialized processors.
 */
public class ConversionService {
    private final ExecutorService conversionExecutor = Executors.newFixedThreadPool(3);
    private final ConcurrentHashMap<ConversionEntry, ConversionTask> runningTasks = new ConcurrentHashMap<>();
    private final MetadataEdit metadataEdit = new MetadataEdit();
    private final Consumer<String> statusCallback;
    private final ListView<ConversionEntry> historyListView;
    private final ObservableList<ConversionEntry> conversionHistory;
    
    private final UrlValidator urlValidator;
    private final PlaylistProcessor playlistProcessor;
    private final MetadataProcessor metadataProcessor; 
    private final ThumbnailManager thumbnailManager;   
    private final HistoryManager historyManager;      
    private final CoverArtService coverArtService; 
    private final ConversionDuplicator conversionDuplicator;
    private final MetadataService metadataService;
    private final HistoryService historyService;

    // Default error message
    private static final String DEFAULT_FAILURE_MESSAGE = "Error: Download/conversion failed.";
    
    // Batch conversion state
    private int pendingBatchConversions = 0;
    private boolean isBatch = false;

    private String currentBatchTitle;

    /**
     * Constructor for ConversionService
     * 
     * @param historyListView - ListView to display conversion history
     * @param conversionHistory - ObservableList for conversion history
     * @param statusCallback - Callback to update status messages
     */
    public ConversionService(ListView<ConversionEntry> historyListView, 
        ObservableList<ConversionEntry> conversionHistory,
        Consumer<String> statusCallback) {
        this.historyListView = historyListView;
        this.conversionHistory = conversionHistory;
        this.statusCallback = statusCallback;
        
        // Initialize ALL specialized processors
        this.urlValidator = new UrlValidator();
        this.playlistProcessor = new PlaylistProcessor();
        this.metadataProcessor = new MetadataProcessor();
        this.thumbnailManager = new ThumbnailManager();
        this.historyManager = new HistoryManager();
        this.coverArtService = new CoverArtService(
            thumbnailManager,
            metadataProcessor,
            urlValidator,
            historyListView,
            conversionHistory,          
            conversionExecutor,       
            historyManager,             
            metadataEdit                
        );
        this.conversionDuplicator = new ConversionDuplicator();
        this.metadataService = new MetadataService( // ADD
            metadataProcessor,
            metadataEdit,
            coverArtService,
            historyListView,
            conversionHistory,
            historyManager,
            conversionExecutor
        );
        this.historyService = new HistoryService(conversionHistory, historyListView, historyManager);
    }
    
    /**
     * Convert video/playlist to audio
     * 
     * @param url - Source URL
     * @param downloadDirectory - Output directory
     * @param audioFormat - Format (mp3|wav|flac|aac)
     */
    public void convertToAudio(String url, String downloadDirectory, String audioFormat, String quality) {
        String normUrl = urlValidator.normalizeUrl(url);
        boolean duplicated = conversionDuplicator.isDuplicate(conversionHistory, normUrl, audioFormat, quality);
        if (duplicated) {
            String videoTitle = conversionDuplicator.extractTitleFromUrl(conversionHistory, normUrl);
            DuplicateDialog.show(videoTitle, audioFormat, () -> {
                try {
                    OsActions.openFolder(new java.io.File(downloadDirectory));
                } catch (Exception ignored) {}
            });
            return;
        }

        if (urlValidator.isPlaylistUrl(normUrl)) {
            currentBatchTitle = playlistProcessor.extractPlaylistTitle(normUrl);
            convertPlaylistToAudio(normUrl, downloadDirectory, audioFormat, quality);
            return;
        }
        convertSingleToAudio(normUrl, downloadDirectory, audioFormat, quality);
    }
    
    /**
     * Convert video/playlist to media (audio/video)
     * 
     * @param url - Source URL
     * @param downloadDirectory - Output directory
     * @param format - Format (mp3|wav|flac|aac|mp4|mkv|mov|avi)
     */
    public void convertToMedia(String url, String downloadDirectory, String format, String quality) {
        String normUrl = urlValidator.normalizeUrl(url);

        // playlist segue fluxo próprio
        if (isPlaylistUrl(normUrl)) {
            convertPlaylistToMedia(normUrl, downloadDirectory, format, quality);
            return;
        }

        // Pré-checagem com confirmação e duplicidade (SEM criar célula ainda)
        String effectiveQuality = resolveQualityWithUserConsentAndDupCheck(normUrl, format, quality, downloadDirectory);
        if (effectiveQuality == null) {
            // cancelado pelo usuário ou duplicado → não criar célula nem iniciar conversão
            return;
        }

        convertSingleToMedia(normUrl, downloadDirectory, format, effectiveQuality, false);
    }
    
    /**
     * Convert video/playlist to audio format
     * 
     * @param url - Source URL
     * @param downloadDirectory - Output directory
     * @param audioFormat - Format (mp3|wav|flac|aac)
     */
    public void convertToAudio(String url, String downloadDirectory, String audioFormat) {
        convertToAudio(url, downloadDirectory, audioFormat, null);
    }

    /**
     * Convert video/playlist to media format
     * 
     * @param url - Source URL
     * @param downloadDirectory - Output directory
     * @param format - Format (mp4|mkv|mov|avi)
     */
    public void convertToMedia(String url, String downloadDirectory, String format) {
        convertToMedia(url, downloadDirectory, format, null);
    }

    /**
     * Convert playlist to audio format
     * 
     * @param playlistUrl - Playlist URL
     * @param downloadDirectory - Output directory
     * @param audioFormat - Audio format
     */
    private void convertPlaylistToAudio(String playlistUrl, String downloadDirectory, String audioFormat, String quality) {
        try {
            List<String> videoUrls = playlistProcessor.extractPlaylistUrls(playlistUrl);
            if (!playlistProcessor.hasValidUrls(videoUrls)) {
                return;
            }

            String playlistTitle = playlistProcessor.extractPlaylistTitle(playlistUrl);
            currentBatchTitle = (playlistTitle != null && !playlistTitle.isBlank())
                ? playlistTitle
                : MediaFileHelper.extractTitleFromFilename(playlistUrl);
            isBatch = true;
            pendingBatchConversions = videoUrls.size();
            updateStatus("[[BATCH:START]] " + currentBatchTitle);
            for (String entryUrl : videoUrls) {
                convertSingleToAudio(entryUrl, downloadDirectory, audioFormat, quality);
            }
        } catch (Exception e) {
            System.out.println("Error processing playlist: " + e.getMessage());
        }
    }
    
    /**
     * Convert playlist to media format
     * 
     * @param playlistUrl - Playlist URL
     * @param downloadDirectory - Output directory
     * @param format - Media format
     */
    private void convertPlaylistToMedia(String playlistUrl, String downloadDirectory, String format, String quality) {
        isBatch = true;
        try {
            List<String> videoUrls = playlistProcessor.extractPlaylistUrls(playlistUrl);
            if (!playlistProcessor.hasValidUrls(videoUrls)) {
                return;
            }
            pendingBatchConversions = videoUrls.size();

            String playlistTitle = playlistProcessor.extractPlaylistTitle(playlistUrl);
            currentBatchTitle = (playlistTitle != null && !playlistTitle.isBlank())
                ? playlistTitle
                : MediaFileHelper.extractTitleFromFilename(playlistUrl);
            updateStatus("[[BATCH:START]] " + currentBatchTitle);
            for (String entryUrl : videoUrls) {
                convertSingleToMedia(entryUrl, downloadDirectory, format, quality);
            }
        } catch (Exception e) {
            System.out.println("Error processing playlist: " + e.getMessage());
        }
    }

    /**
     * Convert single video to audio with full metadata processing
     * 
     * @param url - Video URL
     * @param downloadDirectory - Output directory
     * @param audioFormat - Audio format
     * @param quality - Quality setting
     * @param skipDuplicateCheck - If true, bypass duplicate validation (for retry)
     */
    public void convertSingleToAudio(String url, String downloadDirectory, String format, String quality, boolean skipDuplicateCheck) {
        if (!skipDuplicateCheck && conversionDuplicator.isDuplicate(conversionHistory, url, format, quality)) {
            String videoTitle = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            Platform.runLater(() ->
                DuplicateDialog.show(videoTitle, format, this::openDownloadsFolder)
            );
            return;
        }
        ConversionEntry entry = createConversionEntry(url, quality, format);
        ConversionTask task = new ConversionTask(url, downloadDirectory, format, quality,
            outputLine -> processAudioConversionOutput(outputLine, entry, downloadDirectory, format), null);
        executeConversionTask(entry, task);
    }

    public void convertSingleToAudio(String url, String downloadDirectory, String format, String quality) {
        convertSingleToAudio(url, downloadDirectory, format, quality, false);
    }

    /**
     * Convert single video to media format
     * 
     * @param url - Video URL
     * @param downloadDirectory - Output directory
     * @param format - Media format
     * @param quality - Quality setting
     * @param skipDuplicateCheck - If true, bypass duplicate validation (for retry)
     */
    public void convertSingleToMedia(String url, String downloadDirectory, String format, String quality, boolean skipDuplicateCheck) {
        if (!skipDuplicateCheck && conversionDuplicator.isDuplicate(conversionHistory, url, format, quality)) {
            String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            DuplicateDialog.show(title, format, () -> {
                try { OsActions.openFolder(new File(downloadDirectory)); } catch (Exception ignored) {}
            });
            return;
        }

        String effectiveQuality = quality;

        ConversionEntry entry = createConversionEntry(url, effectiveQuality, format);
        ConversionTask task = new ConversionTask(url, downloadDirectory, format, effectiveQuality,
            outputLine -> processMediaConversionOutput(outputLine, entry, downloadDirectory, format), null);
        executeConversionTask(entry, task);
    }

    public void convertSingleToMedia(String url, String downloadDirectory, String format, String quality) {
        String normUrl = urlValidator.normalizeUrl(url);

        String effectiveQuality = resolveQualityWithUserConsentAndDupCheck(normUrl, format, quality, downloadDirectory);
        if (effectiveQuality == null) {
            return;
        }

        convertSingleToMedia(normUrl, downloadDirectory, format, effectiveQuality, false);
    }


    /**
     * Converts a single video from URL to audio format.
     *
     * @param url - The video URL to convert
     * @param downloadDirectory - The directory to save the audio file
     * @param audioFormat - The desired audio format (e.g., mp3, wav)
     */
    public void convertSingleToAudio(String url, String downloadDirectory, String audioFormat) {
        convertSingleToAudio(url, downloadDirectory, audioFormat, null);
    }


    /**
     * Converts a single video from URL to media format.
     * 
     * @param url - The video URL to convert
     * @param downloadDirectory - The directory to save the media file
     * @param format - The desired media format (mp4, mkv, mov, avi)
     */
    public void convertSingleToMedia(String url, String downloadDirectory, String format) {
        convertSingleToMedia(url, downloadDirectory, format, null);
    }

    /**
     * Creates a new conversion entry and adds to history
     * 
     * @param url - Video URL
     * @return Created ConversionEntry
     */
    private ConversionEntry createConversionEntry(String url, String quality, String format) {
        ConversionEntry entry = new ConversionEntry(url);
        entry.setQuality(quality);
        entry.setFormat(format);
        Platform.runLater(() -> {
            conversionHistory.add(0, entry);
            if (historyListView != null) historyListView.refresh();
        });
        return entry;
    }
    
    /**
     * Updates the status message in a thread-safe manner.
     * 
     * @param message - The status message to display
     */
    private void updateStatus(String message) {
        if (statusCallback == null || message == null) return;
        Platform.runLater(() -> statusCallback.accept(message));
    }

    /**
     * Executes a conversion task and manages its lifecycle.
     * 
     * @param entry - ConversionEntry associated with the task 
     * @param task - ConversionTask instance
     */
    private void executeConversionTask(ConversionEntry entry, ConversionTask task) {
        runningTasks.put(entry, task);
        conversionExecutor.submit(() -> {
            boolean success = false;
            try {
                task.startConversion();
                String st = task.getStatus();
                success = st != null && st.toLowerCase().contains("completed");
            } catch (Exception e) {
                success = false;
            }

            if (success) {
                try {
                    String format = conversionDuplicator.detectFormatFromEntry(entry);
                    if (entry.getFilePath() == null || entry.getFilePath().isBlank()) {
                        String candidate = MediaFileHelper.findMostRecentFile(task.getOutputPath(), format);
                        if (candidate != null) entry.setFilePath(candidate);
                    }
                    if (entry.getFilePath() != null && !entry.isCompleted()) {
                        metadataService.processMetadataInBackground(entry.getFilePath(), entry, task.getOutputPath());
                    }
                } catch (Exception ignored) {}
                String doneTitle = entry.getTitle();
                if (doneTitle == null || doneTitle.isBlank()) {
                    doneTitle = MediaFileHelper.extractTitleFromFilename(entry.getFilePath());
                }
                if (!isBatch) {
                    updateStatus("Done: " + (doneTitle != null ? doneTitle : entry.getYoutubeUrl()));
                }
            } else {
                // capture full log and path
                String fullLog = task.getLog();
                entry.setErrorLog(fullLog != null ? fullLog : ""); // garante conteúdo completo

                try {
                    String baseName = (entry.getTitle() != null && !entry.getTitle().isBlank())
                        ? entry.getTitle().replaceAll("[^a-zA-Z0-9._-]", "_")
                        : "error_" + System.currentTimeMillis();
                    java.nio.file.Path dir = java.nio.file.Paths.get("error_logs");
                    if (!java.nio.file.Files.exists(dir)) java.nio.file.Files.createDirectories(dir);
                    java.nio.file.Path file = dir.resolve(baseName + ".log");
                    java.nio.file.Files.write(file, (fullLog != null ? fullLog : "").getBytes());
                    entry.setErrorLogPath(file.toString());
                } catch (Exception ignored) {}

                // status fora de playlist
                if (!isBatch) {
                    String err = task.getStatus();
                    updateStatus("Failed: " + (err != null && !err.isBlank() ? err : "Conversion failed"));
                }

                Platform.runLater(() -> {
                    entry.setCompleted(true);
                    if (historyListView != null) historyListView.refresh();
                    try { historyManager.saveConversionHistory(conversionHistory); } catch (Exception ignored) {}
                });
            }

            Platform.runLater(() -> {
                entry.setCompleted(true);
                if (historyListView != null) historyListView.refresh();
                try { historyManager.saveConversionHistory(conversionHistory); } catch (Exception ignored) {}
            });
            runningTasks.remove(entry);
            handleBatchCompletion();
        });
    }
    /**
     * Processes output from audio conversion tasks
     * 
     * @param outputLine - Output line from yt-dlp
     * @param entry - Conversion entry
     * @param downloadDirectory - Download directory
     * @param audioFormat - Audio format
     */
    private void processAudioConversionOutput(String outputLine, ConversionEntry entry, String downloadDirectory, String audioFormat) {
        if (outputLine == null) return;
        if (outputLine.toLowerCase().startsWith("error:")) {
            handleConversionError(outputLine, entry);
            return;
        }
        if (outputLine.startsWith("Destination: ")) {
            String path = outputLine.substring("Destination: ".length()).trim();
            entry.setFilePath(path);
        }
        String lower = outputLine.toLowerCase();
        if (outputLine.startsWith("Deleting original file") || lower.contains("100%")) {
            try { coverArtService.postProcessAudioWithCover(entry); } catch (Exception ignored) {}
        } else if (outputLine.contains("[download]")) {
            handleDownloadProgress(outputLine, entry);
        }
    }
    
    /**
     * Processes output from media conversion tasks
     * 
     * @param outputLine - Output line from yt-dlp
     * @param entry - Conversion entry
     * @param downloadDirectory - Download directory
     * @param format - Media format
     */
    private void processMediaConversionOutput(String outputLine, ConversionEntry entry,
        String downloadDirectory, String format) {
        if (outputLine == null) return;

        // Detect erro
        if (outputLine.toLowerCase().startsWith("error:")) {
            handleConversionError(outputLine, entry);
            return;
        }

        // Detect final destination for .avi/.mov
        if (outputLine.contains("[VideoConvertor] Converting video from mp4 to")) {
            int idx = outputLine.indexOf("Destination:");
            if (idx != -1) {
                String dest = outputLine.substring(idx + "Destination:".length()).trim();
                entry.setFilePath(dest);
                Platform.runLater(() -> {
                    if (historyListView != null) historyListView.refresh();
                });
            }
        }
        // Detect final destination for .mp4/.mkv (yt-dlp merge)
        else if (outputLine.contains("[Merger] Merging formats into")) {
            int q1 = outputLine.indexOf('"');
            int q2 = outputLine.lastIndexOf('"');
            if (q1 != -1 && q2 != -1 && q2 > q1) {
                String dest = outputLine.substring(q1 + 1, q2);
                entry.setFilePath(dest);
                Platform.runLater(() -> {
                    if (historyListView != null) historyListView.refresh();
                });
            }
        }
        // Fallback: yt-dlp "Destination: ..."
        else if (outputLine.startsWith("Destination: ")) {
            String path = outputLine.substring("Destination: ".length()).trim();
            entry.setFilePath(path);
            Platform.runLater(() -> {
                if (historyListView != null) historyListView.refresh();
            });
        }
        if (outputLine.startsWith("status: failed")) {
            handleConversionFailure(entry);
        } else if (outputLine.contains("[download]")) {
            handleDownloadProgress(outputLine, entry);
        } else if (outputLine.contains("[merger] merging formats into")) {
            handleVideoMergeComplete(outputLine, entry, downloadDirectory, format);
        } else if (outputLine.startsWith("status: conversion completed successfully.")) {
            handleVideoConversionComplete(entry, downloadDirectory, format);
        }
    }

    /**
     * 
     */
    private static final java.util.Map<String,Integer> QUALITY_TO_HEIGHT = java.util.Map.of(
        "best (1080p+)", 1080,
        "720p", 720,
        "480p", 480,
        "360p", 360,
        "144p", 144,
        "1440p", 1440,
        "2160p", 2160
    );

    private java.util.List<Integer> probeAvailableHeights(String url) {
        java.util.List<Integer> heights = new java.util.ArrayList<>();
        try {
            ProcessBuilder pb = new ProcessBuilder("yt-dlp", "-F", url);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    // linhas tipo: "136 mp4  1280x720 ..."
                    int xIdx = line.indexOf('x');
                    if (xIdx > 0) {
                        // tenta extrair altura após o 'x'
                        String tail = line.substring(xIdx + 1).trim();
                        // número até espaço
                        int end = 0;
                        while (end < tail.length() && Character.isDigit(tail.charAt(end))) end++;
                        if (end > 0) {
                            try {
                                int h = Integer.parseInt(tail.substring(0, end));
                                heights.add(h);
                            } catch (NumberFormatException ignored) {}
                        }
                    }
                }
            }
            p.waitFor();
        } catch (Exception ignored) {}
        // dedup e ordena desc
        java.util.Set<Integer> set = new java.util.HashSet<>(heights);
        java.util.List<Integer> out = new java.util.ArrayList<>(set);
        out.sort(java.util.Comparator.reverseOrder());
        return out;
    }

    private boolean isAudioOnlySource(String url) {
        // trata SoundCloud/links não-YouTube como áudio-only
        String s = url.toLowerCase();
        return s.contains("soundcloud.com");
    }

    private Integer targetHeightFromQuality(String q) {
        if (q == null) return null;
        String k = q.trim().toLowerCase();
        for (String key : QUALITY_TO_HEIGHT.keySet()) {
            if (k.equals(key)) return QUALITY_TO_HEIGHT.get(key);
        }
        // fallback: extrai número como “720p”
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{3,4})\\s*p").matcher(k);
        if (m.find()) return Integer.parseInt(m.group(1));
        if (k.contains("best")) return 1080;
        return null;
    }

    private int chooseClosestHeight(java.util.List<Integer> available, int wanted) {
        if (available == null || available.isEmpty()) return wanted;
        int best = available.get(0);
        int diff = Math.abs(best - wanted);
        for (int h : available) {
            int d = Math.abs(h - wanted);
            if (d < diff) { diff = d; best = h; }
        }
        return best;
    }

    private String qualityLabelForHeight(int h) {
        switch (h) {
            case 2160: return "2160p";
            case 1440: return "1440p";
            case 1080: return "1080p";
            case 720:  return "720p";
            case 480:  return "480p";
            case 360:  return "360p";
            case 144:  return "144p";
            default:   return h + "p";
        }
    }

    // Mantido para compatibilidade: não faz UI no service
    private String adjustVideoQualityIfNeeded(String url, String quality) {
        return quality;
    }

    /**
     * Handles video merge completion (when yt-dlp finishes merging video and audio)
     * 
     * @param outputLine - Output line from yt-dlp
     * @param entry - Conversion entry
     * @param downloadDirectory - Download directory
     * @param format - Video format
     */
    private void handleVideoMergeComplete(String outputLine, ConversionEntry entry,
        String downloadDirectory, String format) {
        int startQuote = outputLine.indexOf('"');
        int endQuote = outputLine.lastIndexOf('"');
        
        if (startQuote != -1 && endQuote > startQuote) {
            String filePath = outputLine.substring(startQuote + 1, endQuote);
            entry.setFilePath(filePath);
            conversionExecutor.submit(() -> metadataService.processMetadataInBackground(filePath, entry, downloadDirectory));
        }
    }

    /**
     * Handles video conversion completion
     * 
     * @param entry - Conversion entry
     * @param downloadDirectory - Download directory
     * @param format - Video format
     */
    private void handleVideoConversionComplete(ConversionEntry entry, String downloadDirectory, String format) {
        Thread videoThread = new Thread(() -> {
            try {
                Thread.sleep(3000);
                String videoPath = MediaFileHelper.findMostRecentFile(downloadDirectory, format);
                if (videoPath != null) {
                    metadataService.processMetadataInBackground(videoPath, entry, downloadDirectory);
                }
            } catch (Exception e) {
                metadataService.handleMetadataProcessingError(entry, e);
            }
        });
        videoThread.start();
    }

    /**
     * Handles conversion errors
     * 
     * @param errorLine - Error message
     * @param entry - Conversion entry
     */
    private void handleConversionError(String errorLine, ConversionEntry entry) {
        Platform.runLater(() -> {
            entry.setTitle(errorLine);
            entry.setCompleted(true);
            entry.setErrorLog(errorLine);
            historyService.updateHistoryAndSave(entry);
        });
    }
    
    /**
     * Handles conversion failure
     * 
     * @param entry - Conversion entry
     */
    private void handleConversionFailure(com.example.controller.models.ConversionEntry entry) {
        handleConversionError(DEFAULT_FAILURE_MESSAGE, entry);
    }

    /**
     * Handles download progress updates
     * 
     * @param outputLine - Output line containing progress
     * @param entry - Conversion entry
     */
    private void handleDownloadProgress(String outputLine, ConversionEntry entry) {
        java.util.regex.Pattern PROGRESS_PATTERN = java.util.regex.Pattern.compile("\\[download\\]\\s+(\\d+(?:\\.\\d+)?)%");
        java.util.regex.Matcher progressMatcher = PROGRESS_PATTERN.matcher(outputLine);
        if (progressMatcher.find()) {
            double progress = Double.parseDouble(progressMatcher.group(1));
            double last = entry.getProgress();
            if (progress != last) {
                Platform.runLater(() -> {
                    entry.setProgress(progress);
                    historyService.updateHistoryAndSave(entry);
                });
            }
        }
    }

    /**
     * Delete selected conversion entries and associated files
     * @param entries - Entries to delete
     */
    public void deleteEntries(java.util.List<ConversionEntry> entries) {
        historyService.deleteEntries(entries);
    }

    /**
     * Delete all files and clear history
     */
    public void deleteAllFilesAndClearHistory() {
        historyService.deleteAllFilesAndClearHistory();
    }

    /**
     * Remove entries without deleting files
     * 
     * @param entries - Entries to remove
     */
    public void removeFromHistory(java.util.List<ConversionEntry> entries) {
        historyService.removeFromHistory(entries);
    }

    /**
     * Persist history (if needed externally)
     */
    public void saveHistory() {
        historyService.saveHistory();
    }

    /**
     * Cancels a conversion
     * 
     * @param entry - Conversion entry to cancel
     */
    public void cancelConversion(ConversionEntry entry) {
        ConversionTask task = runningTasks.get(entry);
        if (task != null) {
            task.cancel();
        }
    }

    /**
     * Checks if URL is a playlist
     * 
     * @param url - URL to check
     * @return true if playlist, false otherwise
     */
    public boolean isPlaylistUrl(String url) {
        return urlValidator.isPlaylistUrl(url);
    }

    /**
     * Gets the playlist processor instance
     * 
     * @return PlaylistProcessor instance
     */
    public PlaylistProcessor getPlaylistProcessor() {
        return playlistProcessor;
    }

    /**
     * Shuts down the conversion service
     */
    public void shutdown() {
        conversionExecutor.shutdown();
    }
    

    /*
     * Opens the downloads folder in the system file manager
     */
    private void openDownloadsFolder() {
        try {
            File downloadsDir = new File("downloads");
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs();
            }
            OsActions.openFolder(downloadsDir);
        } catch (Exception e) {
            System.out.println("Could not open downloads folder: " + e.getMessage());
        }
    }

    /**
     * Updates the cover art for a conversion entry.
     *
     * @param entry - The conversion entry to update
     * @param newImagePath - The path to the new cover art image
     * @param embed - Whether to embed the cover art in the file
     */
    public void updateCoverArt(ConversionEntry entry, String newImagePath, boolean embed) {
        coverArtService.updateCoverArt(entry, newImagePath, embed);
    }

    /**
     * Updates a metadata field for a conversion entry.
     *
     * @param entry - The conversion entry to update
     * @param field - The metadata field name
     * @param value - The new field value
     * @param writeToFile - Whether to persist changes to file
     */
    public void updateMetadataField(ConversionEntry entry, String field, String value, boolean writeToFile) {
        metadataService.updateMetadataField(entry, field, value, writeToFile);
    }

    /*
     * Handles batch completion logic
     */
    private void handleBatchCompletion() {
        if (!isBatch) return;
        pendingBatchConversions--;
        if (pendingBatchConversions <= 0) {
            String title = (currentBatchTitle != null && !currentBatchTitle.isBlank())
                ? currentBatchTitle
                : "Playlist";
            updateStatus("[[BATCH:DONE]] " + title);
            isBatch = false;
            currentBatchTitle = null;
            pendingBatchConversions = 0;
        }
    }

    /**
     * Retry a failed conversion (compatible with ConverterController calls)
     * 
     * @param entry - Failed entry
     * @param downloadDirectory - Destination directory
     */
    public void retryConversion(ConversionEntry entry, String downloadDirectory) {
        if (entry == null) return;

        // Detect original format/quality
        String url = entry.getYoutubeUrl();
        String format = entry.getFormat() != null ? entry.getFormat() : ConversionDuplicator.detectFormatFromEntry(entry);
        String quality = entry.getQuality() != null ? entry.getQuality() : "Best";

        // Check duplicates excluding the failed entry itself
        boolean duplicated = conversionDuplicator.isDuplicateExcludingEntry(
            conversionHistory, entry, url, format, quality
        );
        if (duplicated) {
            String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            DuplicateDialog.show(title, format, () -> {
                try { OsActions.openFolder(new File(downloadDirectory)); } catch (Exception ignored) {}
            });
            Platform.runLater(() -> {
                if (historyListView != null) historyListView.refresh();
                try { historyManager.saveConversionHistory(conversionHistory); } catch (Exception ignored) {}
            });
            return;
        }

        // Clear error state and prepare for retry
        entry.setErrorLog(null);
        entry.setErrorLogPath(null);
        entry.setCompleted(false);
        entry.setProgress(0.0);
        entry.setTitle(LanguageConfig.getInstance().getString("status.loading"));
        entry.setFormat(format);
        entry.setQuality(quality);

        // Update the cell immediately
        Platform.runLater(() -> {
            if (historyListView != null) historyListView.refresh();
            try { historyManager.saveConversionHistory(conversionHistory); } catch (Exception ignored) {}
        });

        // Trigger reconversion based on original format
        if ("mp4".equalsIgnoreCase(format) || "mkv".equalsIgnoreCase(format)
                || "avi".equalsIgnoreCase(format) || "mov".equalsIgnoreCase(format)) {
            convertSingleToMedia(url, downloadDirectory, format, quality);
        } else {
            convertSingleToAudio(url, downloadDirectory, format, quality);
        }
    }

    // Provider de confirmação de qualidade (UI na view)
    public interface QualityConfirmProvider { boolean confirm(String requestedQuality, String adjustedQuality); }
    private QualityConfirmProvider qualityConfirmProvider;
    public void setQualityConfirmProvider(QualityConfirmProvider provider) { this.qualityConfirmProvider = provider; }

    // Retorna a qualidade efetiva confirmada pelo usuário ou null se cancel/duplicado
    private String resolveQualityWithUserConsentAndDupCheck(String url, String format, String requestedQuality, String downloadDirectory) {
        // SoundCloud/áudio-only → só duplicidade direta
        if (isAudioOnlySource(url)) {
            if (conversionDuplicator.isDuplicate(conversionHistory, url, format, requestedQuality)) {
                String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
                DuplicateDialog.show(title, format, () -> {
                    try { OsActions.openFolder(new File(downloadDirectory)); } catch (Exception ignored) {}
                });
                return null;
            }
            return requestedQuality;
        }

        Integer wanted = targetHeightFromQuality(requestedQuality);
        java.util.List<Integer> available = probeAvailableHeights(url);

        String effective = requestedQuality;

        // Se a qualidade exata não existe, calcular a ajustada
        if (wanted != null && available != null && !available.isEmpty() && !available.contains(wanted)) {
            int chosen = chooseClosestHeight(available, wanted);
            final String adjustedQuality = qualityLabelForHeight(chosen);

            // Bloqueia duplicidade antes do alerta
            if (conversionDuplicator.isDuplicate(conversionHistory, url, format, adjustedQuality)) {
                String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
                DuplicateDialog.show(title, format, () -> {
                    try { OsActions.openFolder(new File(downloadDirectory)); } catch (Exception ignored) {}
                });
                return null;
            }

            // Pede confirmação via provider (view)
            boolean ok = (qualityConfirmProvider != null)
                && qualityConfirmProvider.confirm(requestedQuality, adjustedQuality);
            if (!ok) return null;

            effective = adjustedQuality;
        }
        // Checagem final de duplicado
        if (conversionDuplicator.isDuplicate(conversionHistory, url, format, effective)) {
            String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            DuplicateDialog.show(title, format, () -> {
                try { OsActions.openFolder(new File(downloadDirectory)); } catch (Exception ignored) {}
            });
            return null;
        }
        return effective;
    }
}