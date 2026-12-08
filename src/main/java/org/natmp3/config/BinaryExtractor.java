package org.natmp3.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Utility class for extracting binaries from the JAR.
 */
public class BinaryExtractor {

    private static final List<String> REQUIRED_BINARIES = Arrays.asList(
            "ffmpeg", "ffprobe", "yt-dlp", "deno");
    private static final Set<String> ALLOWED_BINARIES = Set.copyOf(REQUIRED_BINARIES);
    private static final ConcurrentMap<String, String> RESOURCE_HASHES = new ConcurrentHashMap<>();

    /**
     * Extracts all required binaries from the JAR to a private per-user cache.
     */
    public static void extractAllBinaries() {
        for (String binary : REQUIRED_BINARIES) {
            String path = getExtractedBinaryPath(binary);
            if (path != null) {
                System.out.println("Binary ready: " + binary + " -> " + path);
            } else {
                System.err.println("Failed to extract binary: " + binary);
            }
        }
    }

    /**
     * Extracts a bundled binary and returns its version-specific cache path.
     *
     * @param binaryName - Name of the binary without a platform extension
     * @return Path to the extracted binary or null if extraction fails
     */
    public static synchronized String getExtractedBinaryPath(String binaryName) {
        if (!ALLOWED_BINARIES.contains(binaryName)) {
            System.err.println("Unsupported bundled binary: " + binaryName);
            return null;
        }

        Path staging = null;
        try {
            PlatformTarget target = platformTarget(binaryName);
            String hash = resourceHash(target.resourcePath());
            Path targetDirectory = UserDirs.getBinaryCacheDirectory(target.osFolder(), target.archFolder());
            Path output = targetDirectory.resolve(versionedName(target.actualName(), hash));

            if (Files.isRegularFile(output) && Files.size(output) > 0) {
                return output.toAbsolutePath().toString();
            }

            staging = Files.createTempFile(targetDirectory, binaryName + "-", ".tmp");
            try (InputStream input = BinaryExtractor.class.getResourceAsStream(target.resourcePath())) {
                if (input == null) {
                    throw new IOException("Bundled binary resource is missing: " + target.resourcePath());
                }
                Files.copy(input, staging, StandardCopyOption.REPLACE_EXISTING);
            }
            if (Files.size(staging) == 0) {
                throw new IOException("Bundled binary resource is empty: " + target.resourcePath());
            }
            if (!staging.toFile().setExecutable(true, false) && !UserDirs.isWindows()) {
                throw new IOException("Could not mark extracted binary executable: " + staging);
            }

            if (target.osFolder().equals("macos")) {
                MacBinPrep.prepare(staging, target.archFolder().equals("arm64"), target.actualName());
            }

            try {
                Files.move(staging, output, StandardCopyOption.ATOMIC_MOVE);
            } catch (FileAlreadyExistsException e) {
                if (!Files.isRegularFile(output) || Files.size(output) == 0) {
                    throw new IOException("A concurrent extraction created an unusable binary: " + output, e);
                }
                return output.toAbsolutePath().toString();
            } catch (AtomicMoveNotSupportedException e) {
                throw new IOException("Atomic binary installation is not supported in " + targetDirectory, e);
            }
            staging = null;
            return output.toAbsolutePath().toString();
        } catch (IOException | IllegalStateException e) {
            System.err.println("Error extracting binary " + binaryName + ": " + e.getMessage());
            return null;
        } finally {
            if (staging != null) {
                try {
                    Files.deleteIfExists(staging);
                } catch (IOException e) {
                    System.err.println("Could not remove temporary binary file " + staging + ": " + e.getMessage());
                }
            }
        }
    }

    /**
     * Determines the platform target for the given binary name based on the
     * operating system
     * and architecture.
     *
     * @param binaryName the name of the binary
     * @return the platform target containing OS folder, architecture folder, actual
     *         name, and resource path
     */
    private static PlatformTarget platformTarget(String binaryName) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String architecture = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);

        String osFolder;
        if (UserDirs.isWindows()) {
            osFolder = "win";
        } else if (UserDirs.isMac()) {
            osFolder = "macos";
        } else if (os.contains("linux")) {
            osFolder = "linux";
        } else {
            throw new IllegalStateException("Unsupported operating system: " + os);
        }

        String archFolder;
        if (architecture.contains("aarch64") || architecture.contains("arm64")) {
            archFolder = osFolder.equals("linux") ? "aarch64" : "arm64";
        } else if (architecture.equals("x86_64") || architecture.equals("amd64")
                || architecture.equals("x64")) {
            archFolder = "x86_64";
        } else {
            throw new IllegalStateException("Unsupported architecture: " + architecture);
        }

        String actualName = UserDirs.isWindows() ? binaryName + ".exe" : binaryName;
        String resourcePath = "/bin/" + osFolder + "/" + archFolder + "/" + actualName;
        return new PlatformTarget(osFolder, archFolder, actualName, resourcePath);
    }

    /**
     * Generates a versioned name for the binary by appending the hash before the
     * file extension.
     *
     * @param actualName the actual name of the binary
     * @param hash       the hash to append
     * @return the versioned name of the binary
     */
    private static String versionedName(String actualName, String hash) {
        int extensionIndex = actualName.lastIndexOf('.');
        if (extensionIndex < 0) {
            return actualName + "-" + hash;
        }
        return actualName.substring(0, extensionIndex) + "-" + hash + actualName.substring(extensionIndex);
    }

    /**
     * Computes the SHA-256 hash of the specified resource and caches it for future
     * use.
     *
     * @param resourcePath the path to the resource
     * @return the SHA-256 hash of the resource
     * @throws IOException if an error occurs while reading the resource or
     *                     computing the hash
     */
    private static String resourceHash(String resourcePath) throws IOException {
        String cached = RESOURCE_HASHES.get(resourcePath);
        if (cached != null) {
            return cached;
        }
        try (InputStream input = BinaryExtractor.class.getResourceAsStream(resourcePath)) {
            if (input == null) {
                throw new IOException("Bundled binary resource is missing: " + resourcePath);
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
            }
            String hash = HexFormat.of().formatHex(digest.digest());
            RESOURCE_HASHES.put(resourcePath, hash);
            return hash;
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is unavailable", e);
        }
    }

    /**
     * Represents a platform target with its OS folder, architecture folder, actual
     * name, and resource path.
     *
     * @param osFolder     - The OS folder name
     * @param archFolder   - The architecture folder name
     * @param actualName   - The actual name of the platform target
     * @param resourcePath - The resource path of the platform target
     */
    private record PlatformTarget(String osFolder, String archFolder, String actualName, String resourcePath) { }
}