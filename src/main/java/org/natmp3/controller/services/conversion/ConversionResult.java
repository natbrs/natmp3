package org.natmp3.controller.services.conversion;

import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.models.EntryError;

/**
 * ConversionResult represents the result of a conversion operation.
 */ 
public record ConversionResult(String name, int completed, int failed, int cancelled, boolean playlist) {

    /**
     * Creates a ConversionResult for a given ConversionEntry.
     * 
     * @param entry - The conversion entry
     * @return ConversionResult representing the outcome of the entry
     */
    static ConversionResult forEntry(ConversionEntry entry) {
        boolean cancelled = entry.getErrorCode() == EntryError.CANCELLED;
        boolean succeeded = !entry.hasError();
        String name = succeeded && entry.getTitle() != null && !entry.getTitle().isBlank()
                ? entry.getTitle() : entry.getYoutubeUrl();
        return new ConversionResult(name, succeeded ? 1 : 0, !succeeded && !cancelled ? 1 : 0,
                cancelled ? 1 : 0, false);
    }
}
