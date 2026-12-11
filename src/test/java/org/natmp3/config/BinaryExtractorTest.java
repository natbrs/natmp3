package org.natmp3.config;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.controller.services.validation.ToolStatus;

/**
 * Tests for the BinaryExtractor class.
 */
public class BinaryExtractorTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private String originalOs;
    private String originalArch;
    private String originalTmp;

    /**
     * Sets up the test environment by storing the original system properties and
     * configuring the temporary folder and architecture.
     */
    @Before
    public void setUp() {
        originalOs = System.getProperty("os.name");
        originalArch = System.getProperty("os.arch");
        originalTmp = System.getProperty("java.io.tmpdir");
        System.setProperty("java.io.tmpdir", temporaryFolder.getRoot().getAbsolutePath());
        System.setProperty("os.arch", "x86_64");
    }

    @After
    /**
     * Restores the original system properties after each test.
     */
    public void restoreProperties() {
        System.setProperty("os.name", originalOs);
        System.setProperty("os.arch", originalArch);
        System.setProperty("java.io.tmpdir", originalTmp);
    }

    /**
     * Verifies that the macOS version of yt-dlp does not reuse the old cached
     * binary and correctly extracts a new one.
     * 
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void macYtDlpDoesNotReuseOldCache() throws Exception {
        Assume.assumeTrue(originalOs.toLowerCase().contains("mac"));
        System.setProperty("os.name", "Mac OS X");
        Path oldCache = temporaryFolder.getRoot().toPath().resolve("natmp3_macos_x86_64/yt-dlp");
        Files.createDirectories(oldCache.getParent());
        Files.writeString(oldCache, "old binary");

        Path extracted = Path.of(BinaryExtractor.getExtractedBinaryPath("yt-dlp"));
        assertNotEquals(oldCache, extracted);
        assertTrue(Files.isExecutable(extracted));
        assertEquals("old binary", Files.readString(oldCache));

        MessageDigest expected = MessageDigest.getInstance("SHA-256");
        try (InputStream in = BinaryExtractor.class.getResourceAsStream("/bin/macos/x86_64/yt-dlp")) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                expected.update(buffer, 0, count);
            }
        }
        byte[] expectedHash = expected.digest();
        assertTrue(extracted.getFileName().toString().contains(HexFormat.of().formatHex(expectedHash)));
        if (!originalArch.equalsIgnoreCase("arm64") && !originalArch.equalsIgnoreCase("aarch64")) {
            MessageDigest actual = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(extracted)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    actual.update(buffer, 0, count);
                }
            }
            assertArrayEquals(expectedHash, actual.digest());
        }
        assertEquals(extracted.toString(), BinaryExtractor.getExtractedBinaryPath("yt-dlp"));

        Files.write(extracted, new byte[0]);
        assertEquals(extracted.toString(), BinaryExtractor.getExtractedBinaryPath("yt-dlp"));
        assertTrue(Files.size(extracted) > 0);
        if (originalArch.equalsIgnoreCase("x86_64") || originalArch.equalsIgnoreCase("amd64")) {
            Process process = new ProcessBuilder(extracted.toString(), "--version").redirectErrorStream(true).start();
            try {
                assertTrue("yt-dlp version check timed out", process.waitFor(30, TimeUnit.SECONDS));
                assertEquals(0, process.exitValue());
                assertTrue(new String(process.getInputStream().readAllBytes()).trim()
                        .matches("\\d{4}\\.\\d{2}\\.\\d{2}.*"));
            } finally {
                process.destroyForcibly();
            }
        }
    }

    /**
     * Verifies legacy shared-cache files are not reused on Linux or Windows.
     *
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void otherPlatformsDoNotReuseLegacyCacheFiles() throws Exception {
        for (String[] platform : new String[][] {
                { "Linux", "natmp3_linux_x86_64", "yt-dlp" },
                { "Windows 11", "natmp3_win_x86_64", "yt-dlp.exe" }
        }) {
            System.setProperty("os.name", platform[0]);
            Path cached = temporaryFolder.getRoot().toPath().resolve(platform[1]).resolve(platform[2]);
            Files.createDirectories(cached.getParent());
            Files.writeString(cached, "existing binary");
            Path extracted = Path.of(BinaryExtractor.getExtractedBinaryPath("yt-dlp"));
            assertNotEquals(cached.toAbsolutePath(), extracted);
            assertTrue(Files.isRegularFile(extracted));
            assertTrue(Files.size(extracted) > 0);
            assertTrue(extracted.getFileName().toString().matches("yt-dlp-[0-9a-f]{64}(\\.exe)?"));
            assertEquals("existing binary", Files.readString(cached));
        }
    }

    /**
     * Verifies that ARM64 resources are correctly extracted for both "aarch64" and "arm64" architecture names.
     * 
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void extractsArm64ResourcesForBothArchitectureNames() throws Exception {
        for (String[] target : new String[][] {
                { "Linux", "linux", "aarch64", "yt-dlp" },
                { "Windows 11", "win", "arm64", "yt-dlp.exe" }
        }) {
            System.setProperty("os.name", target[0]);
            String resource = "/bin/" + target[1] + "/" + target[2] + "/" + target[3];
            byte[] expectedHash;
            try (InputStream input = BinaryExtractor.class.getResourceAsStream(resource)) {
                expectedHash = MessageDigest.getInstance("SHA-256").digest(input.readAllBytes());
            }
            for (String arch : new String[] { "aarch64", "arm64" }) {
                System.setProperty("os.arch", arch);
                Path extracted = Path.of(BinaryExtractor.getExtractedBinaryPath("yt-dlp"));
                assertTrue(extracted.getParent().getFileName().toString().endsWith("_" + target[1] + "_" + target[2]));
                assertTrue(extracted.getFileName().toString().contains(HexFormat.of().formatHex(expectedHash)));
            }
        }
    }

    /**
     * Verifies that the cache directory for extracted binaries has private
     * permissions
     * on POSIX-compliant file systems.
     * 
     * @throws Exception if an error occurs while checking the cache directory
     *                   permissions
     */
    @Test
    public void cacheDirIsPrivateOnPosix() throws Exception {
        System.setProperty("os.name", "Linux");
        Path extracted = Path.of(BinaryExtractor.getExtractedBinaryPath("yt-dlp"));
        Path cacheDirectory = extracted.getParent();
        try {
            assertEquals(Set.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE),
                    Files.getPosixFilePermissions(cacheDirectory));
        } catch (UnsupportedOperationException ignored) {
            // The test also runs on filesystems without POSIX permission support.
        }
    }

    /**
     * Verifies that the bundled tools are used unless manually overridden in the ToolPathService.
     * 
     * @throws Exception if an error occurs while testing the tool paths
     */
    @Test
    public void useBundledToolsByDefault() throws Exception {
        System.setProperty("os.arch", originalArch);
        ToolPathService paths = new ToolPathService();
        assertEquals(BinaryExtractor.getExtractedBinaryPath("yt-dlp"), paths.getYtDlpPath());
        assertEquals(BinaryExtractor.getExtractedBinaryPath("ffmpeg"), paths.getFfmpegPath());
        assertEquals(BinaryExtractor.getExtractedBinaryPath("ffprobe"), paths.getFfprobePath());
        assertEquals(BinaryExtractor.getExtractedBinaryPath("deno"), paths.getDenoPath());

        String suffix = originalOs.toLowerCase().contains("win") ? ".exe" : "";
        Path customFfmpeg = temporaryFolder.newFile("ffmpeg" + suffix).toPath();
        Path customFfprobe = temporaryFolder.newFile("ffprobe" + suffix).toPath();
        paths.setFfmpegPath(customFfmpeg.toString());
        assertEquals(customFfmpeg.toString(), paths.getFfmpegPath());
        assertEquals(customFfprobe.toString(), paths.getFfprobePath());

        String missing = temporaryFolder.getRoot().toPath().resolve("missing-tool").toString();
        paths.setYtDlpPath(missing);
        paths.setFfmpegPath(missing);
        paths.setDenoPath(missing);
        assertEquals(missing, paths.getYtDlpPath());
        assertEquals(missing, paths.getFfmpegPath());
        assertEquals(missing, paths.getDenoPath());
        assertEquals(ToolStatus.NOT_FOUND, paths.getYtDlpStatus());
        paths.setYtDlpPath(null);
        paths.setFfmpegPath(null);
        paths.setDenoPath(null);
        assertEquals(BinaryExtractor.getExtractedBinaryPath("yt-dlp"), paths.getYtDlpPath());
        assertEquals(BinaryExtractor.getExtractedBinaryPath("ffmpeg"), paths.getFfmpegPath());
        assertEquals(BinaryExtractor.getExtractedBinaryPath("deno"), paths.getDenoPath());
    }

    /**
     * Verifies that missing bundled tools do not fall back to system commands.
     */ 
    @Test
    public void missingBundledToolsNeverUseSystemCommands() {
        System.setProperty("os.arch", "unsupported-architecture");
        ToolPathService paths = new ToolPathService();
        assertNull(paths.getYtDlpPath());
        assertNull(paths.getFfmpegPath());
        assertNull(paths.getFfprobePath());
        assertNull(paths.getDenoPath());
        assertEquals(ToolStatus.NOT_FOUND, paths.getYtDlpStatus());
        assertEquals(ToolStatus.NOT_FOUND, paths.getFfprobeStatus());
    }

    @Test
    public void repairsCorruptedCacheAndYtDlpFindsBothTools() throws Exception {
        System.setProperty("os.arch", originalArch);
        Path ffmpeg = Path.of(BinaryExtractor.getExtractedBinaryPath("ffmpeg"));
        Path ffprobe = Path.of(BinaryExtractor.getExtractedBinaryPath("ffprobe"));
        Path ytdlp = Path.of(BinaryExtractor.getExtractedBinaryPath("yt-dlp"));
        String extension = originalOs.toLowerCase().contains("win") ? ".exe" : "";
        assertEquals("ffmpeg" + extension, ffmpeg.getFileName().toString());
        assertEquals("ffprobe" + extension, ffprobe.getFileName().toString());
        assertEquals(ffmpeg.getParent(), ffprobe.getParent());

        Files.writeString(ffprobe, "corrupted");
        assertEquals(ffprobe.toString(), BinaryExtractor.getExtractedBinaryPath("ffprobe"));
        assertTrue(Files.size(ffprobe) > 9);
        assertTrue(Files.isExecutable(ffprobe));

        ToolPathService paths = new ToolPathService();
        paths.setFfmpegPath(ffmpeg.toString());
        paths.setYtDlpPath(ytdlp.toString());
        assertEquals(ffmpeg.toString(), paths.getFfmpegPath());
        assertEquals(ffprobe.toString(), paths.getFfprobePath());
        assertEquals(ytdlp.toString(), paths.getYtDlpPath());
        assertNotEquals(ToolStatus.NOT_FOUND, paths.getFfmpegStatus());
        assertEquals(ToolStatus.OK, paths.getFfprobeStatus());

        Path log = temporaryFolder.newFile("ytdlp.log").toPath();
        Process process = new ProcessBuilder(ytdlp.toString(), "--ignore-config", "--verbose", "--no-update",
                "--ffmpeg-location", ffmpeg.toString(), "--simulate", "invalid:")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue("yt-dlp timed out", process.waitFor(60, TimeUnit.SECONDS));
            String output = Files.readString(log);
            assertTrue(output, output.matches("(?s).*\\[debug\\] exe versions:.*ffmpeg .*"));
            assertTrue(output, output.matches("(?s).*\\[debug\\] exe versions:.*ffprobe .*"));
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
