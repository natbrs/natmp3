package com.example.controller.services.validation;

/*
 * UrlValidator handles URL validation and extraction operations.
 */
public class UrlValidator {
    
    /**
     * Checks if the URL is a playlist or set
     * 
     * @param url - Source URL to check
     * @return true if it's a playlist, false otherwise
     */
    public boolean isPlaylistUrl(String url) {
        return url.contains("list=") || url.contains("/sets/") || url.contains("/playlist");
    }
    
    /**
     * Extracts video ID from a YouTube URL
     * 
     * @param url - YouTube URL
     * @return Video ID or null if not found
     */
    public String extractVideoId(String url) {
        int idx = url.indexOf("v=");
        if (idx != -1) {
            String id = url.substring(idx + 2);
            int amp = id.indexOf('&');
            if (amp != -1) id = id.substring(0, amp);
            return id;
        }
        return null;
    }
    
    /**
     * Checks if URL is a YouTube URL
     * 
     * @param url - URL to check
     * @return true if it's a YouTube URL, false otherwise
     */
    public boolean isYouTubeUrl(String url) {
        return url.contains("youtube.com") || url.contains("youtu.be");
    }
    
    /**
     * Checks if URL is a SoundCloud URL
     * 
     * @param url - URL to check
     * @return true if it's a SoundCloud URL, false otherwise
     */
    public boolean isSoundCloudUrl(String url) {
        return url.contains("soundcloud.com");
    }
    
    /**
     * Validates URL format and checks if it's supported
     * 
     * @param url - URL to validate
     * @return true if URL is valid and supported, false otherwise
     */
    public boolean isValidUrl(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        
        return isYouTubeUrl(url) || isSoundCloudUrl(url) || 
            url.startsWith("http://") || url.startsWith("https://");
    }
    
    /**
     * Normalizes URL format (e.g., converts youtu.be to youtube.com)
     * 
     * @param url - URL to normalize
     * @return Normalized URL
     */
    public String normalizeUrl(String url) {
        if (url == null) return null;
        
        // Convert youtu.be to youtube.com format
        if (url.contains("youtu.be/")) {
            String videoId = url.substring(url.lastIndexOf('/') + 1);
            // Remove any query parameters from video ID
            int queryIndex = videoId.indexOf('?');
            if (queryIndex != -1) {
                videoId = videoId.substring(0, queryIndex);
            }
            return "https://www.youtube.com/watch?v=" + videoId;
        }
        
        return url;
    }
    
    /**
     * Extracts individual video URL from a playlist URL (gets the current video)
     * 
     * @param url - Playlist URL that may contain a specific video
     * @return Individual video URL or original URL if not a playlist
     */
    public String extractIndividualVideoUrl(String url) {
        if (url == null) return null;
        
        // If yt playlist URL, ext specific vid (v=) -> return single vid URL
        if (url.contains("youtube.com") && url.contains("list=")) {
            String videoId = extractVideoId(url);
            if (videoId != null) {
                return "https://www.youtube.com/watch?v=" + videoId;
            }
        }
        return url;
    }
}