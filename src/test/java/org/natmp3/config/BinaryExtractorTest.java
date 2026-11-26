package org.natmp3.config;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.concurrent.TimeUnit;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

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
        MessageDigest actual = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(extracted)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                actual.update(buffer, 0, count);
            }
        }
        assertArrayEquals(expected.digest(), actual.digest());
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
     * Verifies that other platforms (Linux and Windows) keep their existing cached
     * binary paths.
     * 
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void otherPlatformsKeepTheirExistingCachedPaths() throws Exception {
        for (String[] platform : new String[][] {
                { "Linux", "natmp3_linux_x86_64", "yt-dlp" },
                { "Windows 11", "natmp3_win_x86_64", "yt-dlp.exe" }
        }) {
            System.setProperty("os.name", platform[0]);
            Path cached = temporaryFolder.getRoot().toPath().resolve(platform[1]).resolve(platform[2]);
            Files.createDirectories(cached.getParent());
            Files.writeString(cached, "existing binary");
            assertEquals(cached.toString(), BinaryExtractor.getExtractedBinaryPath("yt-dlp"));
            assertEquals("existing binary", Files.readString(cached));
        }
    }
}
