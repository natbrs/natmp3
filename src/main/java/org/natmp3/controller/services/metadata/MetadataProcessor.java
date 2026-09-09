package org.natmp3.controller.services.metadata;

import org.json.JSONObject;
import org.natmp3.controller.models.AudioMetadata;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.validation.UrlValidator;

import java.io.File;
import java.nio.file.Files;

/*
 * MetadataProcessor handles extraction and processing of audio metadata.
 */
public class MetadataProcessor {
    
    private final UrlValidator urlValidator;

    /*
     * Constructor for MetadataProcessor
     */
    public MetadataProcessor() {
        this.urlValidator = new UrlValidator();
    }

    /**
     * Extracts metadata from a JSON file path
     * 
     * @param jsonPath - Path to the .info.json file
     * @return AudioMetadata object with extracted data
     */
    public AudioMetadata extractMetadataFromJson(String jsonPath) {
        try {
            File jsonFile = new File(jsonPath);
            if (!jsonFile.exists()) {
                return null;
            }
            String jsonContent = new String(Files.readAllBytes(jsonFile.toPath()));
            JSONObject json = new JSONObject(jsonContent);
            
            String title = sanitizeMetadata(json.optString("title", null));
            String rawArtist = json.has("artist") ? json.optString("artist", null) 
                    : (json.has("uploader") ? json.optString("uploader", null) : null);
            String artist = sanitizeMetadata(rawArtist);
            if (artist == null && json.has("uploader_id")) {
                String handle = json.optString("uploader_id", null);
                if (handle != null && !handle.isBlank()) {
                    artist = sanitizeMetadata(handle.startsWith("@") ? handle : "@" + handle);
                }
            }
            String album = sanitizeMetadata(json.optString("album", null));
            String thumbnailUrl = json.optString("thumbnail", null);
            String year = sanitizeMetadata(
                json.has("release_year") ? json.optString("release_year", null)
                : (json.has("upload_date")
                    ? json.optString("upload_date", "").substring(0, Math.min(4, json.optString("upload_date", "").length()))
                    : null)
            );
            String genre = sanitizeMetadata(json.optString("genre", null));
            int durationSeconds = json.optInt("duration", 0);
            String comment = sanitizeMetadata(json.optString("comment", null));
            
            return new AudioMetadata(title, artist, album, thumbnailUrl, year, genre, durationSeconds, comment);
        } catch (Exception e) {
            System.out.println("[MetadataProcessor] Error extracting metadata: " + e.getMessage());
            return null;
        }
    }
    
    /**
     * Updates a ConversionEntry with metadata information
     * 
     * @param entry - ConversionEntry to update
     * @param metadata - AudioMetadata containing the information
     */
    public void updateEntryWithMetadata(ConversionEntry entry, AudioMetadata metadata) {
        if (metadata == null) return;
        
        entry.setTitle(metadata.getTitle());
        entry.setArtist(metadata.getArtist());
        entry.setAlbum(metadata.getAlbum());
        entry.setYear(metadata.getYear());
        entry.setGenre(metadata.getGenre());
        entry.setDuration(formatDuration(metadata.getDurationSeconds()));
        entry.setComment(metadata.getComment());
        String metaComment = metadata.getComment();
        if (metaComment != null && !metaComment.isBlank()) {
            entry.setComment(metaComment);
        } else if (entry.getComment() == null || entry.getComment().isBlank()) {
            entry.setComment(entry.getYoutubeUrl());
        }
    }
    
    /**
     * Sanitize metadata to remove unwanted characters
     * 
     * @param input - Metadata string
     * @return Sanitized string
     */
    public static String sanitizeMetadata(String input) {
        if (input == null) return null;

        String cleaned = input
            .replaceAll("[\\p{Cf}\\p{Co}\\p{Cn}]", "")
            .replaceAll("[\\u200B-\\u200D\\uFEFF]", "")
            .replaceAll("[\\r\\n\\t]", " ")
            .replaceAll("\\s+", " ")
            .trim();
        return cleaned.isEmpty() ? null : cleaned;
    }
    
    /**
     * Escape metadata for FFmpeg command
     * 
     * @param input - Metadata string
     * @return Escaped string
     */
    public static String escapeMetadata(String input) {
        if (input == null || input.isBlank()) {
            return input;
        }
        return input.replace("\"", "\\\"").replace("'", "\\'");
    }
    
    /**
     * Format total seconds into a human-readable duration string
     * 
     * @param totalSeconds - Total seconds to format
     * @return Formatted duration string in "mm:ss" or "hh:mm:ss" format
     */
    public static String formatDuration(int totalSeconds) {
        if (totalSeconds <= 0) return "";
        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        int seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format("%d:%02d:%02d", hours, minutes, seconds);
        } else {
            return String.format("%d:%02d", minutes, seconds);
        }
    }
    
    /**
     * Validates and extracts YouTube video ID from URL for metadata matching
     * 
     * @param url - YouTube URL
     * @param json - JSON object from yt-dlp
     * @return true if URL matches the video in JSON
     */
    public boolean validateVideoMatch(String url, JSONObject json) {
        String extractor = json.optString("extractor_key", "");

        if ("Youtube".equalsIgnoreCase(extractor)) {
            String videoIdFromUrl = urlValidator.extractVideoId(url);
            String videoIdFromJson = json.optString("id", null);
            return videoIdFromUrl != null && videoIdFromJson != null && videoIdFromUrl.equals(videoIdFromJson);
        } else if (extractor.toLowerCase().contains("soundcloud")) {
            String urlFromJson = json.optString("webpage_url", "");
            String idFromJson = json.optString("id", "");

            if (url != null && url.contains("/tracks/")) {
                String entryId = url.substring(url.lastIndexOf('/') + 1);
                if (entryId.equals(idFromJson))
                    return true;
            }
            return (url != null && (url.equals(urlFromJson) || url.contains("/sets/")));
        }
        return true;
    }
}