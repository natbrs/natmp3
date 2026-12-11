package org.natmp3.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.ArrayList;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import org.natmp3.controller.services.conversion.YtDlpService;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.controller.services.validation.UrlValidator;

/**
 * Unit tests for ConversionTask output handling
 */
public class ConversionTaskOutputTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();


    /**
     * Tests that TikTok 403 errors trigger retries only when authentication was used.
     */
    @Test
    public void retryTikTok403WithoutCookiesIfAuth() {
        List<String> args = List.of("yt-dlp", "--cookies-from-browser", "firefox", "-x", "https://example.com");
        assertEquals(List.of("yt-dlp", "-x", "https://example.com"),
                ConversionTask.anonymousTikTokRetry(args, "ERROR: HTTP Error 403: Forbidden"));
        assertEquals(List.of("yt-dlp", "-x", "https://example.com"),
                ConversionTask.anonymousTikTokRetry(
                        List.of("yt-dlp", "--cookies", "synthetic.txt", "-x", "https://example.com"),
                        "HTTP Error 403: Forbidden"));
        assertNull(ConversionTask.anonymousTikTokRetry(args, "ERROR: video is private"));
        assertNull(ConversionTask.anonymousTikTokRetry(List.of("yt-dlp", "https://example.com"), "HTTP Error 403"));
        assertTrue(args.contains("--cookies-from-browser"));
    }

    /**
     * Tests that the resolution selector and sort arguments are preserved for TikTok videos.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void tiktokKeepsTheResolutionSelectorAndSort() throws Exception {
        ConversionTask task = new ConversionTask("https://www.tiktok.com/@a/video/123",
                folder.getRoot().getAbsolutePath(), "mp4", "576p", null, null);
        Method sort = ConversionTask.class.getDeclaredMethod("addVideoResolutionSort", List.class);
        sort.setAccessible(true);
        List<String> args = new ArrayList<>(List.of("--format", "bestvideo*+bestaudio/best"));
        sort.invoke(task, args);
        new YtDlpService(new PreferencesService(), new UrlValidator())
                .injectPlatformResilienceArgs("https://www.tiktok.com/@a/video/123", args);
        assertEquals("bestvideo*+bestaudio/best", args.get(args.indexOf("--format") + 1));
        assertEquals("res:576", args.get(args.indexOf("--format-sort") + 1));
        assertTrue(args.contains("--format-sort-force"));
        assertFalse(args.contains("-f"));
    }
    
    /**
     * Tests that the conversion task uses the selected ffmpeg and requires its ffprobe.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void conversionUsesSelectedFfmpegAndRequiresItsFfprobe() throws Exception {
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        Path ffmpeg = folder.newFile(windows ? "ffmpeg.exe" : "ffmpeg").toPath();
        assertTrue(ffmpeg.toFile().setExecutable(true));
        Path java = Path.of(System.getProperty("java.home"), "bin", windows ? "java.exe" : "java");
        ToolPathService paths = new ToolPathService();
        paths.setFfmpegPath(ffmpeg.toString());
        paths.setYtDlpPath(java.toString());
        List<String> output = new ArrayList<>();
        ConversionTask task = new ConversionTask("invalid:", folder.getRoot().getAbsolutePath(),
                "mkv", "Best", output::add, null, null, paths);

        task.startConversion();

        assertEquals("Failed", task.getStatus());
        assertTrue(output.toString(), output.stream().anyMatch(line -> line.contains("adjacent ffprobe")));
    }

    /**
     * Helper method to create a ConversionTask with the given format
     * 
     * @param format - The desired output format for the ConversionTask
     */
    private ConversionTask task(String format) {
        return new ConversionTask("https://example.com/media", folder.getRoot().getAbsolutePath(),
                format, "Best", null, null);
    }

    /**
     * Helper method to create an output file for the given ConversionTask with the specified extension
     *
     * @param task - The ConversionTask for which to create the output
     * @param extension - The file extension for the output file
     * @return The path to the created output file
     * @throws Exception If an error occurs while creating the file
     */
    private Path createOutput(ConversionTask task, String extension) throws Exception {
        Path output = folder.getRoot().toPath().resolve("media_" + task.getRunToken() + "." + extension);
        Files.write(output, new byte[2048]);
        return output;
    }

    /**
     * Test that an existing AAC file in an M4A container is accepted and its sidecar files are found
     * 
     * @throws Exception If an error occurs during the test
     */
    @Test
    public void acceptsExistingAacInM4aContainerAndFindsItsSidecars() throws Exception {
        ConversionTask task = task("aac");
        Path output = createOutput(task, "m4a");
        Path json = output.resolveSibling(output.getFileName().toString().replace(".m4a", ".info.json"));
        Files.writeString(json, "{}");

        assertTrue(task.completeSuccessfulProcess());
        assertEquals(output.toString(), task.getLastOutputFile());
        assertTrue(Files.exists(json));
    }

    /**
     * Test that converted AAC files and other requested formats are accepted
     *
     * @throws Exception If an error occurs during the test
     */
    @Test
    public void acceptsConvertedAacAndOtherRequestedFormats() throws Exception {
        ConversionTask aac = task("aac");
        Path output = createOutput(aac, "aac");
        assertTrue(aac.completeSuccessfulProcess());
        assertEquals(output.toString(), aac.getLastOutputFile());

        ConversionTask mp3 = task("mp3");
        Path mp3Output = createOutput(mp3, "mp3");
        assertTrue(mp3.completeSuccessfulProcess());
        assertEquals(mp3Output.toString(), mp3.getLastOutputFile());
    }

    /**
     * Test that a missing output file causes the process to fail without selecting another recent file
     *
     * @throws Exception If an error occurs during the test
     */
    @Test
    public void missingOutputFailsWithoutSelectingAnotherRunsFile() throws Exception {
        ConversionTask task = task("aac");
        Path unrelated = folder.getRoot().toPath().resolve("other_123456.m4a");
        Files.write(unrelated, new byte[2048]);
        Path sidecar = folder.getRoot().toPath().resolve("media_" + task.getRunToken() + ".info.json");
        Files.writeString(sidecar, "{}");

        assertFalse(task.completeSuccessfulProcess());
        assertTrue(task.getLog().contains("ERROR: yt-dlp completed without producing"));
        assertTrue(Files.exists(unrelated));
        assertTrue(task.deleteRunFiles());
        assertFalse(Files.exists(sidecar));
        assertTrue(Files.exists(unrelated));
    }

    /**
     * Test that wrong extensions and small files are rejected.
     *
     * @throws Exception If an error occurs during the test
     */
    @Test
    public void rejectsWrongExtensionAndSmallFiles() throws Exception {
        ConversionTask task = task("mp3");
        createOutput(task, "m4a");
        Path small = folder.getRoot().toPath().resolve("media_" + task.getRunToken() + ".mp3");
        Files.write(small, new byte[100]);
        assertFalse(task.completeSuccessfulProcess());
    }

    /**
     * Test that a wrong extension and small files are rejected
     *
     * @throws Exception If an error occurs during the test
     */
    @Test
    public void fixedRetryDoesNotPickAnUnrelatedRecentFile() throws Exception {
        Path root = folder.getRoot().toPath();
        ConversionTask task = new ConversionTask("https://example.com/media", root.toString(), "aac", "Best",
                null, null, root.resolve("retry.%(ext)s").toString());
        Files.write(root.resolve("other.m4a"), new byte[2048]);
        assertFalse(task.completeSuccessfulProcess());
    }

    /**
     * Test that a fixed retry does not pick an unrelated recent file
     *
     * @throws Exception If an error occurs during the test
     */
    @Test
    public void processRecognizesAacAlreadyInM4a() throws Exception {
        ConversionTask task = task("aac");
        Path output = createOutput(task, "m4a");
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        ProcessBuilder process = new ProcessBuilder(java.toString(), "-cp", System.getProperty("java.class.path"),
                FakeYtDlp.class.getName(), output.toString());
        Method execute = ConversionTask.class.getDeclaredMethod("executeProcess", ProcessBuilder.class);
        execute.setAccessible(true);

        assertTrue((boolean) execute.invoke(task, process));
        assertEquals(output.toString(), task.getLastOutputFile());
    }

    /**
     * Test that concurrent batch tasks receive distinct run tokens
     */
    @Test
    public void concurrentBatchTasksReceiveDistinctRunTokens() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            assertTrue(tokens.add(task("aac").getRunToken()));
        }
    }

    /**
     * Test that the fake YtDlp process prints the expected messages for an existing AAC file in an M4A container
     *
     * @throws Exception If an error occurs during the test
     */
    public static class FakeYtDlp {
        public static void main(String[] args) {
            System.out.println("[download] Destination: " + args[0]);
            System.out.println("[ExtractAudio] Not converting audio " + args[0]
                    + "; file is already in target format aac");
            System.out.println("[Metadata] Adding metadata to \"" + args[0] + "\"");
        }
    }
}
