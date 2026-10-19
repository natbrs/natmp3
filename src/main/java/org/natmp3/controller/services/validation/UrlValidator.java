package org.natmp3.controller.services.validation;

import java.net.URI;
import java.util.Set;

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
     */
    public boolean isYouTubeUrl(String url) {
        String host = extractHost(url);
        if (host == null) return false;
        return host.contains("youtube.com") || host.equals("youtu.be");
    }
    
    /**
     * Checks if URL is a SoundCloud URL
     * 
     * @param url - URL to check
     * @return true if it's a SoundCloud URL, false otherwise
     */
    public boolean isSoundCloudUrl(String url) {
        String host = extractHost(url);
        if (host == null) return false;
        return host.contains("soundcloud.com");
    }

    /**
     * Checks if URL is a TikTok URL
     * 
     * @param url - URL to check
     * @return true if it's a TikTok URL, false otherwise
     */
    public boolean isTikTokUrl(String url) {
        String host = extractHost(url);
        if (host == null) return false;
        return host.contains("tiktok.com");
    }

    /**
     * Checks if URL is a Vimeo URL
     * 
     * @param url - URL to check
     * @return true if it's a Vimeo URL, false otherwise
     */
    public boolean isVimeoUrl(String url) {
        String host = extractHost(url);
        if (host == null) return false;
        return host.contains("vimeo.com");
    }

    /**
     * Validates URL format and checks if it's from a supported platform.
     * Supported: YouTube, SoundCloud, Twitter/X, Instagram, Facebook, TikTok, Vimeo.
     * 
     * @param url - URL to validate
     * @return true if URL is valid and supported, false otherwise
     */
    public boolean isValidUrl(String url) {
        if (url == null || url.trim().isEmpty()) {
            return false;
        }
        // Block direct image URLs to prevent confusion with thumbnail URLs
        if (isImageUrl(url)) {
            return false;
        }
        String host = extractHost(url);
        if (host == null || host.isBlank()) return false;
        return isSupportedHost(host);
    }

    /**
     * Checks if the URL points directly to an image resource (jpg, png, webp, etc.).
     *
     * @param url - URL to check
     * @return true if it's an image URL, false otherwise
     */
    public boolean isImageUrl(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        try {
            URI u = new URI(url.trim());
            String path = u.getPath();
            if (path == null || path.isEmpty()) return false;
            String lower = path.toLowerCase();
            int dot = lower.lastIndexOf('.');
            if (dot < 0 || dot == lower.length() - 1) return false;
            String ext = lower.substring(dot + 1);
            return switch (ext) {
                case "jpg", "jpeg", "png", "gif", "bmp",
                    "webp", "avif", "svg", "jfif", "heic", "heif" -> true;
                default -> false;
            };
        } catch (Exception e) {
            return false;
        }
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

    /**
     * Extracts normalized host (lowercase, sem www./m.).
     * 
     * @param url - URL to extract host from
     */
    private String extractHost(String url) {
        try {
            String s = url.trim();
            URI u = new URI(s);
            String host = u.getHost();
            if (host == null) return null;
            host = host.toLowerCase();
            if (host.startsWith("www.")) host = host.substring(4);
            if (host.startsWith("m.")) host = host.substring(2);
            return host;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Single place to decide which hosts are supported.
     * 
     * @param host - Normalized host to check (e.g., youtube.com)
     * @return true if host is supported, false otherwise
     */
    private boolean isSupportedHost(String host) {
        if (host == null) return false;
        // YouTube
        if (host.contains("youtube.com") || host.equals("youtu.be")) return true;
        // SoundCloud
        if (host.contains("soundcloud.com")) return true;
        // Twitter / X
        if (host.contains("twitter.com") || host.contains("x.com")) return true;
        // Instagram
        if (host.contains("instagram.com")) return true;
        // Facebook
        if (host.contains("facebook.com") || host.contains("fb.watch")) return true;
        // TikTok
        if (host.contains("tiktok.com")) return true;
        // Vimeo
        if (host.contains("vimeo.com")) return true;
        return false;
    }

    /**
     * Determines if a stability warning should be shown for the given URL based on its host.
     * 
     * @param url - URL to check for stability warning
     * @return true if a stability warning should be shown, false otherwise
     */
    public boolean shouldShowStabilityWarning(String url) {
        String host = extractHost(url);
        if (host == null) return false;
        for (String h : WARNING_HOSTS) {
            if (host.contains(h)) return true;
        }
        return false;
    }

    /**
     * Extracts a user-friendly platform name from the URL for display purposes.
     * 
     * @param url - URL to extract platform name from
     * @return Platform name (e.g., "YouTube", "SoundCloud") or "Platform" if unknown
     */
    public String extractPlatformName(String url) {
        String host = extractHost(url);
        if (host == null || host.isBlank()) return "Platform";

        if (host.contains("youtube.com") || host.equals("youtu.be")) return "YouTube";
        if (host.contains("soundcloud.com")) return "SoundCloud";
        if (host.contains("twitter.com") || host.contains("x.com")) return "X/Twitter";
        if (host.contains("instagram.com")) return "Instagram";
        if (host.contains("facebook.com") || host.contains("fb.watch")) return "Facebook";
        if (host.contains("tiktok.com")) return "TikTok";
        if (host.contains("vimeo.com")) return "Vimeo";
        return host;
    }

    /**
     * Extracts a normalized platform key used by auth preferences.
     * 
     * @param url - URL to classify
     * @return platform key (youtube, tiktok, vimeo, soundcloud, instagram, facebook, twitter) or null
     */
    public String extractPlatformKey(String url) {
        String host = extractHost(url);
        if (host == null || host.isBlank()) return null;

        if (host.contains("youtube.com") || host.equals("youtu.be")) return "youtube";
        if (host.contains("tiktok.com")) return "tiktok";
        if (host.contains("vimeo.com")) return "vimeo";
        if (host.contains("soundcloud.com")) return "soundcloud";
        if (host.contains("instagram.com")) return "instagram";
        if (host.contains("facebook.com") || host.contains("fb.watch")) return "facebook";
        if (host.contains("twitter.com") || host.contains("x.com")) return "twitter";
        return null;
    }

    /**
     * Platforms that should show instability warning before conversion.
     * Add more hosts here as needed.
     */
    private static final Set<String> WARNING_HOSTS = Set.of(
        "tiktok.com"
    );
}