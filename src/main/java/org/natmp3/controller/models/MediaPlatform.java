package org.natmp3.controller.models;

import java.util.Locale;

/**
 * Platforms the application can download from. The key matches the one produced by
 */
public enum MediaPlatform {
    YOUTUBE("youtube", "YouTube"),
    TIKTOK("tiktok", "TikTok"),
    VIMEO("vimeo", "Vimeo"),
    SOUNDCLOUD("soundcloud", "SoundCloud"),
    INSTAGRAM("instagram", "Instagram"),
    FACEBOOK("facebook", "Facebook"),
    TWITTER("twitter", "Twitter/X"),
    UNKNOWN("", "");

    private final String key;
    private final String displayName;

    /**
     * Creates a new MediaPlatform enum constant.
     *
     * @param key - The platform key, e.g. "youtube"
     * @param displayName - The display name, e.g. "YouTube"
     */
    MediaPlatform(String key, String displayName) {
        this.key = key;
        this.displayName = displayName;
    }

    /**
     * Returns the key of the platform.
     *
     * @return The platform key, e.g. "youtube"
     */
    public String key() {
        return key;
    }

    /**
     * Returns the display name of the platform.
     *
     * @return The display name, e.g. "YouTube"
     */
    public String displayName() {
        return displayName;
    }

    /**
     * Returns the file name of the platform icon.
     * 
     * @return The icon file name, e.g. "youtube.png"
     */
    public String iconFileName() {
        return key + ".png";
    }

    /**
     * Checks if the platform is known (not UNKNOWN).
     * 
     * @return True if the platform is known (not UNKNOWN)
     */
    public boolean isKnown() {
        return this != UNKNOWN;
    }

    /**
     * Converts a platform key into the enum constant.
     *
     * @param key - Platform key (case-insensitive), may be null
     * @return The platform, or UNKNOWN
     */
    public static MediaPlatform fromKey(String key) {
        if (key == null || key.isBlank()) return UNKNOWN;
        String normalized = key.trim().toLowerCase(Locale.ROOT);
        for (MediaPlatform platform : values()) {
            if (platform.isKnown() && platform.key.equals(normalized)) {
                return platform;
            }
        }
        return UNKNOWN;
    }
}