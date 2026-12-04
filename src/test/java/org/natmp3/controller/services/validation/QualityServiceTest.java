package org.natmp3.controller.services.validation;

import static org.junit.Assert.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Unit tests for the QualityService class.
 */
public class QualityServiceTest {
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    /**
     * Tests reading and interpreting various video resolutions.
     */
    @Test
    public void readsSilentLandscapeAndPortraitResolutions() {
        Set<Integer> heights = new HashSet<>();
        QualityService.collectVideoHeights("[{\"height\":576,\"width\":1024,\"vcodec\":\"h264\"},"
                + "{\"height\":1920,\"width\":1080,\"vcodec\":\"h264\"},"
                + "{\"height\":720,\"vcodec\":\"none\"},{\"vcodec\":\"h264\"}]", heights);
        assertEquals(Set.of(576, 1080), heights);
        assertEquals(576, QualityService.chooseClosestHeight(List.of(1080, 576), 480));
        assertEquals(List.of(1080, 720), QualityService.toTiers(List.of(1080, 576)));
        assertNull(QualityService.targetHeightFromQuality("Best (1080p+)"));
    }

    /**
     * Tests renaming of the quality token and associated sidecar files.
     * 
     * @throws Exception if an I/O error occurs during the test
     */
    @Test
    public void renamesQualityTokenAndSidecars() throws Exception {
        Path root = folder.getRoot().toPath();
        Path video = root.resolve("title_720p_extra_720p_id_mp4_12345.mp4");
        Path sidecar = root.resolve("title_720p_extra_720p_id_mp4_12345.info.json");
        Files.writeString(video, "video");
        Files.writeString(sidecar, "{}");

        Path renamed = Path.of(QualityService.renameVideoOutput(video.toString(), "720p", "mp4", "576p"));
        assertEquals("title_720p_extra_576p_id_mp4_12345.mp4", renamed.getFileName().toString());
        assertTrue(Files.exists(renamed));
        assertTrue(Files.exists(root.resolve("title_720p_extra_576p_id_mp4_12345.info.json")));
        assertFalse(Files.exists(sidecar));
    }

    /**
     * Tests that attempting to rename a video output to an existing file throws an
     * exception.
     *
     * @throws Exception if an I/O error occurs during the test
     */
    @Test
    public void refusesToOverwriteAnExistingOutput() throws Exception {
        Path root = folder.getRoot().toPath();
        Path video = root.resolve("title_720p_id_mp4_12345.mp4");
        Path existing = root.resolve("title_576p_id_mp4_12345.mp4");
        Files.writeString(video, "original");
        Files.writeString(existing, "other");

        assertThrows(java.io.IOException.class,
                () -> QualityService.renameVideoOutput(video.toString(), "720p", "mp4", "576p"));
        assertEquals("original", Files.readString(video));
        assertEquals("other", Files.readString(existing));
    }

    /**
     * Tests that a video with an unmeasured resolution is marked as "Unknown" in
     * the generated name.
     *
     * @throws Exception if an I/O error occurs during the test
     */
    @Test
    public void marksUnmeasuredResolutionUnknownInGeneratedName() throws Exception {
        Path video = folder.getRoot().toPath().resolve("title_Best_id_mp4_12345.mp4");
        Files.writeString(video, "video");
        Path renamed = Path.of(QualityService.renameVideoOutput(video.toString(), null, "mp4", "Unknown"));
        assertEquals("title_Unknown_id_mp4_12345.mp4", renamed.getFileName().toString());
    }
}
