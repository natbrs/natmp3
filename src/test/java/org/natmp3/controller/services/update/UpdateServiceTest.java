package org.natmp3.controller.services.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * Tests for the UpdateService functionality, ensuring correct version
 * comparison,
 * manifest validation, and download verification.
 */
public class UpdateServiceTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    /**
     * Tests the comparison of stable version strings.
     * 
     * @throws Exception if version comparison fails
     */
    @Test
    public void comparesStableVersionsNumerically() throws Exception {
        assertTrue(UpdateService.compareVersions("1.10.0", "1.9.9") > 0);
        assertTrue(UpdateService.compareVersions("1.0.0", "2.0.0") < 0);
        assertEquals(0, UpdateService.compareVersions("1.2.3", "1.2.3"));
        assertThrows(IOException.class, () -> UpdateService.compareVersions("1.2.3-rc1", "1.2.3"));
    }

    /**
     * Tests the validation of update manifests and rejection of untrusted URLs.
     *
     * @throws Exception if manifest validation fails
     */
    @Test
    public void validatesManifestAndRejectsUntrustedUrls() throws Exception {
        String hash = "a".repeat(64);
        String url = "https://github.com/natbrs/natmp3/releases/download/v1.2.3/NatMP3-1.2.3-windows-x64.msi";
        String json = manifest(url, 4, hash);
        UpdateService.Release release = UpdateService.parseManifest(json, "windows-x64");
        assertEquals("1.2.3", release.version());
        assertThrows(IOException.class,
                () -> UpdateService.parseManifest(manifest("https://example.com/file", 4, hash), "windows-x64"));
        assertThrows(IOException.class, () -> UpdateService.parseManifest(manifest(url, 0, hash), "windows-x64"));
        assertThrows(IOException.class, () -> UpdateService.parseManifest(manifest(url, 4, "bad"), "windows-x64"));
        assertThrows(IOException.class, () -> UpdateService.parseManifest(json, "linux-arm64"));
    }

    @Test
    public void acceptsEachReleasePlatformAndItsExpectedInstaller() throws Exception {
        for (String[] target : new String[][] {
                {"windows-x64", "msi"}, {"linux-x64", "deb"},
                {"macos-x64", "dmg"}, {"macos-arm64", "dmg"}
        }) {
            String url = "https://github.com/natbrs/natmp3/releases/download/v1.2.3/NatMP3-1.2.3-"
                    + target[0] + "." + target[1];
            String json = "{\"version\":\"1.2.3\",\"assets\":{\"" + target[0] + "\":{\"url\":\"" + url
                    + "\",\"size\":4,\"sha256\":\"" + "a".repeat(64) + "\"}}}";
            assertEquals(target[1], UpdateService.parseManifest(json, target[0]).extension());
        }
    }

    /**
     * Tests the verification of download size, hash, and progress reporting.
     *
     * @throws Exception if download verification fails
     */
    @Test
    public void verifiesSizeHashAndProgress() throws Exception {
        byte[] content = "test".getBytes(StandardCharsets.UTF_8);
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        String url = "https://github.com/natbrs/natmp3/releases/download/v1.2.3/NatMP3-1.2.3-windows-x64.msi";
        UpdateService.Release release = UpdateService.parseManifest(manifest(url, content.length, hash), "windows-x64");
        Path staging = folder.newFile().toPath();
        List<Double> progress = new ArrayList<>();
        UpdateService.verifyDownload(new ByteArrayInputStream(content), staging, release, progress::add);
        assertEquals("test", Files.readString(staging));
        assertEquals(1.0, progress.get(progress.size() - 1), 0.0);
        assertThrows(IOException.class, () -> UpdateService.verifyDownload(
                new ByteArrayInputStream("bad!".getBytes(StandardCharsets.UTF_8)), staging, release, ignored -> {
                }));
        assertThrows(IOException.class, () -> UpdateService.verifyDownload(
                new ByteArrayInputStream("extra".getBytes(StandardCharsets.UTF_8)), staging, release, ignored -> {
                }));
        assertThrows(IOException.class, () -> UpdateService.verifyDownload(
                new ByteArrayInputStream("no".getBytes(StandardCharsets.UTF_8)), staging, release, ignored -> {
                }));
    }

    /**
     * Tests that progress is reported correctly during download.
     *
     * @throws Exception if download verification fails
     */
    @Test
    public void reportsProgressDuringDownload() throws Exception {
        byte[] content = new byte[150000];
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        String url = "https://github.com/natbrs/natmp3/releases/download/v1.2.3/NatMP3-1.2.3-windows-x64.msi";
        UpdateService.Release release = UpdateService.parseManifest(manifest(url, content.length, hash), "windows-x64");
        List<Double> progress = new ArrayList<>();
        UpdateService.verifyDownload(new ByteArrayInputStream(content), folder.newFile().toPath(), release,
                progress::add);
        assertTrue(progress.size() > 1);
        assertTrue(progress.get(0) > 0 && progress.get(0) < 1);
        assertEquals(1.0, progress.get(progress.size() - 1), 0.0);
    }

    /**
     * Generates a JSON manifest string for the given URL, size, and hash.
     *
     * @param url  the URL of the asset
     * @param size the size of the asset in bytes
     * @param hash the SHA-256 hash of the asset
     * @return the JSON manifest string
     */
    private static String manifest(String url, long size, String hash) {
        return "{\"version\":\"1.2.3\",\"assets\":{\"windows-x64\":{\"url\":\"" + url
                + "\",\"size\":" + size + ",\"sha256\":\"" + hash + "\"}}}";
    }
}
