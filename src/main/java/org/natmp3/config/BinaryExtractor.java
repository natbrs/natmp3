package org.natmp3.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Utility class for extracting binaries from the JAR.
 */
public class BinaryExtractor {

    /**
     * List of required binaries for the application.
     */
    private static final List<String> REQUIRED_BINARIES = Arrays.asList(
        "ffmpeg",
        "ffprobe",
        "yt-dlp",
        "deno"
    );

    private static final Map<String, String> RESOURCE_HASHES = new ConcurrentHashMap<>();

    /**
     * Extracts all required binaries from the JAR to the system's temporary directory.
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
     * Extracts a binary from the JAR and returns its path.
     *
     * @param binaryName - Name of the binary
     * @return Path to the extracted binary or null if extraction fails
     */
    public static synchronized String getExtractedBinaryPath(String binaryName) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            String arch = System.getProperty("os.arch").toLowerCase();
            
            String osFolder;
            String archFolder;
            boolean isWindows = os.contains("win");

            if (isWindows) {
                osFolder = "win"; 
            } else if (os.contains("mac")) {
                osFolder = "macos";
            } else {
                osFolder = "linux";
            }

            if (arch.contains("aarch64") || arch.contains("arm64")) {
                archFolder = osFolder.equals("linux") ? "aarch64" : "arm64";
            } else {
                archFolder = "x86_64";
            }

            String actualBinaryName = binaryName;
            if (isWindows && !binaryName.toLowerCase().endsWith(".exe")) {
                actualBinaryName += ".exe";
            }

            String resourcePath = "/bin/" + osFolder + "/" + archFolder + "/" + actualBinaryName;
            String subDirName = "natmp3_" + osFolder + "_" + archFolder;
            File targetDir = new File(System.getProperty("java.io.tmpdir"), subDirName);
            
            if (!targetDir.exists()) {
                targetDir.mkdirs();
            }

            boolean versionedMacYtDlp = osFolder.equals("macos") && binaryName.equals("yt-dlp");
            String extractedName = versionedMacYtDlp
                    ? actualBinaryName + "-" + resourceHash(resourcePath)
                    : actualBinaryName;
            File tempFile = new File(targetDir, extractedName);
            
            // Check existence AND non-zero length to skip unnecessary disk writes
            if (tempFile.exists() && tempFile.length() > 0) {
                tempFile.setExecutable(true, false);
                return tempFile.getAbsolutePath();
            }

            Path staging = versionedMacYtDlp
                    ? Files.createTempFile(targetDir.toPath(), "yt-dlp-", ".tmp")
                    : tempFile.toPath();
            try (InputStream in = BinaryExtractor.class.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    throw new IOException("Internal binary not found in resource: " + resourcePath);
                }
                Files.copy(in, staging, StandardCopyOption.REPLACE_EXISTING);

                staging.toFile().setExecutable(true, false);

                if (os.contains("mac")) {
                    try {
                        Runtime.getRuntime().exec(new String[]{"xattr", "-dr", "com.apple.quarantine", staging.toString()}).waitFor();

                        if (archFolder.equals("arm64")) {
                            Runtime.getRuntime().exec(new String[]{"codesign", "-s", "-", staging.toString()}).waitFor();
                        }
                    } catch (Exception e) {
                        System.err.println("macOS post-processing failed for " + actualBinaryName + ": " + e.getMessage());
                    }
                }

                if (versionedMacYtDlp) {
                    try {
                        Files.move(staging, tempFile.toPath(), StandardCopyOption.ATOMIC_MOVE,
                                StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException e) {
                        Files.move(staging, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            } finally {
                if (versionedMacYtDlp) {
                    Files.deleteIfExists(staging);
                }
            }
            return tempFile.getAbsolutePath();

        } catch (IOException e) {
            System.err.println("Error extracting binary " + binaryName + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * Computes the SHA-256 hash of the specified resource.
     * 
     * @param resourcePath - The path to the resource for which the hash is to be computed
     * @return the SHA-256 hash of the resource as a hexadecimal string
     * @throws IOException if the resource cannot be read or if SHA-256 is unavailable
     */
    private static String resourceHash(String resourcePath) throws IOException {
        String cached = RESOURCE_HASHES.get(resourcePath);
        if (cached != null) {
            return cached;
        }
        try (InputStream in = BinaryExtractor.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                throw new IOException("Internal binary not found in resource: " + resourcePath);
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                digest.update(buffer, 0, count);
            }
            String hash = HexFormat.of().formatHex(digest.digest());
            RESOURCE_HASHES.put(resourcePath, hash);
            return hash;
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("SHA-256 is unavailable", e);
        }
    }
}