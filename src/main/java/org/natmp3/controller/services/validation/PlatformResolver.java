package org.natmp3.controller.services.validation;

import org.natmp3.controller.models.MediaPlatform;

/**
 * Tells which platform a media URL belongs to.
 */
public interface PlatformResolver {

    /**
     * Resolves the media platform for the given media URL.
     * 
     * @param url - The media URL, may be null
     * @return The platform, or MediaPlatform.UNKNOWN
     */
    MediaPlatform resolve(String url);
}