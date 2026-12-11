package org.natmp3.controller.services.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Assume;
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
    public void comparesSemanticVersionsByPrecedence() throws Exception {
        assertTrue(UpdateService.compareVersions("1.10.0", "1.9.9") > 0);
        assertTrue(UpdateService.compareVersions("1.0.0", "2.0.0") < 0);
        assertEquals(0, UpdateService.compareVersions("1.2.3", "1.2.3"));
        String[] ordered = {"1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta",
                "1.0.0-beta.2", "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0"};
        for (int i = 0; i < ordered.length - 1; i++) {
            assertTrue(ordered[i], UpdateService.compareVersions(ordered[i], ordered[i + 1]) < 0);
        }

        assertEquals(0, UpdateService.compareVersions("1.0.0-beta.1+build.2", "1.0.0-beta.1+other"));
        assertTrue(UpdateService.compareVersions("1.0.0-99999999999999999999", "1.0.0-11") > 0);
        for (String invalid : List.of("1.0", "01.0.0", "1.0.0-beta.01", "1.0.0-", "1.0.0+",
                "1.0.0-rc..1", "1.0.0_foo")) {
            assertThrows(invalid, IOException.class, () -> UpdateService.compareVersions(invalid, "1.0.0"));
        }
    }

    /**
     * Tests the detection of Windows preview upgrades with the same installer version.
     * 
     * @throws Exception if version comparison fails
     */
    @Test
    public void detectsWindowsPreviewUpgradesWithTheSameInstallerVersion() throws Exception {
        assertTrue(UpdateService.sameInstallerVersion("1.0.0-beta.1", "1.0.0-beta.2"));
        assertTrue(UpdateService.sameInstallerVersion("1.0.0-beta.1", "1.0.0"));
        assertFalse(UpdateService.sameInstallerVersion("1.0.0-beta.1", "1.0.1"));
        assertFalse(UpdateService.sameInstallerVersion("1.0.0", "1.0.0+build.2"));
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
     * Tests that prerelease checks all release pages while stable checks only the stable channel.
     * 
     * @throws Exception if any HTTP or JSON processing fails
     */
    @Test
    public void prereleaseChecksAllReleasePagesButStableUsesOnlyStableChannel() throws Exception {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);
        boolean arm = arch.equals("arm64") || arch.equals("aarch64");
        String platform = os.contains("win") ? "windows-x64"
                : os.contains("mac") ? (arm ? "macos-arm64" : "macos-x64") : "linux-x64";
        Assume.assumeFalse(arm && !os.contains("mac"));
        String ext = platform.startsWith("windows") ? "msi" : platform.startsWith("linux") ? "deb" : "dmg";
        AtomicInteger pages = new AtomicInteger();
        AtomicBoolean finalReleaseAvailable = new AtomicBoolean();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/releases", exchange -> {
            int page = Integer.parseInt(exchange.getRequestURI().getQuery().substring(5));
            pages.incrementAndGet();
            JSONArray entries = new JSONArray();
            if (page == 1) {
                for (int i = 0; i < 100; i++) {
                    entries.put(new JSONObject().put("tag_name", "v0.0." + i)
                            .put("draft", false).put("prerelease", false));
                }
            } else {
                entries.put(new JSONObject().put("tag_name", "v1.0.0")
                        .put("draft", false).put("prerelease", false));
                entries.put(new JSONObject().put("tag_name", "v1.1.0-beta.2")
                        .put("draft", false).put("prerelease", true));
                entries.put(new JSONObject().put("tag_name", "v9.0.0-beta.1")
                        .put("draft", true).put("prerelease", true));
                entries.put(new JSONObject().put("tag_name", "v2.0.0-beta.01")
                        .put("draft", false).put("prerelease", true));
                if (finalReleaseAvailable.get()) {
                    entries.put(new JSONObject().put("tag_name", "v1.1.0")
                            .put("draft", false).put("prerelease", false));
                }
            }
            byte[] data = entries.toString().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            try (var body = exchange.getResponseBody()) { body.write(data); }
        });
        server.createContext("/manifest", exchange -> {
            String version = exchange.getRequestURI().getPath().endsWith("/stable") ? "1.0.0"
                    : exchange.getRequestURI().getPath().substring("/manifest/".length());
            String url = "https://github.com/natbrs/natmp3/releases/download/v" + version
                    + "/NatMP3-" + version + "-" + platform + "." + ext;
            String json = new JSONObject().put("version", version).put("assets", new JSONObject()
                    .put(platform, new JSONObject().put("url", url).put("size", 4)
                            .put("sha256", "a".repeat(64)))).toString();
            byte[] data = json.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, data.length);
            try (var body = exchange.getResponseBody()) { body.write(data); }
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            UpdateService updates = new UpdateService(HttpClient.newHttpClient(), URI.create(base + "/manifest/stable"),
                    page -> URI.create(base + "/releases?page=" + page),
                    version -> URI.create(base + "/manifest/" + version));
            assertEquals("1.0.0", updates.check("0.9.0").orElseThrow().version());
            assertEquals(0, pages.get());
            assertEquals("1.1.0-beta.2", updates.check("1.0.0-beta.1").orElseThrow().version());
            assertEquals(2, pages.get());
            finalReleaseAvailable.set(true);
            assertEquals("1.1.0", updates.check("1.1.0-beta.2").orElseThrow().version());
            assertTrue(updates.check("2.0.0-beta.1").isEmpty());
            UpdateService mismatched = new UpdateService(HttpClient.newHttpClient(),
                    URI.create(base + "/manifest/1.1.0-beta.2"),
                    page -> URI.create(base + "/releases?page=" + page),
                    version -> URI.create(base + "/manifest/stable"));
            assertThrows(IOException.class, () -> mismatched.check("1.0.0"));
            assertThrows(IOException.class, () -> mismatched.check("1.0.0-beta.1"));
        } finally {
            server.stop(0);
        }
    }

    /**
     * Tests the acceptance of prerelease manifests with exact asset URLs.
     * 
     * @throws Exception if manifest parsing fails
     */
    @Test
    public void acceptsPrereleaseManifestWithExactAssetUrl() throws Exception {
        String version = "1.0.0-beta.1";
        String url = "https://github.com/natbrs/natmp3/releases/download/v" + version
                + "/NatMP3-" + version + "-windows-x64.msi";
        String json = manifest(url, 4, "a".repeat(64)).replace("\"1.2.3\"", "\"" + version + "\"");
        assertEquals(version, UpdateService.parseManifest(json, "windows-x64").version());
        assertThrows(IOException.class, () -> UpdateService.parseManifest(
                json.replace("NatMP3-1.0.0-beta.1", "NatMP3-1.0.0"), "windows-x64"));
        String withMetadata = "1.0.0-beta.1+build.5";
        String metadataUrl = "https://github.com/natbrs/natmp3/releases/download/v" + withMetadata
                + "/NatMP3-1.0.0-beta.1_build.5-windows-x64.msi";
        String metadataJson = manifest(metadataUrl, 4, "a".repeat(64))
                .replace("\"1.2.3\"", "\"" + withMetadata + "\"");
        assertEquals(withMetadata, UpdateService.parseManifest(metadataJson, "windows-x64").version());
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
