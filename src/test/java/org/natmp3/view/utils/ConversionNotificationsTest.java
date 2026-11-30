package org.natmp3.view.utils;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.natmp3.controller.services.conversion.ConversionResult;


/**
 * Tests for the ConversionNotifications class, ensuring that title keys match
 * playlist summaries and individual conversion outcomes.
 */
public class ConversionNotificationsTest {
        
    /**
     * Tests that the title keys returned by ConversionNotifications match the expected
     * keys for playlist summaries and individual conversion outcomes.
     */
    @Test
    public void titleKeysMatchPlaylistAndOutcomes() {
        assertEquals("notification.playlist.completed",
                ConversionNotifications.titleKey(new ConversionResult("playlist", 4, 2, 1, true)));
        assertEquals("notification.playlist.completed",
                ConversionNotifications.titleKey(new ConversionResult("playlist", 0, 0, 1, true)));
        assertEquals("notification.cancelled",
                ConversionNotifications.titleKey(new ConversionResult("item", 0, 0, 1, false)));
        assertEquals("notification.failed",
                ConversionNotifications.titleKey(new ConversionResult("item", 0, 1, 0, false)));
        assertEquals("notification.completed",
                ConversionNotifications.titleKey(new ConversionResult("item", 1, 0, 0, false)));
    }
}
