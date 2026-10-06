package org.natmp3.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;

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
    public static String getExtractedBinaryPath(String binaryName) {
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

            File tempFile = new File(targetDir, actualBinaryName);
            
            // Check existence AND non-zero length to skip unnecessary disk writes
            if (tempFile.exists() && tempFile.length() > 0) {
                tempFile.setExecutable(true, false);
                return tempFile.getAbsolutePath();
            }

            try (InputStream in = BinaryExtractor.class.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    throw new IOException("Internal binary not found in resource: " + resourcePath);
                }
                Files.copy(in, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }

            tempFile.setExecutable(true, false);

            if (os.contains("mac")) {
                try {
                    Runtime.getRuntime().exec(new String[]{"xattr", "-dr", "com.apple.quarantine", tempFile.getAbsolutePath()}).waitFor();
                    
                    if (archFolder.equals("arm64")) {
                        Runtime.getRuntime().exec(new String[]{"codesign", "-s", "-", tempFile.getAbsolutePath()}).waitFor();
                    }
                } catch (Exception e) {
                    System.err.println("macOS post-processing failed for " + actualBinaryName + ": " + e.getMessage());
                }
            }

            return tempFile.getAbsolutePath();

        } catch (IOException e) {
            System.err.println("Error extracting binary " + binaryName + ": " + e.getMessage());
            return null;
        }
    }
}