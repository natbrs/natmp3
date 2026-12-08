package org.natmp3.controller.services.metadata;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.natmp3.controller.models.AudioMetadata;
import org.natmp3.controller.models.ConversionEntry;

/**
 * Unit tests for the MetadataProcessor class.
 */
public class MetadataProcessorTest {

    /**
     * Tests that the MetadataProcessor keeps the existing comment when the metadata
     * has no comment.
     */
    @Test
    public void keepsExistingCommentWhenMetadataHasNoComment() {
        ConversionEntry entry = new ConversionEntry("https://example.com/video");
        entry.setComment("Custom comment");
        MetadataProcessor processor = new MetadataProcessor();
        processor.updateEntryWithMetadata(entry, new AudioMetadata(null, null, null, null, null, null, 0, null));
        assertEquals("Custom comment", entry.getComment());

        entry.setComment(null);
        processor.updateEntryWithMetadata(entry, new AudioMetadata(null, null, null, null, null, null, 0, null));
        assertEquals(entry.getYoutubeUrl(), entry.getComment());
        processor.updateEntryWithMetadata(entry, new AudioMetadata(null, null, null, null, null, null, 0, "New"));
        assertEquals("New", entry.getComment());
    }
}
