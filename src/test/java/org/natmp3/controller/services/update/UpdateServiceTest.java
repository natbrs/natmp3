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
        assertThrows(IOException.class, () -> UpdateService.parseManifest(json, "linux-x64"));
    }

    /**
     * Tests that each release platform is accepted with its expected installer format.
     *
     * @throws Exception if manifest parsing fails
     */
    @Test
    public void acceptsEachReleasePlatformAndItsExpectedInstaller() throws Exception {
        for (String[] target : new String[][] {
                {"windows-x64", "msi"}, {"linux-x64", "deb"}, {"linux-arm64", "deb"},
                {"macos-x64", "dmg"}, {"macos-arm64", "dmg"}
        }) {
            String url = "https://github.com/natbrs/natmp3/releases/download/v1.2.3/NatMP3-1.2.3-"
                    + target[0] + "." + target[1];
            String json = "{\"version\":\"1.2.3\",\"assets\":{\"" + target[0] + "\":{\"url\":\"" + url
                    + "\",\"size\":4,\"sha256\":\"" + "a".repeat(64) + "\"}}}";
            assertEquals(target[1], UpdateService.parseManifest(json, target[0]).extension());
            if (target[0].equals("linux-arm64")) {
                assertThrows(IOException.class, () -> UpdateService.parseManifest(
                        json.replace("NatMP3-1.2.3-linux-arm64.deb", "NatMP3-1.2.3-linux-x64.deb"), target[0]));
            }
        }
    }

    /**
     * Tests that the Linux ARM64 platform is correctly selected for both "aarch64" and "arm64" architecture names.
     *
     * @throws Exception if platform detection fails
     */
    @Test
    public void selectsLinuxArm64ForBothArchitectureNames() throws Exception {
        assertEquals("linux-arm64", UpdateService.currentPlatform("Linux", "aarch64"));
        assertEquals("linux-arm64", UpdateService.currentPlatform("Linux", "arm64"));
        assertThrows(IOException.class, () -> UpdateService.currentPlatform("Windows 11", "aarch64"));
        assertThrows(IOException.class, () -> UpdateService.currentPlatform("Windows 11", "arm64"));
    }

    /**
     * Tests that the Linux package format is correctly determined from the OS release ID and ID_LIKE fields.
     */
    @Test
    public void selectsLinuxFormatFromIdAndOrderedIdLike() {
        assertEquals("deb", UpdateService.linuxPackageFormat("ID=ubuntu\nID_LIKE=debian"));
        assertEquals("deb", UpdateService.linuxPackageFormat("ID=custom\nID_LIKE='ubuntu debian'"));
        assertEquals("rpm", UpdateService.linuxPackageFormat("ID=fedora\nID_LIKE=debian"));
        assertEquals("rpm", UpdateService.linuxPackageFormat("ID=opensuse-tumbleweed"));
        assertEquals("rpm", UpdateService.linuxPackageFormat("ID=custom\nID_LIKE=\"rhel fedora\""));
        assertEquals("tar.gz", UpdateService.linuxPackageFormat("ID=arch\nID_LIKE=unknown"));
        assertEquals("tar.gz", UpdateService.linuxPackageFormat("# ID=ubuntu\nNAME=unknown"));
    }

    /**
     * Tests that the OS release files are read in priority order and that the method falls back correctly when the primary file is absent.
     *
     * @throws Exception if reading the OS release files fails
     */
    @Test
    public void readsOsReleaseInPriorityOrderAndFallsBackWhenAbsent() throws Exception {
        Path etc = folder.getRoot().toPath().resolve("etc-os-release");
        Path usr = folder.getRoot().toPath().resolve("usr-os-release");
        assertEquals("tar.gz", UpdateService.linuxPackageFormat(etc, usr));
        Files.writeString(usr, "ID=fedora\n");
        assertEquals("rpm", UpdateService.linuxPackageFormat(etc, usr));
        Files.writeString(etc, "ID=debian\n");
        assertEquals("deb", UpdateService.linuxPackageFormat(etc, usr));
        assertThrows(IOException.class, () -> UpdateService.linuxPackageFormat(folder.getRoot().toPath(), usr));
    }

    /**
     * Tests that each Linux format is validated and that mismatched assets are rejected.
     *
     * @throws Exception if manifest parsing fails
     */
    @Test
    public void validatesEachLinuxFormatAndRejectsMismatchedAssets() throws Exception {
        for (String platform : List.of("linux-x64", "linux-arm64")) {
            for (String extension : List.of("deb", "rpm", "tar.gz")) {
                String key = extension.equals("deb") ? platform : platform + "-" + extension;
                String url = "https://github.com/natbrs/natmp3/releases/download/v1.2.3/NatMP3-1.2.3-"
                        + platform + "." + extension;
                JSONObject asset = new JSONObject().put("url", url).put("size", 4).put("sha256", "a".repeat(64));
                JSONObject assets = new JSONObject().put(key, asset);
                JSONObject root = new JSONObject().put("version", "1.2.3").put("assets", assets);
                assertEquals(extension, UpdateService.parseManifest(root.toString(), platform, extension).extension());
                asset.put("url", url.replace(platform + ".", "linux-other."));
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, extension));
                asset.put("url", url.replace("github.com", "example.com"));
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, extension));
                asset.put("url", url).put("size", 0);
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, extension));
                asset.put("size", 4.5);
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, extension));
                asset.put("size", "4");
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, extension));
                asset.put("size", 2L * 1024 * 1024 * 1024 + 1);
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, extension));
                asset.put("size", 4).put("sha256", "bad");
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, extension));
                asset.put("sha256", "a".repeat(64));
                assertThrows(IOException.class, () -> UpdateService.parseManifest(root.toString(), platform, "zip"));
            }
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
                : os.contains("mac") ? (arm ? "macos-arm64" : "macos-x64")
                : (arm ? "linux-arm64" : "linux-x64");
        Assume.assumeFalse(arm && os.contains("win"));
        String ext = platform.startsWith("windows") ? "msi" : platform.startsWith("linux")
                ? UpdateService.linuxPackageFormat(Path.of("/etc/os-release"), Path.of("/usr/lib/os-release")) : "dmg";
        String key = platform.startsWith("linux") && !ext.equals("deb") ? platform + "-" + ext : platform;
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
                    .put(key, new JSONObject().put("url", url).put("size", 4)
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
