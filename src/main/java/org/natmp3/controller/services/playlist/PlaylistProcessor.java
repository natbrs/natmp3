package org.natmp3.controller.services.playlist;

import org.json.JSONObject;
import org.natmp3.config.BinaryExtractor;
import org.natmp3.controller.services.conversion.YtDlpService;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.UrlValidator;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/*
 * PlaylistProcessor handles extraction and processing of playlist URLs.
 */
public class PlaylistProcessor {
    private final YtDlpService ytDlpService = new YtDlpService(new PreferencesService(), new UrlValidator());
    
    /**
     * Extracts individual video URLs from a playlist URL
     * 
     * @param playlistUrl - The playlist URL to process
     * @return List of individual video URLs
     * @throws Exception if processing fails
     */
    public List<String> extractPlaylistUrls(String playlistUrl) throws Exception {
        String ytDlpPath = BinaryExtractor.getExtractedBinaryPath("yt-dlp");
        if (ytDlpPath == null || ytDlpPath.isBlank()) {
            throw new IllegalStateException("yt-dlp binary not found.");
        }
        List<String> args = new ArrayList<>();
        args.add(ytDlpPath);
        args.add("--flat-playlist");
        args.add("--dump-json");
        args.add("--cookies");
        args.add("cookies.txt");
        ytDlpService.injectPlatformAuthArgs(playlistUrl, args);
        ytDlpService.injectPlatformResilienceArgs(playlistUrl, args);
        args.add(playlistUrl);

        ProcessBuilder pb = new ProcessBuilder(args);
        pb.redirectErrorStream(true);
        Process process = pb.start();
        
        BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        String line;
        List<String> videoUrls = new ArrayList<>();
        boolean authAccessFailure = false;
        
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            String lower = trimmed.toLowerCase();
            if (lower.contains("the caller does not have permission")
                || lower.contains("http error 403")
                || lower.contains("login required")
                || lower.contains("private")) {
                authAccessFailure = true;
            }

            if (!trimmed.startsWith("{")) {
                System.out.println("Ignore non-JSON: " + line);
                continue;
            }
            
            JSONObject json = new JSONObject(line);
            String entryUrl = extractUrlFromJson(json);
            if (entryUrl != null) {
                videoUrls.add(entryUrl);
            }
        }
        
        int exitCode = process.waitFor();
        if (videoUrls.isEmpty() && (authAccessFailure || exitCode != 0)) {
            throw new IllegalStateException("Authentication required or access denied for this playlist.");
        }
        return videoUrls;
    }

    /**
     * Gets the playlist title from a URL using yt-dlp.
     *
     * @param playlistUrl - The playlist URL
     * @return the playlist title, or null if extraction fails
     */
    public String extractPlaylistTitle(String playlistUrl) {
        try {
            String ytDlpPath = BinaryExtractor.getExtractedBinaryPath("yt-dlp");
            if (ytDlpPath == null || ytDlpPath.isBlank()) {
                throw new IllegalStateException("yt-dlp binary not found.");
            }
            List<String> args = new ArrayList<>();
            args.add(ytDlpPath);
            args.add("--flat-playlist");
            args.add("--print");
            args.add("%(playlist_title)s");
            args.add("--cookies");
            args.add("cookies.txt");
            ytDlpService.injectPlatformAuthArgs(playlistUrl, args);
            ytDlpService.injectPlatformResilienceArgs(playlistUrl, args);
            args.add(playlistUrl);

            ProcessBuilder pb = new ProcessBuilder(args);
            pb.redirectErrorStream(true);
            Process process = pb.start();

            String title = null;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String s = line.trim();
                    if (s.isEmpty()) continue;
                    String lower = s.toLowerCase();
                    if (lower.startsWith("warning:") || lower.startsWith("error:") || lower.startsWith("status:")
                        || lower.startsWith("[") || lower.startsWith("http") || lower.contains("yt-dlp")) {
                        continue;
                    }
                    title = s;
                }
            }
            process.waitFor();

            if (title != null && !title.isBlank()) {
                return title;
            }
        } catch (Exception e) {
            System.out.println("Failed to extract playlist title: " + e.getMessage());
        }
        return null;
    }
    
    /**
     * Builds a YouTube URL from a video ID
     * 
     * @param videoId - The YouTube video ID
     * @return Complete YouTube URL
     */
    private String buildYouTubeUrl(String videoId) {
        return "https://www.youtube.com/watch?v=" + videoId;
    }
    
    /**
     * Extracts URL from JSON object based on extractor type
     * 
     * @param json - JSON object from yt-dlp
     * @return Extracted URL or null if extraction fails
     */
    private String extractUrlFromJson(JSONObject json) {
        String id = json.optString("id");
        String extractor = json.optString("extractor_key");
        
        if ("Youtube".equalsIgnoreCase(extractor)) {
            return buildYouTubeUrl(id);
        } else if ("Soundcloud".equalsIgnoreCase(extractor)) {
            return json.optString("url");
        } else {
            return json.optString("url", json.optString("webpage_url"));
        }
    }
    
    /**
     * Validates if extracted URLs list is not empty
     * 
     * @param urls - List of extracted URLs
     * @return true if list has URLs, false otherwise
     */
    public boolean hasValidUrls(List<String> urls) {
        return urls != null && !urls.isEmpty();
    }
    
    /**
     * Gets the count of URLs in a playlist
     * 
     * @param playlistUrl - The playlist URL
     * @return Number of videos in playlist, or 0 if extraction fails
     */
    public int getPlaylistCount(String playlistUrl) {
        try {
            List<String> urls = extractPlaylistUrls(playlistUrl);
            return urls.size();
        } catch (Exception e) {
            System.out.println("Error getting playlist count: " + e.getMessage());
            return 0;
        }
    }
}