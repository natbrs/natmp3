package org.natmp3.controller.services.playlist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.natmp3.controller.services.validation.ToolPathService;

/**
 * Unit tests for PlaylistProcessor
 */
public class PlaylistProcessorTest {
    
    private final PlaylistProcessor processor = new PlaylistProcessor();
    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    /**
     * Tests that the processor correctly uses a manually overridden yt-dlp path.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void extractPlaylistUsesManualYtDlp() {
        ToolPathService tools = new ToolPathService();
        tools.setYtDlpPath(folder.getRoot().toPath().resolve("missing-yt-dlp").toString());
        PlaylistProcessor overriddenProcessor = new PlaylistProcessor(tools);

        assertThrows(IOException.class,
                () -> overriddenProcessor.extractPlaylistUrls("https://example.com/playlist"));
    }

    /**
     * Tests that the processor correctly handles SoundCloud "not found" errors.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void soundCloud404KeepsNotFoundError() {
        String error = "ERROR: [soundcloud:set] user/sets/example: Unable to download JSON metadata: HTTP Error 404: Not Found";
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> processor.readPlaylistOutput(new FakeProcess("[soundcloud:set] Logging in\n" + error, 1)));
        assertEquals(error, failure.getMessage());
    }

    /**
     * Tests that the processor correctly preserves SoundCloud "not found" errors
     * instead of claiming authentication is required.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void keepsAuthError() {
        String error = "ERROR: [youtube:tab] Sign in to view this private playlist";
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> processor.readPlaylistOutput(new FakeProcess(error, 1)));
        assertEquals(error, failure.getMessage());
    }

    /**
     * Tests that the processor correctly reports the exit code when no error
     * message is available.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void reportsExitCodeWithoutErrorMessage() {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> processor.readPlaylistOutput(new FakeProcess("unexpected failure\n", 2)));
        assertEquals("Playlist extraction failed (yt-dlp exit code 2).", failure.getMessage());
    }

    /**
     * Tests that the processor correctly extracts SoundCloud track pages from
     * playlist output.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void extractsSoundCloudTrackPages() throws Exception {
        String entry = "{\"extractor_key\":\"Soundcloud\",\"webpage_url\":\"https://soundcloud.com/artist/track\"}";
        assertEquals(List.of("https://soundcloud.com/artist/track"),
                processor.readPlaylistOutput(new FakeProcess(entry, 0)));
    }

    /**
     * Tests that the processor correctly handles YouTube video URLs in playlist
     * output.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void extractsYouTubeVideoUrls() throws Exception {
        String entry = "{\"extractor_key\":\"Youtube\",\"id\":\"dQw4w9WgXcQ\"}";
        assertEquals(List.of("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
                processor.readPlaylistOutput(new FakeProcess(entry, 0)));
    }

    /**
     * Tests that the processor correctly handles invalid track pages in playlist
     * output.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void ignoresInvalidTrackPages() throws Exception {
        String entry = "{\"extractor_key\":\"Soundcloud\",\"webpage_url\":\"https://playback.media-streaming.soundcloud.cloud/artist/track\"}";
        assertEquals(List.of(),
                processor.readPlaylistOutput(new FakeProcess(entry, 0)));
    }

    /**
     * Tests that the processor correctly handles SoundCloud "not found" errors.
     * 
     * @throws Exception if playlist extraction fails
     */
    @Test
    public void soundCloudNotFoundDoesNotImplyAuthIssue() throws Exception {
        String entry = "error: [soundcloud:set] user/sets/login: unable to download json metadata: http error 404: not found";
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> processor.readPlaylistOutput(new FakeProcess(entry, 1)));
        assertEquals(entry, failure.getMessage());
    }

    /**
     * A fake process implementation for testing playlist extraction.
     */
    private static class FakeProcess extends Process {
        private final InputStream output;
        private final int code;

        FakeProcess(String output, int code) {
            this.output = new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8));
            this.code = code;
        }

        // Process method implementations for the fake process.
        @Override public OutputStream getOutputStream() { return OutputStream.nullOutputStream(); }
        @Override public InputStream getInputStream() { return output; }
        @Override public InputStream getErrorStream() { return InputStream.nullInputStream(); }
        @Override public int waitFor() { return code; }
        @Override public int exitValue() { return code; }
        @Override public void destroy() {}
    }
}
