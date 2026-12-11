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
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.function.DoubleConsumer;
import java.util.function.Function;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.natmp3.config.UserDirs;

/**
 * Provides functionality to check for and validate updates for the application.
 */
public final class UpdateService {

    private static final URI MANIFEST = URI.create(
            "https://github.com/natbrs/natmp3/releases/latest/download/latest.json");
    private static final String RELEASES_API = "https://api.github.com/repos/natbrs/natmp3/releases?per_page=100&page=";
    private static final Pattern SEMVER = Pattern.compile(
            "(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)"
                    + "(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?"
                    + "(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?");
    private static final long MAX_PACKAGE_SIZE = 2L * 1024 * 1024 * 1024;
    private static final int MAX_MANIFEST_SIZE = 64 * 1024;
    private static final int MAX_RELEASE_PAGE_SIZE = 16 * 1024 * 1024;
    private final HttpClient client;
    private final URI stableManifest;
    private final Function<Integer, URI> releasePage;
    private final Function<String, URI> releaseManifest;

    public UpdateService() {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL).build(), MANIFEST,
                page -> URI.create(RELEASES_API + page),
                version -> URI.create("https://github.com/natbrs/natmp3/releases/download/v"
                        + version + "/latest.json"));
    }

    /**
     * Constructs an UpdateService with the specified parameters.
     * 
     * @param client          - The HTTP client to use for making requests
     * @param stableManifest  - The URI of the stable manifest
     * @param releasePage     - A function that returns the URI of a release page
     *                        given its page number
     * @param releaseManifest - A function that returns the URI of a release
     *                        manifest given its version
     */
    UpdateService(HttpClient client, URI stableManifest, Function<Integer, URI> releasePage,
            Function<String, URI> releaseManifest) {
        this.client = client;
        this.stableManifest = stableManifest;
        this.releasePage = releasePage;
        this.releaseManifest = releaseManifest;
    }

    /**
     * Represents a release of the application.
     *
     * @param version   the version of the release
     * @param url       the URL to download the release
     * @param size      the size of the release in bytes
     * @param sha256    the SHA-256 hash of the release
     * @param extension the file extension of the release
     */
    public record Release(String version, URI url, long size, String sha256, String extension) {
    }

    /**
     * Checks for updates for the application.
     *
     * @return an Optional containing the release if an update is available, or an
     *         empty Optional if no update is available
     * @throws IOException          if an I/O error occurs
     * @throws InterruptedException if the operation is interrupted
     */
    public Optional<Release> check() throws IOException, InterruptedException {
        return check(UpdateService.class.getPackage().getImplementationVersion());
    }

    /**
     * Determines if the given release requires a Windows uninstallation before
     * updating.
     *
     * @param release - The release to check
     * 
     * @return true if a Windows uninstallation is required, false otherwise
     * @throws IOException if an I/O error occurs while checking the installer
     *                     version
     */
    public boolean requiresWindowsUninstall(Release release) throws IOException {
        return UserDirs.isWindows() && sameInstallerVersion(
                UpdateService.class.getPackage().getImplementationVersion(), release.version());
    }

    /**
     * Compares the installer versions of the current and next releases.
     *
     * @param currentVersion - The current version of the application
     * @param nextVersion    - The next version of the application
     * 
     * @return true if the installer versions are the same, false otherwise
     * @throws IOException if an I/O error occurs while parsing the versions
     */
    static boolean sameInstallerVersion(String currentVersion, String nextVersion) throws IOException {
        Matcher current = parseVersion(currentVersion);
        Matcher next = parseVersion(nextVersion);
        return (current.group(4) != null || next.group(4) != null)
                && current.group(1).equals(next.group(1))
                && current.group(2).equals(next.group(2))
                && current.group(3).equals(next.group(3));
    }

    /**
     * Checks for an available update for the given current version.
     *
     * @param currentVersion - The current version of the application
     * @return an Optional containing the release if an update is available, or an
     *         empty Optional if no update is available
     * 
     * @throws IOException          if an I/O error occurs while checking for
     *                              updates
     * @throws InterruptedException if the update check is interrupted
     */
    Optional<Release> check(String currentVersion) throws IOException, InterruptedException {
        if (currentVersion == null) {
            throw new IOException("Application version is unavailable; update checks require a release build");
        }
        Matcher current = parseVersion(currentVersion);
        String platform = currentPlatform();
        String selectedVersion = null;
        URI manifest = stableManifest;
        if (current.group(4) != null) {
            selectedVersion = latestReleaseAfter(currentVersion);
            if (selectedVersion == null)
                return Optional.empty();
            manifest = releaseManifest.apply(selectedVersion);
        }
        String extension = platform.startsWith("linux-")
                ? linuxPackageFormat(Path.of("/etc/os-release"), Path.of("/usr/lib/os-release"))
                : platform.startsWith("windows-") ? "msi" : "dmg";
        Release release = parseManifest(readText(manifest, MAX_MANIFEST_SIZE), platform, extension);
        if (selectedVersion != null && !selectedVersion.equals(release.version())) {
            throw new IOException("Release manifest version does not match its tag");
        }
        if (selectedVersion == null && parseVersion(release.version()).group(4) != null) {
            throw new IOException("The stable update channel returned a prerelease");
        }
        return compareVersions(release.version(), currentVersion) > 0 ? Optional.of(release) : Optional.empty();
    }

    /**
     * Retrieves the latest release version after the specified current version.
     *
     * @param currentVersion - The current version of the application
     * 
     * @return the latest release version after the current version, or null if no
     *         newer release is found
     * @throws IOException          if an I/O error occurs while checking for
     *                              releases
     * @throws InterruptedException if the release check is interrupted
     */
    private String latestReleaseAfter(String currentVersion) throws IOException, InterruptedException {
        String latest = currentVersion;
        for (int page = 1; page <= 100; page++) {
            JSONArray releases;
            try {
                releases = new JSONArray(readText(releasePage.apply(page), MAX_RELEASE_PAGE_SIZE));
                for (int i = 0; i < releases.length(); i++) {
                    JSONObject entry = releases.getJSONObject(i);
                    if (entry.getBoolean("draft"))
                        continue;
                    String tag = entry.getString("tag_name");
                    if (!tag.startsWith("v"))
                        continue;
                    String version = tag.substring(1);
                    Matcher match;
                    try {
                        match = parseVersion(version);
                    } catch (IOException invalidTag) {
                        continue;
                    }
                    if (entry.getBoolean("prerelease") != (match.group(4) != null))
                        continue;
                    if (compareVersions(version, latest) > 0)
                        latest = version;
                }
            } catch (JSONException e) {
                throw new IOException("Invalid GitHub releases response", e);
            }
            if (releases.length() < 100) {
                return compareVersions(latest, currentVersion) > 0 ? latest : null;
            }
        }
        throw new IOException("Too many release pages to check for updates");
    }

    /**
     * Reads the text content from the specified URI, up to the specified maximum
     * size.
     *
     * @param uri         the URI to read from
     * @param maximumSize the maximum number of bytes to read
     * @return the text content read from the URI
     * @throws IOException          if an I/O error occurs while reading the content
     * @throws InterruptedException if the read operation is interrupted
     */
    private String readText(URI uri, int maximumSize) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
                .header("User-Agent", "NatMP3-Updater").GET().build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw new IOException("Update request returned HTTP " + response.statusCode());
            }
            byte[] data = body.readNBytes(maximumSize + 1);
            if (data.length > maximumSize) {
                throw new IOException("Update response is too large");
            }
            return new String(data, StandardCharsets.UTF_8);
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
        String extension = platform.startsWith("linux-") ? "deb"
                : platform.startsWith("windows-") ? "msi" : "dmg";
        return parseManifest(json, platform, extension);
    }

    /**
     * Parses the update manifest JSON and extracts the release information for the
     * specified platform and extension.
     *
     * @param json      - The update manifest JSON
     * @param platform  - The platform to extract the release information for
     * @param extension - The expected extension of the release asset
     * @return the release information
     * @throws IOException if the manifest is invalid or cannot be parsed
     */
    static Release parseManifest(String json, String platform, String extension) throws IOException {
        try {
            JSONObject root = new JSONObject(json);
            String version = root.getString("version");
            String key = platform.startsWith("linux-") && !extension.equals("deb")
                    ? platform + "-" + extension
                    : platform;
            JSONObject asset = root.getJSONObject("assets").getJSONObject(key);
            Object size = asset.get("size");
            if (!(size instanceof Integer) && !(size instanceof Long)) {
                throw new IOException("Invalid update asset size");
            }
            return validateAsset(version, platform, extension, URI.create(asset.getString("url")),
                    ((Number) size).longValue(), asset.getString("sha256"));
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
    private static Release validateAsset(String version, String platform, String extension, URI url, long size,
            String hash)
            throws IOException {
        compareVersions(version, version);
        if (extension == null || url == null || hash == null)
            throw new IOException("Invalid update asset metadata");
        boolean supported = switch (platform) {
            case "windows-x64" -> extension.equals("msi");
            case "linux-x64", "linux-arm64" -> Set.of("deb", "rpm", "tar.gz").contains(extension);
            case "macos-x64", "macos-arm64" -> extension.equals("dmg");
            default -> throw new IOException("Updates are not available for " + platform);
        };
        if (!supported)
            throw new IOException("Unsupported update package format for " + platform);
        String name = "NatMP3-" + version.replace('+', '_') + "-" + platform + "." + extension;
        URI expected = URI.create("https://github.com/natbrs/natmp3/releases/download/v" + version + "/" + name);
        if (!expected.equals(url) || size <= 0 || size > MAX_PACKAGE_SIZE || !hash.matches("[0-9a-f]{64}")) {
            throw new IOException("Invalid update asset metadata");
        }
        return new Release(version, url, size, hash, extension);
    }

    /**
     * Compares two semantic versions, including prerelease precedence.
     * 
     * @param a - The first version string
     * @param b - The second version string
     * @return a negative integer, zero, or a positive integer as the first version
     *         is less than, equal to, or greater than the second version
     * @throws IOException if either version string is invalid
     */
    static int compareVersions(String a, String b) throws IOException {
        Matcher left = parseVersion(a);
        Matcher right = parseVersion(b);
        for (int i = 1; i <= 3; i++) {
            int result = new BigInteger(left.group(i)).compareTo(new BigInteger(right.group(i)));
            if (result != 0) {
                return result;
            }
        }
        String preA = left.group(4);
        String preB = right.group(4);
        if (preA == null || preB == null)
            return preA == null ? (preB == null ? 0 : 1) : -1;
        String[] identifiersA = preA.split("\\.");
        String[] identifiersB = preB.split("\\.");
        for (int i = 0; i < Math.min(identifiersA.length, identifiersB.length); i++) {
            String x = identifiersA[i], y = identifiersB[i];
            boolean numericX = x.matches("[0-9]+"), numericY = y.matches("[0-9]+");
            int result = numericX && numericY ? new BigInteger(x).compareTo(new BigInteger(y))
                    : numericX != numericY ? (numericX ? -1 : 1) : x.compareTo(y);
            if (result != 0)
                return result;
        }
        return Integer.compare(identifiersA.length, identifiersB.length);
    }

    private static Matcher parseVersion(String version) throws IOException {
        if (version == null)
            throw new IOException("Invalid semantic version");
        Matcher matcher = SEMVER.matcher(version);
        if (!matcher.matches())
            throw new IOException("Invalid semantic version: " + version);
        String prerelease = matcher.group(4);
        if (prerelease != null) {
            for (String part : prerelease.split("\\.")) {
                if (part.length() > 1 && part.charAt(0) == '0' && part.matches("[0-9]+")) {
                    throw new IOException("Invalid semantic version: " + version);
                }
            }
        }
        return matcher;
    }

    /**
     * Determines the current platform string based on the operating system and
     * architecture.
     * 
     * @return the platform string (e.g., "windows-x64", "macos-x64", "macos-arm64",
     *         "linux-x64", "linux-arm64")
     * @throws IOException if the platform is not supported
     */
    private static String currentPlatform() throws IOException {
        return currentPlatform(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
    }

    static String currentPlatform(String osName, String architecture) throws IOException {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = architecture.toLowerCase(Locale.ROOT);
        boolean x64 = arch.equals("amd64") || arch.equals("x86_64");
        boolean arm64 = arch.equals("aarch64") || arch.equals("arm64");
        if (os.startsWith("windows") && x64)
            return "windows-x64";
        if ((os.contains("mac") || os.contains("darwin")) && x64)
            return "macos-x64";
        if ((os.contains("mac") || os.contains("darwin")) && arm64)
            return "macos-arm64";
        if (os.startsWith("linux") && (x64 || arm64))
            return arm64 ? "linux-arm64" : "linux-x64";
        throw new IOException("No update package for this operating system and architecture");
    }

    static String linuxPackageFormat(Path etcRelease, Path usrRelease) throws IOException {
        for (Path path : new Path[] { etcRelease, usrRelease }) {
            try {
                return linuxPackageFormat(Files.readString(path, StandardCharsets.UTF_8));
            } catch (NoSuchFileException e) {
                // Try the fallback location defined by os-release.
            }
        }
        return "tar.gz";
    }

    static String linuxPackageFormat(String osRelease) {
        String id = "";
        String idLike = "";
        for (String line : osRelease.split("\\R")) {
            int equals = line.indexOf('=');
            if (equals < 0)
                continue;
            String key = line.substring(0, equals).trim();
            if (!key.equals("ID") && !key.equals("ID_LIKE"))
                continue;
            String value = line.substring(equals + 1).trim().toLowerCase(Locale.ROOT);
            if (value.length() >= 2 && ((value.startsWith("\"") && value.endsWith("\""))
                    || (value.startsWith("'") && value.endsWith("'")))) {
                value = value.substring(1, value.length() - 1);
            }
            if (key.equals("ID"))
                id = value;
            else
                idLike = value;
        }
        String format = linuxFormatForId(id);
        if (format != null)
            return format;
        for (String related : idLike.split("\\s+")) {
            format = linuxFormatForId(related);
            if (format != null)
                return format;
        }
        return "tar.gz";
    }

    private static String linuxFormatForId(String id) {
        if (Set.of("debian", "ubuntu", "linuxmint", "pop", "elementary").contains(id))
            return "deb";
        if (Set.of("fedora", "rhel", "centos", "rocky", "almalinux", "ol", "suse", "sles", "sled",
                "opensuse", "opensuse-leap", "opensuse-tumbleweed", "opensuse-microos").contains(id))
            return "rpm";
        return null;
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
        Release validated = validateAsset(release.version(), platform, release.extension(), release.url(),
                release.size(), release.sha256());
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