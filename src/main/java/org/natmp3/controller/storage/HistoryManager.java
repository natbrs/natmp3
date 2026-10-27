package org.natmp3.controller.storage;

import javafx.collections.ObservableList;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.json.JSONArray;
import org.json.JSONObject;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.conversion.ConversionDuplicator;

/*
 * Manages saving and loading of conversion history to/from a JSON file.
 */
public class HistoryManager {
    private static final String HISTORY_FILE = getHistoryFilePath();

    /**
     * Returns the path to the conversion history JSON file, creating necessary directories if they don't exist.
     * 
     * @return Absolute path to the conversion history JSON file
     */
    private static String getHistoryFilePath() {
        String userHome = System.getProperty("user.home", System.getProperty("java.io.tmpdir"));
        File dir = new File(userHome);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return new File(dir, "conversion_history.json").getAbsolutePath();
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
            jsonObject.put("errorLogPath", entry.getErrorLogPath() != null ? entry.getErrorLogPath() : "");
            jsonObject.put("duration", entry.getDuration() != null ? entry.getDuration() : "");
            jsonObject.put("comment", entry.getComment() != null ? entry.getComment() : "");
            jsonObject.put("quality", entry.getQuality() != null ? entry.getQuality() : "");
            jsonObject.put("comment", entry.getComment() != null ? entry.getComment() : "");
            String format = entry.getFormat();
            if (format == null || format.isBlank()) {
                format = ConversionDuplicator.detectFormatFromEntry(entry);
            }
            format = format != null ? format.toLowerCase() : "";
            jsonObject.put("format", format);
            jsonArray.put(jsonObject);
        }
        try {
            Files.writeString(new File(HISTORY_FILE).toPath(), jsonArray.toString(2), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.out.println("History save error: " + e.getMessage());
        }
    }
    
    /**
     * Loads the conversion history from a JSON file.
     * 
     * @return List of ConversionEntry objects loaded from file
     */
    public List<ConversionEntry> loadConversionHistory() {
        File historyFile = new File(HISTORY_FILE);
        if (!historyFile.exists()) {
            return new ArrayList<>();
        }
        try {
            String content = Files.readString(historyFile.toPath(), StandardCharsets.UTF_8);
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
        } catch (Exception e) {
            System.out.println("Error loading history: " + e.getMessage());
            return new ArrayList<>();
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
        entry.setErrorLogPath(jsonObject.optString("errorLogPath", null));
        entry.setDuration(jsonObject.optString("duration", null));
        entry.setComment(entry.getYoutubeUrl());
        entry.setQuality(jsonObject.optString("quality", null));
        String format = entry.getFormat();
        if (format == null || format.isBlank()) {
            format = org.natmp3.controller.services.conversion.ConversionDuplicator.detectFormatFromEntry(entry);
        }
        format = format != null ? format.toLowerCase() : "";
        jsonObject.put("format", format);
        
        // Handle incomplete entries with fallback to disk
        if (!entry.isCompleted() && entry.getFilePath() != null && !entry.getFilePath().isEmpty()) {
            handleIncompleteEntry(entry);
        }
        
        // Handle thumbnail path
        String loadedThumb = jsonObject.optString("thumbnail", null);
        if (loadedThumb != null && loadedThumb.contains("_thumb.jpg")) {
            entry.setThumbnail(loadedThumb);
        } else {
            entry.setThumbnail(null);
        }
        
        return entry;
    }
    
    /**
     * Handles incomplete entries by checking disk for audio files and metadata.
     * 
     * @param entry - The incomplete conversion entry to process
     */
    private void handleIncompleteEntry(ConversionEntry entry) {
        try {
            File audioFile = new File(entry.getFilePath());
            if (audioFile.exists() && audioFile.length() > 20 * 1024) {
                File infoJson = new File(entry.getFilePath().replaceAll("\\.[^.]+$", ".info.json"));
                if (infoJson.exists()) {
                    // Load metadata from info.json
                    String infoContent = Files.readString(infoJson.toPath(), StandardCharsets.UTF_8);
                    JSONObject info = new JSONObject(infoContent);
                    entry.setTitle(info.optString("title", entry.getTitle()));
                    entry.setArtist(info.optString("artist", entry.getArtist()));
                    entry.setAlbum(info.optString("album", entry.getAlbum()));
                    entry.setThumbnail(info.optString("thumbnail", entry.getThumbnail()));
                    entry.setYear(info.optString("release_year", entry.getYear()));
                    entry.setGenre(info.optString("genre", entry.getGenre()));
                    entry.setProgress(100.0);
                    entry.setCompleted(true);
                } else {
                    entry.setTitle("Error: No metadata");
                    entry.setCompleted(true);
                }
            } else {
                entry.setTitle("Error: File missing/corrupt");
                entry.setCompleted(true);
            }
        } catch (Exception e) {
            entry.setTitle("Error: Processing failed");
            entry.setCompleted(true);
        }
    }
}