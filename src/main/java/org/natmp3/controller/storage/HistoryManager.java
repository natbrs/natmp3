package org.natmp3.controller.storage;

import javafx.collections.ObservableList;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.models.EntryError;
import org.natmp3.controller.services.conversion.ConversionDuplicator;
import org.natmp3.controller.services.media.ThumbnailManager;
import org.natmp3.config.UserDirs;

/*
 * Manages saving and loading of conversion history to/from a JSON file.
 */
public class HistoryManager {
    public static final Path ERROR_LOG_DIRECTORY = Paths.get(UserDirs.getUserHome(), ".natmp3", "error_logs")
            .toAbsolutePath().normalize();
    public static final Path LEGACY_ERROR_LOG_DIRECTORY = Paths.get("error_logs").toAbsolutePath().normalize();
    public static final Object ERROR_LOG_LOCK = new Object();
    private final Path historyFile;
    private final Path legacyHistoryFile;

    /**
     * Constructs a HistoryManager with default history and legacy history file paths.
     */
    public HistoryManager() {
        this(Paths.get(UserDirs.getUserHome(), ".natmp3", "conversion_history.json"),
                Paths.get(System.getProperty("user.home", System.getProperty("java.io.tmpdir")),
                        "conversion_history.json"));
    }

    /**
     * Constructs a HistoryManager with specified history and legacy history file
     * paths.
     * 
     * @param historyFile       - The path to the current history file.
     * @param legacyHistoryFile - The path to the legacy history file.
     */
    HistoryManager(Path historyFile, Path legacyHistoryFile) {
        this.historyFile = historyFile.toAbsolutePath().normalize();
        this.legacyHistoryFile = legacyHistoryFile.toAbsolutePath().normalize();
    }

