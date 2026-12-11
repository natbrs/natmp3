package org.natmp3.controller.services.conversion;

import org.natmp3.config.AppConfig;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.config.LanguageConfig;
import org.natmp3.config.UserDirs;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.models.EntryError;
import org.natmp3.controller.services.media.CoverArtService;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.controller.services.media.ThumbnailManager;
import org.natmp3.controller.services.metadata.MetadataEdit;
import org.natmp3.controller.services.metadata.MetadataProcessor;
import org.natmp3.controller.services.metadata.MetadataService;
import org.natmp3.controller.services.playlist.PlaylistProcessor;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.QualityService;
import org.natmp3.controller.services.validation.UrlValidator;
import org.natmp3.controller.storage.HistoryManager;
import org.natmp3.controller.storage.HistoryService;
import org.natmp3.controller.storage.RunJournal;
import org.natmp3.model.ConversionTask;
import org.natmp3.view.cells.error.CellErrorView;
import org.natmp3.view.dialogs.AuthDialog;
import org.natmp3.view.dialogs.DuplicateDialog;
import org.natmp3.view.utils.FileSize;
import org.natmp3.view.utils.OsActions;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.control.ListView;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/*
 * ConversionService orchestrates all conversion operations using specialized processors.
 */
public class ConversionService {
    private final ExecutorService conversionExecutor = Executors.newFixedThreadPool(3);
    private final ConcurrentHashMap<ConversionEntry, ConversionTask> runningTasks = new ConcurrentHashMap<>();
    private final MetadataEdit metadataEdit;
    private final Consumer<String> statusCallback;
    private final ListView<ConversionEntry> historyListView;
    private final ObservableList<ConversionEntry> conversionHistory;
    private final RunJournal runJournal = new RunJournal();
    private volatile boolean shuttingDown = false;

    private final UrlValidator urlValidator;
    private final PlaylistProcessor playlistProcessor;
    private final MetadataProcessor metadataProcessor;
    private final ThumbnailManager thumbnailManager;
    private final HistoryManager historyManager;
    private final CoverArtService coverArtService;
    private final ConversionDuplicator conversionDuplicator;
    private final MetadataService metadataService;
    private final HistoryService historyService;
    private final QualityService qualityService = new QualityService();
    private final YtDlpService ytDlpService;
    private final ToolPathService toolPathService;

    // Default error message
    private static final String DEFAULT_FAILURE_MESSAGE = "Error: Download/conversion failed.";

