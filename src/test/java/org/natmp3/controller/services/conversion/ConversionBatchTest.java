package org.natmp3.controller.services.conversion;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * Tests for the ConversionBatch class, ensuring correct summary reporting and
 * handling of cancelled or empty batches.
 */
public class ConversionBatchTest {

    /**
     * Tests that the ConversionBatch reports one summary after registration and all
     * results are processed.
     */
    @Test
    public void reportsSummaryWhenAllFinish() {
        List<ConversionResult> results = new ArrayList<>();
        ConversionBatch batch = new ConversionBatch("playlist", results::add);
        batch.register();
        batch.finish(true, false);
        batch.register();
        batch.register();
        batch.close();
        batch.finish(false, true);
        assertTrue(results.isEmpty());
        batch.finish(false, false);
        assertEquals(List.of(new ConversionResult("playlist", 1, 1, 1, true)), results);
    }

    /**
     * Tests that a cancelled batch produces a summary, but an empty playlist does
     * not.
     */
    @Test
    public void cancelledProducesSummaryEmptyDoesNot() {
        List<ConversionResult> results = new ArrayList<>();
        ConversionBatch empty = new ConversionBatch("empty", results::add);
        empty.close();
        ConversionBatch cancelled = new ConversionBatch("cancelled", results::add);
        cancelled.register();
        cancelled.close();
        cancelled.finish(false, true);
        assertEquals(List.of(new ConversionResult("cancelled", 0, 0, 1, true)), results);
    }
}
