package org.natmp3.controller.services.playlist;

import org.json.JSONObject;
import org.natmp3.controller.services.conversion.YtDlpService;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.UrlValidator;
import org.natmp3.controller.services.validation.ToolPathService;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/*
 * PlaylistProcessor handles extraction and processing of playlist URLs.
 */
public class PlaylistProcessor {

    private final ToolPathService toolPathService;
    private final YtDlpService ytDlpService;

    /**
     * Constructs a PlaylistProcessor with default ToolPathService.
     */
    public PlaylistProcessor() {
        this(new ToolPathService());
    }

    /**
     * Constructs a PlaylistProcessor with the specified ToolPathService.
     * 
     * @param toolPathService - The ToolPathService to use for locating yt-dlp and
     *                        other tools
     */
    public PlaylistProcessor(ToolPathService toolPathService) {
        this.toolPathService = java.util.Objects.requireNonNull(toolPathService);
        this.ytDlpService = new YtDlpService(new PreferencesService(), new UrlValidator(), toolPathService);
    }

    /**
     * Extracts individual video URLs from a playlist URL
     * 
     * @param playlistUrl - The playlist URL to process
     * @return List of individual video URLs
     * @throws Exception if processing fails
     */
    public List<String> extractPlaylistUrls(String playlistUrl) throws Exception {
        String ytDlpPath = toolPathService.getYtDlpPath();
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
        return readPlaylistOutput(process);
    }

    List<String> readPlaylistOutput(Process process) throws Exception {
        List<String> videoUrls = new ArrayList<>();
        String error = null;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.regionMatches(true, 0, "ERROR:", 0, 6)) {
                    error = trimmed;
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
        }

        int exitCode = process.waitFor();
        if (videoUrls.isEmpty() && exitCode != 0) {
            throw new IllegalStateException(error != null ? error
                    : "Playlist extraction failed (yt-dlp exit code " + exitCode + ").");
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
            String ytDlpPath = toolPathService.getYtDlpPath();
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
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String s = line.trim();
                    if (s.isEmpty())
                        continue;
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
        if (json == null)
            return null;
        String extractor = json.optString("extractor_key", json.optString("ie_key", ""));
        if ("Youtube".equalsIgnoreCase(extractor)) {
            String id = json.optString("id", "");
            if (id.matches("[A-Za-z0-9_-]{6,}")) {
                return buildYouTubeUrl(id);
            }
        }
        String page = firstRealPage(json, "webpage_url", "permalink_url", "original_url");
        if (page != null)
            return page;
        String url = json.optString("url", "");
        if (isTrackPage(url))
            return url;
        return null;
    }

    /**
     * Returns the first valid track page URL found in the JSON object for the given
     * keys
     * 
     * @param json - JSON object from yt-dlp
     * @param keys - Keys to check for valid track page URLs
     * @return First valid track page URL found, or null if none found
     */
    private static String firstRealPage(JSONObject json, String... keys) {
        for (String key : keys) {
            String value = json.optString(key, "");
            if (isTrackPage(value))
                return value;
        }
        return null;
    }

    /**
     * Checks if a URL is a valid track page
     * 
     * @param url - URL to check
     * @return true if URL is a valid track page, false otherwise
     */
    private static boolean isTrackPage(String url) {
        if (url == null || url.isBlank())
            return false;
        String lower = url.toLowerCase();
        if (lower.contains("playback.media-streaming.soundcloud.cloud"))
            return false;
        if (lower.contains(".m3u8") || lower.contains("/aac_") || lower.contains("/hls"))
            return false;
        return lower.startsWith("http://") || lower.startsWith("https://");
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