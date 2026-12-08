package org.natmp3.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import org.natmp3.controller.services.validation.ChromiumDetector;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Tests for the UserDirs utility class.
 */
public class UserDirsTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    /**
     * Temporary folder for test files.
     */
    @Test
    public void detectsWindowsWithoutTreatingDarwinAsWindows() {
        String oldOs = System.getProperty("os.name");
        try {
            System.setProperty("os.name", "Windows 11");
            assertTrue(UserDirs.isWindows());
            assertTrue(ChromiumDetector.requiresManualCookieCheck("chrome"));
            assertFalse(ChromiumDetector.requiresManualCookieCheck("firefox"));

            System.setProperty("os.name", "Darwin");
            assertTrue(UserDirs.isMac());
            assertFalse(UserDirs.isWindows());
            assertFalse(ChromiumDetector.requiresManualCookieCheck("chrome"));

            System.setProperty("os.name", "Linux");
            assertFalse(UserDirs.isWindows());
            assertFalse(UserDirs.isMac());
        } finally {
            System.setProperty("os.name", oldOs);
        }
    }

    /**
     * Verifies that the binary cache keeps its existing user and platform layout.
     * 
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void binaryCacheKeepsItsExistingUserAndPlatformLayout() throws Exception {
        String oldTmp = System.getProperty("java.io.tmpdir");
        String oldHome = System.getProperty("user.home");
        try {
            System.setProperty("java.io.tmpdir", temporaryFolder.getRoot().getAbsolutePath());
            String home = UserDirs.getUserHome();
            String key = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(home.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
            Path cache = UserDirs.getBinaryCacheDirectory("linux", "x86_64");
            assertEquals(temporaryFolder.getRoot().toPath().resolve("natmp3_" + key + "_linux_x86_64"), cache);
            assertTrue(Files.isDirectory(cache));
            assertEquals(cache, UserDirs.getBinaryCacheDirectory("linux", "x86_64"));

            System.setProperty("user.home", temporaryFolder.getRoot().toPath().resolve("other-user").toString());
            assertNotEquals(cache, UserDirs.getBinaryCacheDirectory("linux", "x86_64"));
        } finally {
            System.setProperty("java.io.tmpdir", oldTmp);
            System.setProperty("user.home", oldHome);
        }
    }

    /**
     * Verifies that the binary cache rejects an existing file.
     * 
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void binaryCacheRejectsAnExistingFile() throws Exception {
        String oldTmp = System.getProperty("java.io.tmpdir");
        try {
            System.setProperty("java.io.tmpdir", temporaryFolder.getRoot().getAbsolutePath());
            Path cache = UserDirs.getBinaryCacheDirectory("linux", "x86_64");
            Files.delete(cache);
            Files.createFile(cache);
            assertThrows(IOException.class, () -> UserDirs.getBinaryCacheDirectory("linux", "x86_64"));
        } finally {
            System.setProperty("java.io.tmpdir", oldTmp);
        }
    }
}
