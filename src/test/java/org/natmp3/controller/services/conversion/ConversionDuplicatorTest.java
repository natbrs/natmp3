package org.natmp3.controller.services.conversion;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;
import org.natmp3.controller.models.ConversionEntry;

/**
 * Unit tests for ConversionDuplicator
 */
public class ConversionDuplicatorTest {

    /**
     * Test that an AAC request recognizes a completed M4A file as a duplicate
     */
    @Test
    public void aacRequestRecognizesCompletedM4aAsDuplicate() {
        String url = "https://example.com/media";
        ConversionEntry entry = new ConversionEntry(url);
        entry.setFilePath("media.m4a");
        entry.setQuality("Best");
        entry.setCompleted(true);
        ConversionDuplicator duplicator = new ConversionDuplicator();

        assertTrue(duplicator.isDuplicate(List.of(entry), url, "aac"));
        assertTrue(duplicator.isDuplicate(List.of(entry), url, "aac", "Best"));
        assertTrue(duplicator.isDuplicateExcludingEntry(List.of(entry), null, url, "aac", "Best"));
        assertFalse(duplicator.isDuplicate(List.of(entry), url, "mp3", "Best"));
    }
}
