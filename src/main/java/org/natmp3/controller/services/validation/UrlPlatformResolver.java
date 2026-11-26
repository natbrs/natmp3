package org.natmp3.controller.services.validation;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.natmp3.controller.models.MediaPlatform;

/**
 * Resolves the media platform for a given URL using the UrlValidator.
 */
public class UrlPlatformResolver implements PlatformResolver {

    private final UrlValidator urlValidator;
    private final Map<String, MediaPlatform> cache = new ConcurrentHashMap<>();

    /**
     * Creates a new UrlPlatformResolver with the specified UrlValidator.
     * 
     * @param urlValidator - The UrlValidator to use for extracting platform keys.
     */
    public UrlPlatformResolver(UrlValidator urlValidator) {
        this.urlValidator = urlValidator;
    }

    /**
     * Creates a new UrlPlatformResolver with a default UrlValidator.
     */
    public UrlPlatformResolver() {
        this(new UrlValidator());
    }

    /**
     * Resolves the media platform for the given URL.
     * 
     * @param url - The URL to resolve.
     * @return The resolved media platform, or MediaPlatform.UNKNOWN if it cannot be determined.
     */
    @Override
    public MediaPlatform resolve(String url) {
        if (url == null || url.isBlank()) return MediaPlatform.UNKNOWN;
        return cache.computeIfAbsent(url, u -> {
            try {
                return MediaPlatform.fromKey(urlValidator.extractPlatformKey(u));
            } catch (Exception e) {
                return MediaPlatform.UNKNOWN;
            }
        });
    }
}