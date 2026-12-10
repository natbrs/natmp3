package org.natmp3.view.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.awt.Image;
import java.awt.image.MultiResolutionImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.Test;

/**
 * Unit tests for the AppIconProvider class.
 */
public class AppIconProviderTest {

    /**
     * Verifies that the tray icon provides all expected resolution variants.
     */
    @Test
    public void trayIconProvidesAllResolutions() {
        Image image = AppIconProvider.loadTrayImage();
        assertTrue(image instanceof MultiResolutionImage);
        MultiResolutionImage multiResolution = (MultiResolutionImage) image;
        assertEquals(List.of(16, 24, 32, 48, 64, 96, 128, 256),
                multiResolution.getResolutionVariants().stream()
                        .map(variant -> variant.getWidth(null))
                        .collect(Collectors.toList()));
        assertEquals(24, multiResolution.getResolutionVariant(24, 24).getWidth(null));
        assertEquals(64, multiResolution.getResolutionVariant(64, 64).getWidth(null));
    }

    /**
     * Verifies that attempting to read an invalid image throws an IOException.
     */
    @Test
    public void invalidImageReportsAnError() {
        assertThrows(IOException.class,
                () -> AppIconProvider.readMultiResolutionImage(new ByteArrayInputStream(new byte[] { 1, 2, 3 })));
    }
}