    // Pattern to extract download progress details from yt-dlp output
    private static final Pattern PROGRESS_DETAIL_PATTERN = Pattern.compile(
            "\\[download\\]\\s+(\\d+(?:\\.\\d+)?)%", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROGRESS_SPEED_PATTERN = Pattern.compile(
            "\\bat\\s+(\\S+(?:\\s*B/s)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern PROGRESS_ETA_PATTERN = Pattern.compile(
            "\\bETA\\s+([0-9:]+|Unknown)", Pattern.CASE_INSENSITIVE);

    // Batch conversion state
    private int pendingBatchConversions = 0;
    private boolean isBatch = false;

    private String currentBatchTitle;
    private QualityConfirmProvider qualityConfirmProvider;
    private Consumer<ConversionResult> resultListener = result -> {
    };

    /**
     * Sets the listener for conversion results.
     * 
     * @param listener - Consumer to handle conversion results
     */
    public void setResultListener(Consumer<ConversionResult> listener) {
        this.resultListener = Objects.requireNonNull(listener);
    }

    /**
     * Constructor for ConversionService
     * 
     * @param historyListView   - ListView to display conversion history
     * @param conversionHistory - ObservableList for conversion history
     * @param statusCallback    - Callback to update status messages
     */
    public ConversionService(ListView<ConversionEntry> historyListView,
            ObservableList<ConversionEntry> conversionHistory,
            Consumer<String> statusCallback) {
        this(historyListView, conversionHistory, statusCallback, new ToolPathService());
    }

    /**
     * Constructor for ConversionService with a specified ToolPathService.
     * 
     * @param historyListView   - ListView to display conversion history
     * @param conversionHistory - ObservableList for conversion history
     * @param statusCallback    - Callback to update status messages
     * @param toolPathService   - Service to manage tool paths
     */
    public ConversionService(ListView<ConversionEntry> historyListView,
            ObservableList<ConversionEntry> conversionHistory,
            Consumer<String> statusCallback, ToolPathService toolPathService) {
        this.toolPathService = Objects.requireNonNull(toolPathService);
        this.metadataEdit = new MetadataEdit(toolPathService);
        this.ytDlpService = new YtDlpService(new PreferencesService(), new UrlValidator(), toolPathService);
        this.historyListView = historyListView;
        this.conversionHistory = conversionHistory;
        this.statusCallback = statusCallback;

        // Initialize ALL specialized processors
        this.urlValidator = new UrlValidator();
        this.playlistProcessor = new PlaylistProcessor(toolPathService);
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
                metadataEdit,
                toolPathService);
        this.conversionDuplicator = new ConversionDuplicator();
        this.metadataService = new MetadataService(
                metadataProcessor,
                metadataEdit,
                coverArtService,
                historyListView,
                conversionHistory,
                historyManager,
                conversionExecutor);
        this.historyService = new HistoryService(conversionHistory, historyListView, historyManager);
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown, "conversion-shutdown"));
    }

    /**
     * Convert video/playlist to audio
     * 
     * @param url               - Source URL
     * @param downloadDirectory - Output directory
     * @param audioFormat       - Format (mp3|wav|flac|aac)
     */
    public void convertToAudio(String url, String downloadDirectory, String audioFormat, String quality) {
        String normUrl = urlValidator.normalizeUrl(url);
        boolean duplicated = conversionDuplicator.isDuplicate(conversionHistory, normUrl, audioFormat, quality);
        if (duplicated) {
            String videoTitle = conversionDuplicator.extractTitleFromUrl(conversionHistory, normUrl);
            DuplicateDialog.show(videoTitle, audioFormat, () -> {
                try {
                    OsActions.openFolder(new File(downloadDirectory));
                } catch (Exception ignored) {
                }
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
     * @param url               - Source URL
     * @param downloadDirectory - Output directory
     * @param format            - Format (mp3|wav|flac|aac|mp4|mkv|mov|avi)
     */
    public void convertToMedia(String url, String downloadDirectory, String format, String quality) {
        String normUrl = urlValidator.normalizeUrl(url);

        if (isPlaylistUrl(normUrl)) {
            convertPlaylistToMedia(normUrl, downloadDirectory, format, quality);
            return;
        }

        String effectiveQuality = resolveQualityWithUserConsent(normUrl, format, quality, downloadDirectory);
        if (effectiveQuality == null) {
            return;
        }

        convertSingleToMedia(normUrl, downloadDirectory, format, effectiveQuality, false);
    }

    /**
     * Convert playlist to audio format
     * 
     * @param playlistUrl       - Playlist URL
     * @param downloadDirectory - Output directory
     * @param audioFormat       - Audio format
     */
    private void convertPlaylistToAudio(String playlistUrl, String downloadDirectory, String audioFormat,
            String quality) {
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
            ConversionBatch batch = new ConversionBatch(currentBatchTitle, resultListener);
            try {
                for (String entryUrl : videoUrls) {
                    convertSingleToAudio(entryUrl, downloadDirectory, audioFormat, quality, false, batch);
                }
            } finally {
                batch.close();
            }
        } catch (Exception e) {
            System.out.println("[ConversionService] Error processing playlist: " + e.getMessage());
            isBatch = false;
            pendingBatchConversions = 0;
            reportPlaylistFailure(playlistUrl, audioFormat, quality, e.getMessage());
        }
    }

    /**
     * Convert playlist to media format
     * 
     * @param playlistUrl       - Playlist URL
     * @param downloadDirectory - Output directory
     * @param format            - Media format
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
            ConversionBatch batch = new ConversionBatch(currentBatchTitle, resultListener);
            try {
                for (String entryUrl : videoUrls) {
                    String normalizedUrl = urlValidator.normalizeUrl(entryUrl);
                    String effectiveQuality = resolveQualityWithUserConsent(normalizedUrl, format, quality,
                            downloadDirectory);
                    if (effectiveQuality != null) {
                        convertSingleToMedia(normalizedUrl, downloadDirectory, format, effectiveQuality, false, batch);
                    }
                }
            } finally {
                batch.close();
            }
        } catch (Exception e) {
            System.out.println("[ConversionService] Error processing playlist: " + e.getMessage());
            isBatch = false;
            pendingBatchConversions = 0;
            reportPlaylistFailure(playlistUrl, format, quality, e.getMessage());
        }
    }

    /**
     * Reports a failure for a playlist conversion attempt.
     * 
     * @param url     - Playlist URL
     * @param format  - Media format
     * @param quality - Quality setting
     * @param message - Error message describing the failure
     */
    public void reportPlaylistFailure(String url, String format, String quality, String message) {
        String raw = (message != null && !message.isBlank()) ? message.trim() : "Playlist processing failed.";
        String text = raw.regionMatches(true, 0, "ERROR:", 0, 6) ? raw : "ERROR: " + raw;

        ConversionEntry entry = createAndRegisterEntry(url, format, quality);
        entry.setErrorCode(EntryError.CONVERSION_FAILED);
        entry.setTitle(text);
        entry.setFilePath(null);
        entry.setProgress(0);
        entry.setCompleted(true);

        String body = text;
        if (url != null && !url.isBlank()) {
            body = "URL: " + url + System.lineSeparator() + System.lineSeparator() + text;
        }
        entry.setErrorLog(body);

        try {
            String baseName = "playlist_" + System.currentTimeMillis();
            synchronized (HistoryManager.ERROR_LOG_LOCK) {
                Path dir = HistoryManager.ERROR_LOG_DIRECTORY;
                Files.createDirectories(dir);
                Path file = dir.resolve(baseName + ".log");
                Files.write(file, body.getBytes());
                entry.setErrorLogPath(file.toString());
            }
        } catch (Exception e) {
            System.err.println("[ConversionService] Could not save playlist error log: " + e.getMessage());
        }

        updateStatus("Failed: " + text);
        historyService.updateHistoryAndSave(entry);
        resultListener.accept(new ConversionResult(url, 0, 1, 0, false));
    }

    /**
     * Convert single video to audio with full metadata processing
     * 
     * @param url                - Video URL
     * @param downloadDirectory  - Output directory
     * @param audioFormat        - Audio format
     * @param quality            - Quality setting
     * @param skipDuplicateCheck - If true, bypass duplicate validation (for retry)
     */
    public void convertSingleToAudio(String url, String downloadDirectory, String format, String quality,
            boolean skipDuplicateCheck) {
        convertSingleToAudio(url, downloadDirectory, format, quality, skipDuplicateCheck, null);
    }

    private void convertSingleToAudio(String url, String downloadDirectory, String format, String quality,
            boolean skipDuplicateCheck, ConversionBatch batch) {
        if (!skipDuplicateCheck && conversionDuplicator.isDuplicate(conversionHistory, url, format, quality)) {
            String videoTitle = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            Platform.runLater(() -> DuplicateDialog.show(videoTitle, format, this::openDownloadsFolder));
            return;
        }
        ConversionEntry entry = createAndRegisterEntry(url, format, quality);
        ConversionTask task = new ConversionTask(url, downloadDirectory, format, quality,
                outputLine -> processAudioConversionOutput(outputLine, entry, downloadDirectory, format), null, null,
                toolPathService);

        entry.setRunToken(task.getRunToken());
        entry.setOutputDir(downloadDirectory);
        saveHistory();

        executeConversionTask(entry, task, batch);
    }

    /**
     * Executes a conversion task and manages its lifecycle.
     * 
     * @param entry - ConversionEntry associated with the task
     * @param task  - ConversionTask instance
     */
    private void executeConversionTask(ConversionEntry entry, ConversionTask task) {
        executeConversionTask(entry, task, null);
    }

    /**
     * Executes a conversion task and manages its lifecycle, optionally notifying a
     * conversion batch.
     * 
     * @param entry - ConversionEntry associated with the task
     * @param task  - ConversionTask instance
     * @param batch - ConversionBatch to notify upon task completion (can be null)
     */
    private void executeConversionTask(ConversionEntry entry, ConversionTask task, ConversionBatch batch) {
        ConversionTask existing = runningTasks.putIfAbsent(entry, task);
        if (existing != null) {
            return;
        }
        if (batch != null) {
            batch.register();
        }
        final String journalToken = task.getRunToken();
        runJournal.begin(journalToken, task.getOutputPath(), task.getFixedOutputStem());
        task.setProcessListener(process -> runJournal.attachProcess(journalToken, process));
        conversionExecutor.submit(() -> {
            boolean success = false;
            try {
                task.startConversion();
                String st = task.getStatus();
                success = st != null && st.toLowerCase().contains("completed");
            } catch (Exception e) {
                System.err.println("[ConversionService] Conversion task failed: " + e.getMessage());
            }
            if (shuttingDown || entry.getErrorCode() == EntryError.INTERRUPTED) {
                AuthDialog.discard(entry.getYoutubeUrl());
                runningTasks.remove(entry, task);
                return;
            }
            boolean cancelled = task.isCancelled() || entry.getErrorCode() == EntryError.CANCELLED;
            if (cancelled) {
                if (task.deleteRunFiles()) {
                    runJournal.end(journalToken);
                } else {
                    System.err.println("[ConversionService] Could not clean cancelled run " + journalToken);
                }
                applyCancelledState(entry);
            } else if (success) {
                try {
                    String verified = task.getLastOutputFile();
                    if (verified != null && new File(verified).isFile()) {
                        if (entry.getFormat() != null
                                && entry.getFormat().matches("(?i)mp4|mkv|avi|mov")) {
                            entry.setQuality(task.getActualVideoQuality());
                        }
                        updateEntryOutputState(entry, verified);
                    }
                    if (entry.getFilePath() != null && !entry.isCompleted()) {
                        updateStage(entry, "status.stage.metadata");
                        metadataService.processMetadataInBackground(entry.getFilePath(), entry, task.getOutputPath());
                    }
                } catch (Exception ignored) {
                }
                if (shuttingDown || entry.getErrorCode() == EntryError.INTERRUPTED) {
                    AuthDialog.discard(entry.getYoutubeUrl());
                    runningTasks.remove(entry, task);
                    return;
                }
                if (task.isCancelled() || entry.getErrorCode() == EntryError.CANCELLED) {
                    if (task.deleteRunFiles()) {
                        runJournal.end(journalToken);
                    } else {
                        System.err.println("[ConversionService] Could not clean cancelled run " + journalToken);
                    }
                    applyCancelledState(entry);
                } else {
                    deleteLeftoverTempCopy(entry.getFilePath());
                    deleteSidecars(entry.getFilePath(), entry.getFormat());
                    entry.clearError();
                    runJournal.end(journalToken);
                    String doneTitle = entry.getTitle();
                    if (doneTitle == null || doneTitle.isBlank()) {
                        doneTitle = MediaFileHelper.extractTitleFromFilename(entry.getFilePath());
                    }
                    if (!isBatch) {
                        updateStatus("Done: " + (doneTitle != null ? doneTitle : entry.getYoutubeUrl()));
                    }
                }
            } else {
                if (task.deleteRunFiles()) {
                    runJournal.end(journalToken);
                } else {
                    System.err.println("[ConversionService] Could not clean failed run " + journalToken);
                }
                String fullLog = task.getLog();
                entry.setErrorLog(fullLog != null ? fullLog : "");
                entry.setErrorCode(EntryError.CONVERSION_FAILED);
                entry.setFilePath(null);
                String currentTitle = entry.getTitle();
                boolean hasErrorTitle = currentTitle != null
                        && !currentTitle.isBlank()
                        && CellErrorView.isErrorTitle(currentTitle);
                String finalTitle = currentTitle;
                if (!hasErrorTitle || isGenericFailureTitle(currentTitle)) {
                    String specific = (fullLog != null && fullLog.contains("ERROR:"))
                            ? normalizeDisplayError(extractFirstErrorLine(fullLog))
                            : null;
                    if (specific != null && !specific.isBlank() && !specific.equals(DEFAULT_FAILURE_MESSAGE)) {
                        finalTitle = specific;
                    } else if (!hasErrorTitle) {
                        String err = task.getStatus();
                        finalTitle = (err != null && !err.isBlank() && CellErrorView.isErrorTitle(err))
                                ? err
                                : "ERROR: " + DEFAULT_FAILURE_MESSAGE;
                    }
                }
                entry.setTitle(finalTitle);
                try {
                    String baseName = errorLogFileName(entry.getTitle());
                    synchronized (HistoryManager.ERROR_LOG_LOCK) {
                        Path dir = HistoryManager.ERROR_LOG_DIRECTORY;
                        Files.createDirectories(dir);
                        Path file = dir.resolve(baseName + ".log");
                        Files.write(file,
                                (fullLog != null ? fullLog : "").getBytes(StandardCharsets.UTF_8));
                        entry.setErrorLogPath(file.toString());
                    }
                } catch (IOException e) {
                    System.err.println("[ConversionService] Could not save error log: " + e.getMessage());
                }
                if (!isBatch) {
                    updateStatus("Failed: " + entry.getTitle());
                }
            }
            Platform.runLater(() -> Platform.runLater(() -> {
                if (entry.getErrorCode() != EntryError.CANCELLED) {
                    entry.setCompleted(true);
                }
                entry.clearStageState();
                int idx = conversionHistory.indexOf(entry);
                if (idx >= 0) {
                    conversionHistory.remove(idx);
                    conversionHistory.add(idx, entry);
                } else if (historyListView != null) {
                    historyListView.refresh();
                }
                try {
                    historyManager.saveConversionHistory(conversionHistory);
                } catch (Exception ignored) {
                }
                boolean wasCancelled = entry.getErrorCode() == EntryError.CANCELLED;
                boolean succeeded = !wasCancelled && !entry.hasError();
                if (batch != null) {
                    batch.finish(succeeded, wasCancelled);
                } else if (entry.getErrorCode() != EntryError.INTERRUPTED) {
                    resultListener.accept(ConversionResult.forEntry(entry));
                }
                if (entry.hasError()
                        && entry.getErrorCode() != EntryError.CANCELLED
                        && entry.getErrorCode() != EntryError.INTERRUPTED) {
                    AuthDialog.presentAfterCell(entry.getYoutubeUrl());
                } else {
                    AuthDialog.discard(entry.getYoutubeUrl());
                }
            }));
            runningTasks.remove(entry, task);
            handleBatchCompletion();
        });
    }

    /**
     * Generates a safe file name for an error log based on the given title and the
     * current timestamp.
     * 
     * @param title - The title to base the error log file name on.
     * @return The generated safe file name for the error log.
     */
    private static String errorLogFileName(String title) {
        String stamp = Long.toString(System.currentTimeMillis());
        String raw = title == null ? "" : title.replaceAll("[^a-zA-Z0-9._-]", "_").replaceAll("_+", "_");
        if (raw.length() > 48) {
            raw = raw.substring(0, 48);
        }
        raw = raw.replaceAll("^[._]+|[._]+$", "");
        if (raw.isBlank()) {
            raw = "error";
        }
        return raw + "_" + stamp;
    }

    /**
     * Deletes sidecar files associated with the given media file.
     * 
     * @param filePath - The path to the media file whose sidecar files should be
     *                 deleted.
     * @param format   - The format of the media file (e.g., "mp3", "m4a").
     */
    private void deleteSidecars(String filePath, String format) {
        if (filePath == null || filePath.isBlank())
            return;
        File file = new File(filePath);
        File parent = file.getParentFile();
        if (parent == null || !parent.isDirectory())
            return;
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String stem = (dot > 0 ? name.substring(0, dot) : name).toLowerCase(Locale.ROOT);
        boolean audio = format != null && format.matches("(?i)mp3|m4a|aac|flac|wav|opus|ogg");
        File[] files = parent.listFiles();
        if (files == null)
            return;
        for (File candidate : files) {
            if (!candidate.isFile())
                continue;
            String lower = candidate.getName().toLowerCase(Locale.ROOT);
            if (lower.equals(name.toLowerCase(Locale.ROOT)))
                continue;
            if (!lower.startsWith(stem + ".") && !lower.startsWith(stem + ".info."))
                continue;
            boolean sidecar = lower.endsWith(".info.json") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                    || lower.endsWith(".webp") || lower.endsWith(".image") || lower.endsWith(".part")
                    || lower.endsWith(".ytdl") || (audio && (lower.endsWith(".webm") || lower.endsWith(".m4a")));
            if (sidecar)
                candidate.delete();
        }
    }

    /**
     * Applies the cancelled state to the given conversion entry.
     * 
     * @param entry - The conversion entry to apply the cancelled state to.
     */
    private void applyCancelledState(ConversionEntry entry) {
        if (entry == null)
            return;
        entry.setErrorCode(EntryError.CANCELLED);
        entry.setFilePath(null);
        entry.setProgress(0.0);
        entry.clearStageState();
        entry.setCompleted(true);
        String cancelMessage = LanguageConfig.getInstance().getString("error.cancelled");
        entry.setTitle(cancelMessage != null && !cancelMessage.isBlank()
                ? cancelMessage
                : "ERROR: Conversion cancelled by user.");
    }

    /**
     * Checks whether a failure title is generic.
     * 
     * @param title - The failure title to check.
     * @return true if the title is generic.
     */
    private boolean isGenericFailureTitle(String title) {
        if (title == null)
            return true;
        String t = title.trim().toLowerCase();
        return t.equals(DEFAULT_FAILURE_MESSAGE.trim().toLowerCase()) || t.contains("failed to download media");
    }

    /**
     * Extracts the first error line from a log string.
     * 
     * @param log - The log string to extract the error from.
     * @return The first error line found in the log, or a default failure message
     *         if none is found.
     */
    private String extractFirstErrorLine(String log) {
        if (log == null)
            return DEFAULT_FAILURE_MESSAGE;
        for (String line : log.split("\n")) {
            if (line.trim().toUpperCase().startsWith("ERROR:")) {
                return line.trim();
            }
        }
        return DEFAULT_FAILURE_MESSAGE;
    }

    /**
     * Processes output from audio conversion tasks
     * 
     * @param outputLine        - Output line from yt-dlp
     * @param entry             - Conversion entry
     * @param downloadDirectory - Download directory
     * @param audioFormat       - Audio format
     */
    private void processAudioConversionOutput(String outputLine, ConversionEntry entry, String downloadDirectory,
            String audioFormat) {
        if (outputLine == null)
            return;

        String lower = outputLine.toLowerCase();

        // Handle as error only if not a "recoverable" error
        if (lower.startsWith("error:")) {
            if (isRecoverableFsRuntimeError(lower)
                    || lower.contains("requested format is not available")
                    || lower.contains("unable to obtain file audio codec")
                    || lower.contains("yt-dlp exited with code")) {
                return;
            }
            handleConversionError(outputLine, entry);
            return;
        }
        if (outputLine.startsWith("Destination: ")) {
            String path = outputLine.substring("Destination: ".length()).trim();
            updateEntryOutputState(entry, path);
        }
        if (outputLine.startsWith("[ExtractAudio] Destination: ")) {
            String path = outputLine.substring("[ExtractAudio] Destination: ".length()).trim();
            updateEntryOutputState(entry, path);
        }
        if (outputLine.contains("[ExtractAudio]")) {
            updateStage(entry, "status.stage.extracting");
        }
        if (outputLine.contains("[download]")) {
            handleDownloadProgress(outputLine, entry);
        }
    }

    /**
     * Processes output from media conversion tasks
     * 
     * @param outputLine        - Output line from yt-dlp
     * @param entry             - Conversion entry
     * @param downloadDirectory - Download directory
     * @param format            - Media format
     */
    private void processMediaConversionOutput(String outputLine, ConversionEntry entry,
            String downloadDirectory, String format) {
        if (outputLine == null || outputLine.isBlank())
            return;

        String lower = outputLine.toLowerCase();

        // Detect real error
        if (lower.startsWith("error:") || lower.contains("error:")) {
            if (isRecoverableFsRuntimeError(lower)
                    || lower.contains("requested format is not available")
                    || lower.contains("unable to obtain file audio codec")
                    || lower.contains("yt-dlp exited with code")) {
                // ignore recoverable errors; fallback may still work
                return;
            }
            handleConversionError(outputLine, entry);
            return;
        }

        // Detect final destination for remuxed formats (e.g. .mp4->.avi) - yt-dlp
        // "[VideoRemuxer] Destination: ..."
        if (outputLine != null
                && outputLine.contains("[VideoRemuxer]")
                && outputLine.contains("Destination:")) {

            int idx = outputLine.lastIndexOf("Destination:");
            if (idx != -1) {
                String dest = outputLine.substring(idx + "Destination:".length()).trim();
                if (!dest.isBlank() && entry != null) {
                    entry.setFilePath(dest);

                    // optional, but helps UI not depend solely on filePath
                    String ext = MediaFileHelper.getFileExtension(dest);
                    if (ext != null && !ext.isBlank()) {
                        entry.setFormat(ext);
                        updateStage(entry, "status.stage.converting");
                    }

                    Platform.runLater(() -> {
                        if (historyListView != null)
                            historyListView.refresh();
                    });
                }
            }
            return;
        }

        // Detect final destination for converted formats (e.g. webm -> avi/mov)
        if (outputLine.contains("[VideoConvertor]") && outputLine.contains("Destination:")) {
            int idx = outputLine.lastIndexOf("Destination:");
            if (idx != -1) {
                String dest = outputLine.substring(idx + "Destination:".length()).trim();
                if (!dest.isBlank()) {
                    updateEntryOutputState(entry, dest);
                    updateStage(entry, "status.stage.converting");
                }
            }
        }
        // Metadata post-processor line points to authoritative final file path
        else if (outputLine.contains("[Metadata]") && outputLine.contains("Adding metadata to \"")) {
            String trimmedLine = outputLine.trim();
            if (trimmedLine.endsWith("\"")) {
                int q1 = trimmedLine.indexOf('"');
                int q2 = trimmedLine.lastIndexOf('"');
                if (q1 != -1 && q2 != -1 && q2 > q1) {
                    String dest = trimmedLine.substring(q1 + 1, q2).trim();
                    if (!dest.isBlank()) {
                        updateEntryOutputState(entry, dest);
                    }
                }
            }
        }
        // Detect final destination for .mp4/.mkv (yt-dlp merge)
        else if (outputLine.contains("[Merger] Merging formats into")) {
            int q1 = outputLine.indexOf('"');
            int q2 = outputLine.lastIndexOf('"');
            if (q1 != -1 && q2 != -1 && q2 > q1) {
                String dest = outputLine.substring(q1 + 1, q2);
                // For AVI/MOV, merger output is an intermediate WEBM that will be converted
                // later.
                if (!isAviOrMov(format)) {
                    updateEntryOutputState(entry, dest);
                    updateStage(entry, "status.stage.merging");
                }
            }
        }
        // Detect final destination for remuxed formats (e.g. .mp4->.avi) - yt-dlp
        // "Destination: ..."
        else if (outputLine.startsWith("Destination: ")) {
            String path = outputLine.substring("Destination: ".length()).trim();
            if (!isIntermediateDestination(path)) {
                updateEntryOutputState(entry, path);
            }
        }
        if (outputLine.startsWith("status: failed")) {
            handleConversionFailure(entry);
        } else if (outputLine.contains("[download]")) {
            handleDownloadProgress(outputLine, entry);
        } else if (outputLine.startsWith("status: conversion completed successfully.")) {
            handleVideoConversionComplete(entry, downloadDirectory, format);
        }
    }

    /**
     * Updates entry output path/format and immediately refreshes UI and persisted
     * history.
     * 
     * @param entry    - The conversion entry to update.
     * @param filePath - The new file path to set for the entry.
     */
    private void updateEntryOutputState(ConversionEntry entry, String filePath) {
        if (entry == null || filePath == null || filePath.isBlank())
            return;
        entry.setFilePath(filePath);
        String ext = MediaFileHelper.getFileExtension(filePath);
        if (ext != null && !ext.isBlank()) {
            entry.setFormat(ext);
        }
        String resolvedSize = FileSize.sizeForPath(filePath);
        if (resolvedSize != null && !resolvedSize.isBlank()) {
            entry.setSizeDisplay(resolvedSize);
        } else {
            entry.setSizeDisplay(null);
        }
        Platform.runLater(() -> {
            if (historyListView != null)
                historyListView.refresh();
            try {
                historyManager.saveConversionHistory(conversionHistory);
            } catch (Exception ignored) {
            }
        });
    }

    /**
     * Returns true for containers that use a WEBM intermediate before final
     * conversion.
     * 
     * @param format - Media format
     */
    private boolean isAviOrMov(String format) {
        return "avi".equalsIgnoreCase(format) || "mov".equalsIgnoreCase(format);
    }

    /**
     * Returns true when destination path points to a fragment/intermediate media
     * file.
     * 
     * @param path - Destination path
     */
    private boolean isIntermediateDestination(String path) {
        if (path == null || path.isBlank())
            return false;
        String lower = path.toLowerCase();
        return lower.matches(".*\\.f\\d+\\..+");
    }

    /**
     * Detects transient filesystem move/rename errors that can happen during
     * post-processing
     * even when the final output ends up being produced successfully.
     * 
     * @param lower - Lowercase output line from yt-dlp
     * @return true if the error is likely recoverable, false otherwise
     */
    private boolean isRecoverableFsRuntimeError(String lower) {
        if (lower == null || lower.isBlank())
            return false;

        boolean fsMoveIssue = lower.contains("->")
                && (lower.contains("access is denied") || lower.contains("no such file or directory"));
        if (!fsMoveIssue)
            return false;

        return lower.contains(".temp.")
                || lower.contains(".part")
                || lower.contains(".webm")
                || lower.contains(".m4a")
                || lower.contains(".mp3")
                || lower.contains(".mp4");
    }

    /**
     * Retry a failed conversion (compatible with ConverterController calls)
     * 
     * @param entry             - Failed entry
     * @param downloadDirectory - Destination directory
     */
    public void retryConversion(ConversionEntry entry, String downloadDirectory) {
        if (entry == null)
            return;
        if (runningTasks.containsKey(entry))
            return;

        RetryTarget retryTarget = resolveRetryTarget(entry, downloadDirectory);
        if (retryTarget.filePath == null || retryTarget.filePath.isBlank()) {
            // No output file was ever produced
            String freshUrl = entry.getYoutubeUrl();
            if (freshUrl == null || freshUrl.isBlank()) {
                handleConversionError("Error: Could not resolve retry target file.", entry);
                return;
            }
            String freshFormat = entry.getFormat() != null ? entry.getFormat()
                    : ConversionDuplicator.detectFormatFromEntry(entry);
            String freshQuality = entry.getQuality() != null ? entry.getQuality() : "Best";
            entry.clearError();
            entry.setCompleted(false);
            entry.setProgress(0.0);
            entry.setTitle(LanguageConfig.getInstance().getString("status.loading"));
            entry.setFormat(freshFormat);
            entry.setQuality(freshQuality);
            entry.setStageKey("status.stage.starting");
            Platform.runLater(() -> {
                if (historyListView != null)
                    historyListView.refresh();
                try {
                    historyManager.saveConversionHistory(conversionHistory);
                } catch (Exception ignored) {
                }
            });
            runConversionOnExistingEntry(entry, downloadDirectory, freshFormat, freshQuality);
            return;
        }

        entry.setFilePath(retryTarget.filePath);

        if (retryTarget.existingFile.exists() && retryTarget.existingFile.isFile()) {
            try {
                Files.delete(retryTarget.existingFile.toPath());
            } catch (Exception ex) {
                handleConversionError("Error: Target file is locked or cannot be replaced.", entry);
                return;
            }
        }

        String url = entry.getYoutubeUrl();
        String format = entry.getFormat() != null ? entry.getFormat()
                : ConversionDuplicator.detectFormatFromEntry(entry);
        String quality = entry.getQuality() != null ? entry.getQuality() : "Best";

        boolean duplicated = conversionDuplicator.isDuplicateExcludingEntry(
                conversionHistory, entry, url, format, quality);
        if (duplicated) {
            String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            DuplicateDialog.show(title, format, () -> {
                try {
                    OsActions.openFolder(new File(downloadDirectory));
                } catch (Exception ignored) {
                }
            });
            Platform.runLater(() -> {
                if (historyListView != null)
                    historyListView.refresh();
                try {
                    historyManager.saveConversionHistory(conversionHistory);
                } catch (Exception ignored) {
                }
            });
            return;
        }
        entry.clearError();
        entry.setCompleted(false);
        entry.setProgress(0.0);
        entry.setTitle(LanguageConfig.getInstance().getString("status.loading"));
        entry.setFormat(format);
        entry.setQuality(quality);
        entry.setStageKey("status.stage.starting");

        Platform.runLater(() -> {
            if (historyListView != null)
                historyListView.refresh();
            try {
                historyManager.saveConversionHistory(conversionHistory);
            } catch (Exception ignored) {
            }
        });

        runConversionOnExistingEntry(entry, downloadDirectory, format, quality);
    }

    /**
     * Resolves quality with user consent and duplicate check
     * 
     * @param url               - Video URL
     * @param format            - Media format
     * @param requestedQuality  - Requested quality
     * @param downloadDirectory - Download directory
     * @return Effective quality or null if cancelled
     */
    private String resolveQualityWithUserConsent(String url, String format, String requestedQuality,
            String downloadDirectory) {
        if (qualityService.isAudioOnlySource(url)) {
            if (conversionDuplicator.isDuplicate(conversionHistory, url, format, requestedQuality)) {
                String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
                DuplicateDialog.show(title, format, () -> {
                    try {
                        OsActions.openFolder(new File(downloadDirectory));
                    } catch (Exception ignored) {
                    }
                });
                return null;
            }
            return requestedQuality;
        }

        Integer wanted = QualityService.targetHeightFromQuality(requestedQuality);
        String effective = requestedQuality;

        if (wanted != null) {
            List<String> probeArgs = new ArrayList<>();
            ytDlpService.injectProbeArgs(url, probeArgs);

            List<Integer> heights = QualityService.probeAvailableHeights(url, probeArgs, toolPathService);
            boolean youtube = "youtube".equalsIgnoreCase(urlValidator.extractPlatformKey(url));
            List<Integer> tiers = youtube ? QualityService.toTiers(heights) : heights;
            int wantedTier = youtube ? QualityService.tierForHeight(wanted) : wanted;

            if (!tiers.isEmpty() && !tiers.contains(wantedTier)) {
                int chosen = QualityService.chooseClosestHeight(tiers, wantedTier);
                final String adjustedQuality = QualityService.qualityLabelForHeight(chosen);

                if (conversionDuplicator.isDuplicate(conversionHistory, url, format, adjustedQuality)) {
                    String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
                    DuplicateDialog.show(title, format, () -> {
                        try {
                            OsActions.openFolder(new File(downloadDirectory));
                        } catch (Exception ignored) {
                        }
                    });
                    return null;
                }

                boolean ok = (qualityConfirmProvider != null)
                        && qualityConfirmProvider.confirm(requestedQuality, adjustedQuality);
                if (!ok)
                    return null;
                effective = adjustedQuality;
            }
        }

        if (conversionDuplicator.isDuplicate(conversionHistory, url, format, effective)) {
            String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            DuplicateDialog.show(title, format, () -> {
                try {
                    OsActions.openFolder(new File(downloadDirectory));
                } catch (Exception ignored) {
                }
            });
            return null;
        }
        return effective;
    }

    /**
     * Convert single video to media format
     * 
     * @param url                - Video URL
     * @param downloadDirectory  - Output directory
     * @param format             - Media format
     * @param quality            - Quality setting
     * @param skipDuplicateCheck - If true, bypass duplicate validation (for retry)
     */
    public void convertSingleToMedia(String url, String downloadDirectory, String format, String quality,
            boolean skipDuplicateCheck) {
        convertSingleToMedia(url, downloadDirectory, format, quality, skipDuplicateCheck, null);
    }

    /**
     * Converts a single video to media format, optionally notifying a conversion
     * batch.
     * 
     * @param url                - Video URL
     * @param downloadDirectory  - Output directory
     * @param format             - Media format
     * @param quality            - Quality setting
     * @param skipDuplicateCheck - If true, bypass duplicate validation (for retry)
     * @param batch              - ConversionBatch to notify upon task completion
     *                           (can be null)
     */
    private void convertSingleToMedia(String url, String downloadDirectory, String format, String quality,
            boolean skipDuplicateCheck, ConversionBatch batch) {
        if (!skipDuplicateCheck && conversionDuplicator.isDuplicate(conversionHistory, url, format, quality)) {
            String title = conversionDuplicator.extractTitleFromUrl(conversionHistory, url);
            DuplicateDialog.show(title, format, () -> {
                try {
                    OsActions.openFolder(new File(downloadDirectory));
                } catch (Exception ignored) {
                }
            });
            return;
        }

        String effectiveQuality = quality;

        ConversionEntry entry = createAndRegisterEntry(url, format, effectiveQuality);
        ConversionTask task = new ConversionTask(url, downloadDirectory, format, effectiveQuality,
                outputLine -> processMediaConversionOutput(outputLine, entry, downloadDirectory, format), null, null,
                toolPathService);

        entry.setRunToken(task.getRunToken());
        entry.setOutputDir(downloadDirectory);
        saveHistory();

        executeConversionTask(entry, task, batch);
    }

    /**
     * Runs the conversion on an existing entry.
     * 
     * @param entry             - Conversion entry to process
     * @param downloadDirectory - Download directory
     * @param format            - Media format
     * @param quality           - Quality setting
     */
    private void runConversionOnExistingEntry(ConversionEntry entry, String downloadDirectory, String format,
            String quality) {
        boolean isVideoFormat = "mp4".equalsIgnoreCase(format) || "mkv".equalsIgnoreCase(format)
                || "avi".equalsIgnoreCase(format) || "mov".equalsIgnoreCase(format);
        String retryTemplate = buildRetryOutputTemplate(entry, downloadDirectory);

        ConversionTask task = new ConversionTask(
                entry.getYoutubeUrl(), downloadDirectory, format, quality,
                outputLine -> {
                    if (isVideoFormat) {
                        processMediaConversionOutput(outputLine, entry, downloadDirectory, format);
                    } else {
                        processAudioConversionOutput(outputLine, entry, downloadDirectory, format);
                    }
                },
                null,
                retryTemplate,
                toolPathService);
        entry.setRunToken(task.getRunToken());
        entry.setOutputDir(downloadDirectory);
        saveHistory();
        executeConversionTask(entry, task);
    }

    /**
     * For retries, keep writing to the same base filename to replace the original
     * file.
     */
    private String buildRetryOutputTemplate(ConversionEntry entry, String downloadDirectory) {
        if (entry == null) {
            return null;
        }
        try {
            RetryTarget retryTarget = resolveRetryTarget(entry, downloadDirectory);
            if (retryTarget.filePath == null || retryTarget.filePath.isBlank()) {
                return null;
            }
            File existing = new File(retryTarget.filePath);
            if (!existing.exists() || !existing.isFile()) {
                return null;
            }
            String parent = existing.getParent();
            if (parent == null || parent.isBlank()) {
                parent = downloadDirectory;
            }
            String fileName = existing.getName();
            int dot = fileName.lastIndexOf('.');
            String stem = dot > 0 ? fileName.substring(0, dot) : fileName;
            return new File(parent, stem + ".%(ext)s").getAbsolutePath();
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Resolves the retry target file path and existing file for a given conversion
     * entry.
     * 
     * @param entry             - Conversion entry to resolve
     * @param downloadDirectory - Download directory to use if the entry's file path
     *                          is invalid
     * @return RetryTarget containing the resolved file path and existing file
     */
    private RetryTarget resolveRetryTarget(ConversionEntry entry, String downloadDirectory) {
        String fp = entry != null ? entry.getFilePath() : null;
        if (fp == null || fp.isBlank()) {
            return new RetryTarget(null, new File(""));
        }

        File raw = new File(fp);
        File parent = raw.getParentFile();
        if (parent == null || !parent.exists()) {
            parent = (downloadDirectory != null && !downloadDirectory.isBlank()) ? new File(downloadDirectory)
                    : raw.getParentFile();
        }

        File resolved = raw;
        if ((resolved == null || !resolved.exists()) && parent != null && parent.exists()) {
            File candidate = findExistingRetryFileBySuffix(raw, parent);
            if (candidate != null) {
                resolved = candidate;
            }
        }

        if (resolved != null && !resolved.exists()) {
            resolved = null;
        }

        if (resolved == null) {
            return new RetryTarget(null, new File(""));
        }
        return new RetryTarget(resolved.getAbsolutePath(), resolved);
    }

    /**
     * Finds an existing file in the parent directory that matches the suffix of the
     * raw target file.
     * 
     * @param rawTarget - The raw target file to match against
     * @param parentDir - The parent directory to search for existing files
     * @return The existing file that matches the suffix, or null if none found
     */
    private File findExistingRetryFileBySuffix(File rawTarget, File parentDir) {
        try {
            String rawName = rawTarget.getName();
            int dot = rawName.lastIndexOf('.');
            if (dot <= 0)
                return null;

            String stem = rawName.substring(0, dot);
            String ext = rawName.substring(dot + 1).toLowerCase();

            Pattern p = Pattern.compile("_(\\d+_kbps|best|\\d{3,4}p)_([A-Za-z0-9_-]{6,20})_(\\d{10,20})$",
                    Pattern.CASE_INSENSITIVE);
            Matcher m = p.matcher(stem);
            if (!m.find())
                return null;

            String suffix = stem.substring(m.start());
            File[] files = parentDir.listFiles((dir, name) -> {
                if (name == null)
                    return false;
                String lower = name.toLowerCase();
                if (!lower.endsWith("." + ext))
                    return false;
                int nameDot = name.lastIndexOf('.');
                if (nameDot <= 0)
                    return false;
                String nameStem = name.substring(0, nameDot);
                return nameStem.endsWith(suffix);
            });

            if (files == null || files.length == 0)
                return null;

            File best = files[0];
            for (int i = 1; i < files.length; i++) {
                if (files[i].lastModified() > best.lastModified()) {
                    best = files[i];
                }
            }
            return best;
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Represents the target file for a retry operation, including the resolved file
     * path and any existing file.
     */
    private static final class RetryTarget {
        private final String filePath;
        private final File existingFile;

        /**
         * Constructor for RetryTarget
         * 
         * @param filePath     - Resolved file path for retry
         * @param existingFile - Existing file that may be replaced during retry
         */
        private RetryTarget(String filePath, File existingFile) {
            this.filePath = filePath;
            this.existingFile = existingFile;
        }
    }

    /**
     * Handles video conversion completion
     * 
     * @param entry             - Conversion entry
     * @param downloadDirectory - Download directory
     * @param format            - Video format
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
     * Creates a new ConversionEntry, registers it in the history, and returns it.
     * 
     * @param url     - YouTube URL for the conversion
     * @param format  - Desired output format (e.g., "mp3", "mp4")
     * @param quality - Desired quality (e.g., "best", "128k")
     * @return The created ConversionEntry instance
     */
    private ConversionEntry createAndRegisterEntry(String url, String format, String quality) {
        ConversionEntry entry = new ConversionEntry(url);
        entry.setFormat(format);
        entry.setQuality(quality);
        entry.setStageKey("status.stage.starting");

        if (entry.getComment() == null || entry.getComment().isBlank()) {
            entry.setComment(entry.getYoutubeUrl());
        }

        Platform.runLater(() -> {
            conversionHistory.add(0, entry);
            if (historyListView != null) {
                historyListView.refresh();
            }
        });

        return entry;
    }

    /**
     * Handles download progress
     * 
     * @param outputLine - Output line containing progress
     * @param entry      - Conversion entry
     */
    private void handleDownloadProgress(String outputLine, ConversionEntry entry) {
        if (outputLine == null || entry == null)
            return;
        DownloadProgress progress = parseDownloadProgress(outputLine);
        if (progress == null)
            return;

        Platform.runLater(() -> {
            if (entry.isCompleted() || entry.hasError())
                return;
            boolean changed = progress.percent() != entry.getProgress()
                    || !Objects.equals(progress.speed(), entry.getDownloadSpeed())
                    || !Objects.equals(progress.eta(), entry.getEta())
                    || !"status.stage.downloading".equals(entry.getStageKey());
            if (changed) {
                entry.setProgress(progress.percent());
                entry.setDownloadSpeed(progress.speed());
                entry.setEta(progress.eta());
                entry.setStageKey("status.stage.downloading");
                historyService.updateHistoryAndSave(entry);
            }
        });
    }

    /**
     * Represents the download progress of a conversion task.
     *
     * @param percent - The download progress percentage.
     * @param speed   - The current download speed.
     * @param eta     - The estimated time remaining.
     */
    static record DownloadProgress(double percent, String speed, String eta) {
    }

    /**
     * Parses the download progress from an output line.
     *
     * @param outputLine - The output line containing progress information.
     * @return A DownloadProgress object if parsing is successful, null otherwise.
     */
    static DownloadProgress parseDownloadProgress(String outputLine) {
        Matcher matcher = PROGRESS_DETAIL_PATTERN.matcher(outputLine);
        if (!matcher.find())
            return null;
        Matcher speedMatcher = PROGRESS_SPEED_PATTERN.matcher(outputLine);
        Matcher etaMatcher = PROGRESS_ETA_PATTERN.matcher(outputLine);
        String speed = speedMatcher.find() ? speedMatcher.group(1).trim() : null;
        String eta = etaMatcher.find() ? etaMatcher.group(1).trim() : null;
        if (speed != null && speed.toLowerCase(Locale.ROOT).contains("unknown"))
            speed = null;
        if ("Unknown".equalsIgnoreCase(eta))
            eta = null;
        return new DownloadProgress(Double.parseDouble(matcher.group(1)), speed, eta);
    }

    /**
     * Updates the stage of a conversion entry.
     *
     * @param entry - The conversion entry to update.
     * @param stage - The new stage key.
     */
    private void updateStage(ConversionEntry entry, String stage) {
        Platform.runLater(() -> {
            if (entry.isCompleted() || entry.hasError())
                return;
            entry.setStageKey(stage);
            entry.setDownloadSpeed(null);
            entry.setEta(null);
            if (historyListView != null)
                historyListView.refresh();
        });
    }

    /**
     * Cancels a conversion
     * 
     * @param entry - Conversion entry to cancel
     */
    public void cancelConversion(ConversionEntry entry) {
        if (entry != null) {
            applyCancelledState(entry);
        }
        ConversionTask task = runningTasks.get(entry);
        if (task != null) {
            task.cancel();
        }
        try {
            if (entry != null) {
                ThumbnailManager.deleteManaged(entry.getThumbnail());
                entry.setThumbnail(null);
            }
        } catch (Exception ignored) {
        }
        historyService.updateHistoryAndSave(entry);
    }

    /**
     * Checks if the given URL can be converted.
     * 
     * @param url - The URL to check
     * @return true if the URL can be converted, false otherwise
     */
    public boolean canConvertUrl(String url) {
        if (url == null || url.trim().isEmpty())
            return false;

        try {
            String ytDlpPath = toolPathService.getYtDlpPath();
            if (ytDlpPath == null)
                return false;

            List<String> args = new ArrayList<>();
            args.add(ytDlpPath);
            args.add("--skip-download");
            args.add("-j");
            args.add("--cookies");
            args.add("cookies.txt");
            ytDlpService.injectPlatformAuthArgs(url, args);
            ytDlpService.injectPlatformResilienceArgs(url, args);
            args.add(url);

            ProcessBuilder pb = UserDirs.applyUserEnvironment(new ProcessBuilder(args));
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    String lower = line.toLowerCase();
                    if (lower.contains("there is no video in this post")
                            || lower.contains("there is no audio in this post")
                            || lower.contains("no video could be found in this tweet")
                            || lower.contains("unsupported url")) {
                        return false;
                    }
                }
            }
            p.waitFor();
        } catch (Exception ignored) {
        }

        return true;
    }

    /**
     * Handles conversion errors
     * 
     * @param errorLine - Error message
     * @param entry     - Conversion entry
     */
    private void handleConversionError(String errorLine, ConversionEntry entry) {
        if (entry == null || entry.getErrorCode() == EntryError.CANCELLED)
            return;
        ConversionTask running = runningTasks.get(entry);
        if (running != null && running.isCancelled())
            return;
        String lineForLog = (errorLine != null && !errorLine.isBlank())
                ? normalizeDisplayError(errorLine)
                : DEFAULT_FAILURE_MESSAGE;
        boolean isCancelled = lineForLog != null && lineForLog.toLowerCase().contains("cancelled by user");
        if (!isCancelled) {
            return;
        }
        Platform.runLater(() -> {
            if (entry.getErrorCode() == EntryError.CANCELLED)
                return;
            ConversionTask still = runningTasks.get(entry);
            if (still != null && still.isCancelled())
                return;
            entry.setErrorCode(EntryError.CANCELLED);
            entry.setTitle(LanguageConfig.getInstance().getString("error.cancelled"));
            entry.setCompleted(true);
            entry.setProgress(0.0);
            historyService.updateHistoryAndSave(entry);
        });
    }

    /**
     * Normalizes error messages for display purposes, removing unnecessary
     * prefixes and standardizing certain known error patterns.
     *
     * @param rawLine - The raw error message line
     * @return The normalized error message for display
     */
    private String normalizeDisplayError(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) {
            return DEFAULT_FAILURE_MESSAGE;
        }

        String cleaned = rawLine.trim();
        String lower = cleaned.toLowerCase();

        if (lower.startsWith("yt-dlp output:")) {
            cleaned = cleaned.substring("[yt-dlp output:".length()).trim();
            lower = cleaned.toLowerCase();
        }

        if (lower.contains("unable to obtain file audio codec")) {
            return "ERROR: This video has no audio track to extract.";
        }

        // Keep TikTok cell compact: map verbose "Unexpected response..." to the same
        // short 403 text.
        if (lower.contains("[tiktok]") && lower.contains("unexpected response from webpage request")) {
            String id = "";
            int tiktokIdx = cleaned.indexOf("[TikTok]");
            if (tiktokIdx >= 0) {
                int afterTag = tiktokIdx + "[TikTok]".length();
                int colon = cleaned.indexOf(':', afterTag);
                if (colon > afterTag) {
                    id = cleaned.substring(afterTag, colon).trim();
                }
            }
            if (!id.isBlank()) {
                return "ERROR: [TikTok] " + id
                        + ": Unable to download webpage: HTTP Error 403: Forbidden (caused by <HTTPError 403: Forbidden>)";
            }
            return "ERROR: [TikTok] Unable to download webpage: HTTP Error 403: Forbidden (caused by <HTTPError 403: Forbidden>)";
        }

        return cleaned;
    }

    /*
     * Handles batch completion logic
     */
    private void handleBatchCompletion() {
        if (!isBatch)
            return;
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
     * Convert single video to media format
     * 
     * @param url               - Video URL
     * @param downloadDirectory - Output directory
     * @param format            - Media format
     * @param quality           - Quality setting
     */
    public void convertSingleToMedia(String url, String downloadDirectory, String format, String quality) {
        String normUrl = urlValidator.normalizeUrl(url);

        String effectiveQuality = resolveQualityWithUserConsent(normUrl, format, quality, downloadDirectory);
        if (effectiveQuality == null) {
            return;
        }

        convertSingleToMedia(normUrl, downloadDirectory, format, effectiveQuality, false);
    }

    /*
     * Opens the downloads folder in the system file manager
     */
    private void openDownloadsFolder() {
        try {
            File downloadsDir = new File(AppConfig.DEFAULT_DOWNLOAD_DIR);
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs();
            }
            OsActions.openFolder(downloadsDir);
        } catch (Exception e) {
            System.out.println("[ConversionService] Could not open downloads folder: " + e.getMessage());
        }
    }

    /**
     * Converts a single video from URL to audio format.
     *
     * @param url               - The video URL to convert
     * @param downloadDirectory - The directory to save the audio file
     * @param audioFormat       - The desired audio format (e.g., mp3, wav)
     */
    public void convertSingleToAudio(String url, String downloadDirectory, String audioFormat) {
        convertSingleToAudio(url, downloadDirectory, audioFormat, null);
    }

    /**
     * Converts a single video from URL to media format.
     * 
     * @param url               - The video URL to convert
     * @param downloadDirectory - The directory to save the media file
     * @param format            - The desired media format (mp4, mkv, mov, avi)
     */
    public void convertSingleToMedia(String url, String downloadDirectory, String format) {
        convertSingleToMedia(url, downloadDirectory, format, null);
    }

    /**
     * Convert video/playlist to audio format
     * 
     * @param url               - Source URL
     * @param downloadDirectory - Output directory
     * @param audioFormat       - Format (mp3|wav|flac|aac)
     */
    public void convertToAudio(String url, String downloadDirectory, String audioFormat) {
        convertToAudio(url, downloadDirectory, audioFormat, null);
    }

    /**
     * Convert video/playlist to media format
     * 
     * @param url               - Source URL
     * @param downloadDirectory - Output directory
     * @param format            - Format (mp4|mkv|mov|avi)
     */
    public void convertToMedia(String url, String downloadDirectory, String format) {
        convertToMedia(url, downloadDirectory, format, null);
    }

    /**
     * Updates the status message in a thread-safe manner.
     * 
     * @param message - The status message to display
     */
    private void updateStatus(String message) {
        if (statusCallback == null || message == null)
            return;
        Platform.runLater(() -> statusCallback.accept(message));
    }

    /**
     * Convert single video to audio with full metadata processing
     * 
     * @param url               - Video URL
     * @param downloadDirectory - Output directory
     * @param format            - Media format
     * @param quality           - Desired quality
     */
    public void convertSingleToAudio(String url, String downloadDirectory, String format, String quality) {
        convertSingleToAudio(url, downloadDirectory, format, quality, false);
    }

    /**
     * Handles conversion failure
     * 
     * @param entry - Conversion entry
     */
    private void handleConversionFailure(ConversionEntry entry) {
        handleConversionError(DEFAULT_FAILURE_MESSAGE, entry);
    }

    /**
     * Updates the cover art for a conversion entry.
     *
     * @param entry        - The conversion entry to update
     * @param newImagePath - The path to the new cover art image
     * @param embed        - Whether to embed the cover art in the file
     */
    public void updateCoverArt(ConversionEntry entry, String newImagePath, boolean embed) {
        coverArtService.updateCoverArt(entry, newImagePath, embed);
    }

    /**
     * Updates a metadata field for a conversion entry.
     *
     * @param entry       - The conversion entry to update
     * @param field       - The metadata field name
     * @param value       - The new field value
     * @param writeToFile - Whether to persist changes to file
     */
    public void updateMetadataField(ConversionEntry entry, String field, String value, boolean writeToFile) {
        metadataService.updateMetadataField(entry, field, value, writeToFile);
    }

    /**
     * Persists all current metadata fields of an entry in one write pass.
     * 
     * @param entry - The conversion entry whose metadata should be persisted
     */
    public void persistMetadata(ConversionEntry entry) {
        metadataService.persistMetadata(entry);
    }

    /**
     * Persists all current metadata fields and an optional updated cover in one
     * save flow.
     * 
     * @param entry     - The conversion entry whose metadata should be persisted
     * @param coverPath - Optional cover art path to embed
     */
    public void persistMetadataWithCover(ConversionEntry entry, String coverPath) {
        metadataService.persistMetadataWithCover(entry, coverPath);
    }

    /**
     * Removes the "name.temp.ext" copy yt-dlp leaves behind when its final rename
     * fails (Windows file lock).
     * 
     * @param filePath - Path to the original file whose leftover temp copy should
     *                 be deleted.
     */
    private void deleteLeftoverTempCopy(String filePath) {
        if (filePath == null || filePath.isBlank())
            return;
        try {
            File f = new File(filePath);
            String name = f.getName();
            int dot = name.lastIndexOf('.');
            if (dot <= 0 || name.toLowerCase().contains(".temp."))
                return;
            File temp = new File(f.getParentFile(),
                    name.substring(0, dot) + ".temp" + name.substring(dot));
            if (temp.isFile() && f.isFile()) {
                Files.deleteIfExists(temp.toPath());
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * Delete selected conversion entries and associated files
     * 
     * @param entries - Entries to delete
     */
    public void deleteEntries(List<ConversionEntry> entries) {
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
    public void removeFromHistory(List<ConversionEntry> entries) {
        historyService.removeFromHistory(entries);
    }

    /**
     * Persist history (if needed externally)
     */
    public void saveHistory() {
        historyService.saveHistory();
    }

    /**
     * Clears the conversion history.
     */
    public void clearHistory() {
        historyService.clearHistory();
    }

    /**
     * Finds unused thumbnail files.
     * 
     * @return List of unused thumbnail files
     */
    public List<File> findUnusedThumbnails() {
        return historyService.findUnusedThumbnails();
    }

    /**
     * Deletes the specified thumbnail files.
     * 
     * @param files - List of thumbnail files to delete
     * @return CleanupResult indicating the outcome of the deletion
     */
    public ThumbnailManager.CleanupResult deleteThumbnails(List<File> files) {
        return historyService.deleteThumbnails(files);
    }

    /**
     * Finds unused log files.
     * 
     * @return List of unused log files
     * @throws IOException if an error occurs while scanning for unused logs
     */
    public List<File> findUnusedLogs() throws IOException {
        return historyService.findUnusedLogs();
    }

    /**
     * Deletes the specified unused log files.
     * 
     * @param files - List of log files to delete
     * @return LogCleanupResult indicating the outcome of the deletion
     */
    public HistoryService.LogCleanupResult deleteUnusedLogs(List<File> files) {
        return historyService.deleteUnusedLogs(files);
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

    /*
     * Quality confirmation provider interface
     */
    public interface QualityConfirmProvider {
        boolean confirm(String requestedQuality, String adjustedQuality);
    }

    /**
     * Sets the quality confirmation provider
     * 
     * @param provider - QualityConfirmProvider instance
     */
    public void setQualityConfirmProvider(QualityConfirmProvider provider) {
        this.qualityConfirmProvider = provider;
    }

    /**
     * Shuts down the conversion service
     */
    public void shutdown() {
        if (shuttingDown)
            return;
        shuttingDown = true;
        conversionExecutor.shutdown();
        for (Map.Entry<ConversionEntry, ConversionTask> running : runningTasks.entrySet()) {
            ConversionEntry entry = running.getKey();
            ConversionTask task = running.getValue();
            try {
                task.cancelAndWait();
            } catch (Exception ignored) {
            }
            File finalFile = entry.getFilePath() == null ? null : new File(entry.getFilePath());
            boolean keep = finalFile != null && finalFile.isFile() && finalFile.length() > 20 * 1024;
            if (keep) {
                deleteSidecars(entry.getFilePath(), entry.getFormat());
            } else {
                RunJournal.deleteRunFiles(task.getOutputPath(), task.getRunToken(), task.getFixedOutputStem());
                entry.setFilePath(null);
                ThumbnailManager.deleteManaged(entry.getThumbnail());
                entry.setThumbnail(null);
                entry.setProgress(0.0);
                entry.setErrorCode(EntryError.INTERRUPTED);
                entry.setCompleted(true);
            }
            runJournal.end(task.getRunToken());
        }
        runningTasks.clear();
        try {
            historyManager.saveConversionHistory(conversionHistory);
        } catch (Exception ignored) {
        }
    }
}