    /**
     * Saves the conversion history to a JSON file.
     * 
     * @param conversionHistory - The list of conversion entries to save
     */
    public void saveConversionHistory(ObservableList<ConversionEntry> conversionHistory) {
        JSONArray jsonArray = new JSONArray();
        for (ConversionEntry entry : conversionHistory) {
            JSONObject jsonObject = new JSONObject();
            jsonObject.put("youtubeUrl", entry.getYoutubeUrl() != null ? entry.getYoutubeUrl() : "");
            jsonObject.put("title", entry.getTitle() != null ? entry.getTitle() : "");
            jsonObject.put("artist", entry.getArtist() != null ? entry.getArtist() : "");
            jsonObject.put("album", entry.getAlbum() != null ? entry.getAlbum() : "");
            jsonObject.put("thumbnail", entry.getThumbnail() != null ? entry.getThumbnail() : "");
            jsonObject.put("progress", entry.getProgress());
            jsonObject.put("isCompleted", entry.isCompleted());
            jsonObject.put("filePath", entry.getFilePath() != null ? entry.getFilePath() : "");
            jsonObject.put("year", entry.getYear() != null ? entry.getYear() : "");
            jsonObject.put("genre", entry.getGenre() != null ? entry.getGenre() : "");
            jsonObject.put("runToken", entry.getRunToken() != null ? entry.getRunToken() : "");
            jsonObject.put("outputDir", entry.getOutputDir() != null ? entry.getOutputDir() : "");
            jsonObject.put("errorCode", entry.getErrorCode() != null ? entry.getErrorCode().name() : "");
            jsonObject.put("errorLogPath", entry.getErrorLogPath() != null ? entry.getErrorLogPath() : "");
            jsonObject.put("duration", entry.getDuration() != null ? entry.getDuration() : "");
            jsonObject.put("comment", entry.getComment() != null ? entry.getComment() : "");
            jsonObject.put("quality", entry.getQuality() != null ? entry.getQuality() : "");
            String format = entry.getFormat();
            if (format == null || format.isBlank()) {
                format = ConversionDuplicator.detectFormatFromEntry(entry);
            }
            format = format != null ? format.toLowerCase() : "";
            jsonObject.put("format", format);
            jsonArray.put(jsonObject);
        }
        Path staging = null;
        try {
            Files.createDirectories(historyFile.getParent());
            staging = Files.createTempFile(historyFile.getParent(), "conversion_history-", ".tmp");
            Files.writeString(staging, jsonArray.toString(2), StandardCharsets.UTF_8);
            try {
                Files.move(staging, historyFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(staging, historyFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            System.err.println("History save error: " + e.getMessage());
        } finally {
            if (staging != null) {
                try {
                    Files.deleteIfExists(staging);
                } catch (IOException e) {
                    System.err.println("History temporary file cleanup error: " + e.getMessage());
                }
            }
        }
    }

    /**
     * Loads the conversion history from a JSON file.
     * 
     * @return List of ConversionEntry objects loaded from file
     */
    public List<ConversionEntry> loadConversionHistory() {
        Path source = Files.notExists(historyFile) ? legacyHistoryFile : historyFile;
        if (Files.notExists(source)) {
            return new ArrayList<>();
        }
        try {
            String content = Files.readString(source, StandardCharsets.UTF_8);
            if (content.trim().isEmpty()) {
                return new ArrayList<>();
            }
            JSONArray jsonArray = new JSONArray(content);
            List<ConversionEntry> loadedHistory = new ArrayList<>();
            for (int i = 0; i < jsonArray.length(); i++) {
                JSONObject jsonObject = jsonArray.getJSONObject(i);
                ConversionEntry entry = createEntryFromJson(jsonObject);
                loadedHistory.add(entry);
            }
            return loadedHistory;
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Error loading history from " + source, e);
        }
    }

    /**
     * Creates a ConversionEntry from a JSON object.
     * 
     * @param jsonObject - JSON object containing entry data
     * @return ConversionEntry created from JSON data
     */
    private ConversionEntry createEntryFromJson(JSONObject jsonObject) {
        ConversionEntry entry = new ConversionEntry(jsonObject.getString("youtubeUrl"));
        entry.setTitle(jsonObject.optString("title", null));
        entry.setArtist(jsonObject.optString("artist", null));
        entry.setAlbum(jsonObject.optString("album", null));
        entry.setThumbnail(jsonObject.optString("thumbnail", null));
        entry.setProgress(jsonObject.optDouble("progress", 0.0));
        entry.setCompleted(jsonObject.optBoolean("isCompleted", false));
        entry.setFilePath(jsonObject.optString("filePath", null));
        entry.setYear(jsonObject.optString("year", null));
        entry.setGenre(jsonObject.optString("genre", null));
        entry.setFormat(jsonObject.optString("format", null));
        entry.setRunToken(jsonObject.optString("runToken", null));
        entry.setOutputDir(jsonObject.optString("outputDir", null));
        entry.setErrorCode(EntryError.fromStored(jsonObject.optString("errorCode", null)));
        entry.setSizeDisplay(jsonObject.optString("sizeDisplay", null));
        entry.setErrorLogPath(jsonObject.optString("errorLogPath", null));
        entry.setDuration(jsonObject.optString("duration", null));
        entry.setComment(jsonObject.has("comment") && !jsonObject.isNull("comment")
                ? jsonObject.optString("comment", "")
                : entry.getYoutubeUrl());
        entry.setQuality(jsonObject.optString("quality", null));
        String format = entry.getFormat();
        if (format == null || format.isBlank()) {
            format = ConversionDuplicator.detectFormatFromEntry(entry);
        }
        format = format != null ? format.toLowerCase() : "";
        entry.setFormat(format);

        // Handle thumbnail path
        String loadedThumb = jsonObject.optString("thumbnail", null);
        if (loadedThumb != null && loadedThumb.contains("_thumb.jpg")) {
            entry.setThumbnail(loadedThumb);
        } else {
            entry.setThumbnail(null);
        }

        // Handle incomplete entries with fallback to disk
        if (!entry.isCompleted()) {
            boolean recovered = false;
            if (entry.getFilePath() != null && !entry.getFilePath().isEmpty()) {
                recovered = tryRecoverFinishedEntry(entry);
            }
            if (!recovered) {
                markInterrupted(entry);
            }
        }

        return entry;
    }

    /**
     * Attempts to recover a finished conversion entry by checking the media file
     * and associated metadata.
     * 
     * @param entry - The conversion entry to attempt recovery for.
     * @return True if the entry was successfully recovered, false otherwise.
     */
    private boolean tryRecoverFinishedEntry(ConversionEntry entry) {
        if (hasUnfinishedArtifacts(entry)) {
            return false;
        }
        try {
            File media = new File(entry.getFilePath());
            if (!media.isFile() || media.length() <= 20 * 1024) {
                return false;
            }
            File infoJson = new File(entry.getFilePath().replaceAll("\\.[^.]+$", ".info.json"));
            if (!infoJson.isFile()) {
                return false;
            }
            JSONObject info = new JSONObject(Files.readString(infoJson.toPath(), StandardCharsets.UTF_8));
            if (entry.getTitle() == null || entry.getTitle().isBlank()) {
                entry.setTitle(info.optString("title", null));
            }
            if (entry.getArtist() == null || entry.getArtist().isBlank()) {
                entry.setArtist(info.optString("artist", null));
            }
            if (entry.getAlbum() == null || entry.getAlbum().isBlank()) {
                entry.setAlbum(info.optString("album", null));
            }
            entry.setYear(info.optString("release_year", entry.getYear()));
            entry.setGenre(info.optString("genre", entry.getGenre()));
            entry.setProgress(100.0);
            entry.setCompleted(true);
            entry.clearError();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * A finished run leaves no intermediate files (yt-dlp deletes them). If any
     * remain, the media
     * file beside them may be truncated and must not be treated as finished.
     * 
     * @param entry - The conversion entry to check for unfinished artifacts
     * @return True if there are unfinished artifacts, false otherwise
     */
    private boolean hasUnfinishedArtifacts(ConversionEntry entry) {
        String token = entry.getRunToken();
        String dir = entry.getOutputDir();
        if (token == null || token.isBlank() || dir == null || dir.isBlank())
            return false;

        File[] files = new File(dir).listFiles();
        if (files == null)
            return false;

        String marker = "_" + token + ".";
        String finalExt = entry.getFormat() != null
                ? entry.getFormat().toLowerCase(Locale.ROOT)
                : "";

        for (File f : files) {
            String name = f.getName().toLowerCase(Locale.ROOT);
            if (!f.isFile() || !name.contains(marker))
                continue;

            boolean partial = name.endsWith(".part") || name.endsWith(".ytdl") || name.contains(".temp.");
            boolean intermediate = name.matches(".*\\.f\\d+\\..+");
            boolean sourceLeftover = (name.endsWith(".webm") || name.endsWith(".m4a"))
                    && !name.endsWith("." + finalExt);
            if (partial || intermediate || sourceLeftover)
                return true;
        }
        return false;
    }

    /**
     * Marks the given conversion entry as interrupted, setting its status and error
     * message accordingly.
     * 
     * @param entry - The conversion entry to mark as interrupted
     */
    private void markInterrupted(ConversionEntry entry) {
        deleteInterruptedArtifacts(entry);
        ThumbnailManager.deleteManaged(entry.getThumbnail());
        entry.setFilePath(null);
        entry.setThumbnail(null);
        entry.setCompleted(true);
        entry.setProgress(0);
        entry.setErrorCode(EntryError.INTERRUPTED);
    }

    /**
     * Deletes any files associated with the given conversion entry that may have
     * been left behind after an interruption.
     * 
     * @param entry - The conversion entry whose associated files should be deleted
     */
    private void deleteInterruptedArtifacts(ConversionEntry entry) {
        if (entry == null)
            return;
        String path = entry.getFilePath();
        if (path != null && !path.isBlank()) {
            deleteSameStem(new File(path));
        }
        String token = entry.getRunToken();
        String dir = entry.getOutputDir();
        if (token == null || token.isBlank() || dir == null || dir.isBlank())
            return;
        File folder = new File(dir);
        File[] files = folder.listFiles();
        if (files == null)
            return;
        String needle = "_" + token;
        for (File candidate : files) {
            if (candidate.isFile() && candidate.getName().contains(needle)) {
                candidate.delete();
            }
        }
    }

    /**
     * Deletes all files in the same directory that share the same stem as the given
     * file.
     * 
     * @param file - The file whose stem will be used to delete matching files in
     *             the same directory
     */
    private void deleteSameStem(File file) {
        File parent = file.getParentFile();
        if (parent == null || !parent.isDirectory())
            return;
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String stem = (dot > 0 ? name.substring(0, dot) : name).toLowerCase(Locale.ROOT);
        File[] files = parent.listFiles();
        if (files == null)
            return;
        for (File candidate : files) {
            if (!candidate.isFile())
                continue;
            String lower = candidate.getName().toLowerCase(Locale.ROOT);
            if (lower.equals(stem) || lower.startsWith(stem + ".")) {
                candidate.delete();
            }
        }
    }
}