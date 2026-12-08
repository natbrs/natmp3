package org.natmp3.controller.services.conversion;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.models.EntryError;

/**
 * Tests for the ConversionResult class, ensuring correct reporting of
 * cancelled, failed, and successful conversions.
 */
public class ConversionResultTest {

    /**
     * Tests that the ConversionResult correctly reports cancellation, failure, and
     * success
     * for a given ConversionEntry.
     */
    @Test
    public void cancellationIsReportedSeparatelyFromFailureAndSuccess() {
        ConversionEntry entry = new ConversionEntry("https://example.com/media");
        entry.setErrorCode(EntryError.CANCELLED);
        assertEquals(new ConversionResult(entry.getYoutubeUrl(), 0, 0, 1, false),
                ConversionResult.forEntry(entry));
        entry.setErrorCode(EntryError.CONVERSION_FAILED);
        assertEquals(new ConversionResult(entry.getYoutubeUrl(), 0, 1, 0, false),
                ConversionResult.forEntry(entry));
        entry.clearError();
        entry.setTitle("Media");
        assertEquals(new ConversionResult("Media", 1, 0, 0, false), ConversionResult.forEntry(entry));
    }
}
