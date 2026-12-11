package org.natmp3.controller.services.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.function.DoubleConsumer;

import org.json.JSONException;
import org.json.JSONObject;
import org.natmp3.config.UserDirs;

/**
 * Provides functionality to check for and validate updates for the application.
 */
public final class UpdateService {

    private static final URI MANIFEST = URI.create(
            "https://github.com/natbrs/natmp3/releases/latest/download/latest.json");
    private static final long MAX_PACKAGE_SIZE = 2L * 1024 * 1024 * 1024;
    private static final int MAX_MANIFEST_SIZE = 64 * 1024;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /**
     * Represents a release of the application.
     *
     * @param version   the version of the release
     * @param url       the URL to download the release
     * @param size      the size of the release in bytes
     * @param sha256    the SHA-256 hash of the release
     * @param extension the file extension of the release
     */
    public record Release(String version, URI url, long size, String sha256, String extension) { }

    /**
     * Checks for updates for the application.
     *
     * @return an Optional containing the release if an update is available, or an
     *         empty Optional if no update is available
     * @throws IOException          if an I/O error occurs
     * @throws InterruptedException if the operation is interrupted
     */
    public Optional<Release> check() throws IOException, InterruptedException {
        String currentVersion = UpdateService.class.getPackage().getImplementationVersion();
        if (currentVersion == null || !currentVersion.matches("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)")) {
            throw new IOException("Application version is unavailable; update checks require a release build");
        }
        String platform = currentPlatform();
        HttpRequest request = HttpRequest.newBuilder(MANIFEST).timeout(Duration.ofSeconds(30)).GET().build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("Update manifest returned HTTP " + response.statusCode());
            }
            byte[] data = body.readNBytes(MAX_MANIFEST_SIZE + 1);
            if (data.length > MAX_MANIFEST_SIZE) {
                throw new IOException("Update manifest is too large");
            }
            Release release = parseManifest(new String(data, StandardCharsets.UTF_8), platform);
            return compareVersions(release.version(), currentVersion) > 0 ? Optional.of(release) : Optional.empty();
        }
    }

    /**
     * Parses the update manifest JSON and extracts the release information for the
     * specified platform.
     *
     * @param json     - The update manifest JSON
     * @param platform - The platform to extract the release information for
     * @return the release information
     * @throws IOException if the manifest is invalid or cannot be parsed
     */
    static Release parseManifest(String json, String platform) throws IOException {
        try {
            JSONObject root = new JSONObject(json);
            String version = root.getString("version");
            JSONObject asset = root.getJSONObject("assets").getJSONObject(platform);
            return validateAsset(version, platform, URI.create(asset.getString("url")),
                    asset.getLong("size"), asset.getString("sha256"));
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("Invalid update manifest", e);
        }
    }

    /**
     * Validates the update asset metadata and constructs a Release object.
     * 
     * @param version  - The version of the release
     * @param platform - The platform of the release
     * @param url      - The URL to download the release
     * @param size     - The size of the release in bytes
     * @param hash     - The SHA-256 hash of the release
     * 
     * @return the constructed Release object
     * @throws IOException if the asset metadata is invalid
     */
    private static Release validateAsset(String version, String platform, URI url, long size, String hash)
            throws IOException {
        compareVersions(version, version);
        String extension = switch (platform) {
            case "windows-x64" -> "msi";
            case "linux-x64" -> "deb";
            case "macos-x64", "macos-arm64" -> "dmg";
            default -> throw new IOException("Updates are not available for " + platform);
        };
        String name = "NatMP3-" + version + "-" + platform + "." + extension;
        URI expected = URI.create("https://github.com/natbrs/natmp3/releases/download/v" + version + "/" + name);
        if (!expected.equals(url) || size <= 0 || size > MAX_PACKAGE_SIZE || !hash.matches("[0-9a-f]{64}")) {
            throw new IOException("Invalid update asset metadata");
        }
        return new Release(version, url, size, hash, extension);
    }

    /**
     * Compares two version strings in the format "x.y.z".
     * 
     * @param a - The first version string
     * @param b - The second version string
     * @return a negative integer, zero, or a positive integer as the first version
     *         is less than, equal to, or greater than the second version
     * @throws IOException if either version string is invalid
     */
    static int compareVersions(String a, String b) throws IOException {
        String pattern = "(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)";
        if (!a.matches(pattern) || !b.matches(pattern)) {
            throw new IOException("Invalid stable version");
        }
        String[] left = a.split("\\.");
        String[] right = b.split("\\.");
        for (int i = 0; i < left.length; i++) {
            int result = new BigInteger(left[i]).compareTo(new BigInteger(right[i]));
            if (result != 0) {
                return result;
            }
        }
        return 0;
    }

    /**
     * Determines the current platform string based on the operating system and
     * architecture.
     * 
     * @return the platform string (e.g., "windows-x64", "macos-x64", "macos-arm64",
     *         "linux-x64")
     * @throws IOException if the platform is not supported
     */
    private static String currentPlatform() throws IOException {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
        boolean arm64 = arch.equals("aarch64") || arch.equals("arm64");
        if (UserDirs.isWindows() && x64)
            return "windows-x64";
        if (UserDirs.isMac() && x64)
            return "macos-x64";
        if (UserDirs.isMac() && arm64)
            return "macos-arm64";
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("linux") && x64)
            return "linux-x64";
        throw new IOException("No update package for this operating system and architecture");
    }

    /**
     * Downloads the specified release for the current platform.
     * 
     * @param release  - The release to download
     * @param progress - A callback to report download progress
     * @return the path to the downloaded file
     * @throws IOException          if an I/O error occurs during the download
     * @throws InterruptedException if the download is interrupted
     */
    public Path download(Release release, DoubleConsumer progress) throws IOException, InterruptedException {
        String platform = currentPlatform();
        Release validated = validateAsset(release.version(), platform, release.url(), release.size(), release.sha256());
        if (!validated.equals(release)) {
            throw new IOException("Invalid update package");
        }
        HttpRequest request = HttpRequest.newBuilder(release.url()).timeout(Duration.ofMinutes(10)).GET().build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("Update download returned HTTP " + response.statusCode());
            }
            Path directory = Path.of(UserDirs.getUserHome(), ".natmp3", "updates");
            Files.createDirectories(directory);
            Path staging = Files.createTempFile(directory, "natmp3-update-", ".part");
            boolean success = false;
            try {
                verifyDownload(body, staging, release, progress);
                if (Thread.currentThread().isInterrupted())
                    throw new InterruptedIOException("Update download interrupted");
                Path result = staging.resolveSibling(
                        staging.getFileName().toString().replaceFirst("\\.part$", "." + release.extension()));
                Files.move(staging, result);
                success = true;
                return result;
            } finally {
                if (!success)
                    Files.deleteIfExists(staging);
            }
        }
    }

    /**
     * Verifies the downloaded update package by checking its size and SHA-256 hash.
     * 
     * @param input    - The input stream of the downloaded file
     * @param staging  - The path to the staging file
     * @param release  - The release metadata
     * @param progress - A callback to report verification progress
     * @throws IOException if an I/O error occurs or the verification fails
     */
    static void verifyDownload(InputStream input, Path staging, Release release, DoubleConsumer progress)
            throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
        long total = 0;
        try (OutputStream output = Files.newOutputStream(staging, StandardOpenOption.TRUNCATE_EXISTING)) {
            byte[] buffer = new byte[65536];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted())
                    throw new InterruptedIOException("Update download interrupted");
                total += count;
                if (total > release.size())
                    throw new IOException("Update package exceeds expected size");
                digest.update(buffer, 0, count);
                output.write(buffer, 0, count);
                progress.accept((double) total / release.size());
            }
        }
        if (total != release.size()
                || !MessageDigest.isEqual(digest.digest(), HexFormat.of().parseHex(release.sha256()))) {
            throw new IOException("Update package size or SHA-256 does not match");
        }
    }
}