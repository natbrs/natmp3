package org.natmp3.config;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Utility class for extracting binaries from the JAR.
 */
public class BinaryExtractor {

    /**
     * Extracts a binary from the JAR and returns its path.
     *
     * @param binaryName - Name of the binary
     * @return Path to the extracted binary or null if extraction fails
     */
    public static String getExtractedBinaryPath(String binaryName) {
        try {
            // Detect OS and Architecture
            String os = System.getProperty("os.name").toLowerCase();
            String arch = System.getProperty("os.arch").toLowerCase();
            String osFolder = "linux/x86_64";

            if (os.contains("linux")) {
                if (arch.contains("aarch64") || arch.contains("arm64")) {
                    osFolder = "linux/aarch64";
                } else {
                    osFolder = "linux/x86_64";
                }
            } else if (os.contains("mac")) {
                if (arch.contains("aarch64") || arch.contains("arm64")) {
                    osFolder = "macos/arm64";
                } else {
                    osFolder = "macos/x86_64";
                }
            }

            // Path to the binary inside the JAR
            String resourcePath = "/bin/" + osFolder + "/" + binaryName;

            // Define the temporary file path in the system's temp directory
            File tempFile = new File(System.getProperty("java.io.tmpdir"), binaryName);
            
            // If the file has already been extracted and is ready, just return the path
            if (tempFile.exists() && tempFile.canExecute()) {
                return tempFile.getAbsolutePath();
            }

            // Read the executable from inside the NatMP3 JAR
            try (InputStream in = BinaryExtractor.class.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    throw new IOException("Internal binary not found in resource: " + resourcePath);
                }
                // Copy the raw data stream to the actual file in /tmp
                Files.copy(in, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }

            // Set executable permission (chmod +x) -- IMPORTANT FOR LINUX!!
            tempFile.setExecutable(true);

            // Remove from quarantine and sign if ARM -- IMPORTANT FOR MACOS!!
            if (os.contains("mac")) {
                // Remove from Apple Gatekeeper Quarantine
                Runtime.getRuntime().exec(new String[]{"xattr", "-dr", "com.apple.quarantine", tempFile.getAbsolutePath()}).waitFor();
                
                // Ad-hoc sign if running on Apple Silicon ARM
                if (arch.contains("aarch64") || arch.contains("arm64")) {
                    Runtime.getRuntime().exec(new String[]{"codesign", "-s", "-", tempFile.getAbsolutePath()}).waitFor();
                }
            }

            return tempFile.getAbsolutePath();

        } catch (IOException | InterruptedException e) {
            System.err.println("Error extracting binary " + binaryName + ": " + e.getMessage());
            return null;
        }
    }
}