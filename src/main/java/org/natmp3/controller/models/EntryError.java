package org.natmp3.controller.models;

/**
 * Represents possible errors for a conversion entry.
 * 
 * Possible values include:
 * - FILE_MISSING: The file is missing
 * - NO_METADATA: Metadata is not available
 * - PROCESSING_FAILED: Processing of the entry failed
 * - CONVERSION_FAILED: Conversion of the entry failed
 * - CANCELLED: The operation was cancelled
 * - INTERRUPTED: The operation was interrupted
 */
public enum EntryError {
    FILE_MISSING,
    NO_METADATA,
    PROCESSING_FAILED,
    CONVERSION_FAILED,
    CANCELLED,
    INTERRUPTED;

    /**
     * Converts a stored string representation of an EntryError to the corresponding enum value.
     * 
     * @param raw - The stored string representation of an EntryError
     * @return the corresponding EntryError enum value, or null if the input is invalid
     */
    public static EntryError fromStored(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return EntryError.valueOf(raw.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}