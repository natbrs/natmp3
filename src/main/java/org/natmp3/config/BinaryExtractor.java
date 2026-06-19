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
            // Path to the binary inside the JAR
            String resourcePath = "/bin/linux/" + binaryName;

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

            // IMPORTANT FOR LINUX: Set executable permission (chmod +x)
            tempFile.setExecutable(true);

            return tempFile.getAbsolutePath();

        } catch (IOException e) {
            System.err.println("Error extracting binary " + binaryName + ": " + e.getMessage());
            return null;
        }
    }
}