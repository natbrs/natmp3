package org.natmp3.controller.services.conversion;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * Unit tests for DownloadProgress parsing in ConversionService
 */
public class DownloadProgressTest {

    /**
     * Test that a fragmented download with an approximate size is parsed correctly
     */
    @Test
    public void parsesFragmentedDownloadWithApproximateSize() {
        var progress = ConversionService.parseDownloadProgress(
                "[download]  39.4% of ~   3.43MiB at    1.77MiB/s ETA 00:08 (frag 8/20)");
        assertEquals(39.4, progress.percent(), 0.001);
        assertEquals("1.77MiB/s", progress.speed());
        assertEquals("00:08", progress.eta());
    }

    /**
     * Test that regular progress lines and unknown values are parsed correctly
     */
    @Test
    public void parsesRegularProgressAndUnknownValues() {
        var progress = ConversionService.parseDownloadProgress(
                "[download]  64.1% of    3.12MiB at   10.39MiB/s ETA 00:01");
        assertEquals("10.39MiB/s", progress.speed());
        assertEquals("00:01", progress.eta());

        var unknown = ConversionService.parseDownloadProgress(
                "[download] 0.0% of ~ 3.12MiB at Unknown B/s ETA Unknown");
        assertEquals(0.0, unknown.percent(), 0.0);
        assertNull(unknown.speed());
        assertNull(unknown.eta());
    }

    /**
     * Test that non-progress output lines are ignored
     */
    @Test
    public void ignoresNonProgressOutput() {
        assertNull(ConversionService.parseDownloadProgress("[download] Destination: file.m4a"));
    }
}
