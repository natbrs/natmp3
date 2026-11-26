package org.natmp3.view.utils;

import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import javafx.scene.image.Image;

import org.natmp3.controller.models.MediaPlatform;

/**
 * Loads the platform icons from the classpath (/img/platforms/) once and shares them.
 */
public final class PlatformIconProvider {

    private static final String ICON_DIR = "/img/platforms/";
    private static final PlatformIconProvider SHARED = new PlatformIconProvider(24);

    private final int pixelSize;
    private final Map<MediaPlatform, Optional<Image>> cache = new ConcurrentHashMap<>();

    /**
     * Creates a new PlatformIconProvider with the specified pixel size.
     * 
     * @param pixelSize - Size the image is loaded at (use 2x the displayed size for sharp icons)
     */
    public PlatformIconProvider(int pixelSize) {
        this.pixelSize = pixelSize;
    }

    /**
     * Returns the shared PlatformIconProvider instance.
     */ 
    public static PlatformIconProvider shared() {
        return SHARED;
    }

    /**
     * Returns the icon for the given platform, loading it if necessary.
     * 
     * @param platform - The media platform for which to get the icon.
     * @return The icon, or empty when the platform is unknown or its file is missing
     */
    public Optional<Image> iconFor(MediaPlatform platform) {
        if (platform == null || !platform.isKnown()) return Optional.empty();
        return cache.computeIfAbsent(platform, this::load);
    }

    /**
     * Loads the icon for the given platform from the classpath.
     * 
     * @param platform - The media platform for which to load the icon.
     * @return The loaded icon, or empty if it could not be loaded.
     */
    private Optional<Image> load(MediaPlatform platform) {
        String path = ICON_DIR + platform.iconFileName();
        try (InputStream in = PlatformIconProvider.class.getResourceAsStream(path)) {
            if (in == null) {
                System.err.println("[PlatformIconProvider] Icon not found: " + path);
                return Optional.empty();
            }
            Image image = new Image(in, pixelSize, pixelSize, true, true);
            return image.isError() ? Optional.empty() : Optional.of(image);
        } catch (Exception e) {
            System.err.println("[PlatformIconProvider] Could not load " + path + ": " + e.getMessage());
            return Optional.empty();
        }
    }
}