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
            
            String osFolder;
            String archFolder;
            boolean isWindows = os.contains("win");

            if(isWindows){
                osFolder = "win"; 
            } else if (os.contains("mac")) {
                osFolder = "macos";
            } else {
                osFolder = "linux";
            }
            // Determine architecture folder 
            if(arch.contains("aarch64") || arch.contains("arm64")){
                archFolder = osFolder.equals("linux") ? "aarch64" : "arm64";
            } else {
                archFolder = "x86_64";
            }

            String actualBinaryName = binaryName;
            if(isWindows && !binaryName.toLowerCase().endsWith(".exe")) {
                actualBinaryName += ".exe";
            }
            // Path to the binary inside the JAR
            String resourcePath = "/bin/" + osFolder + "/" + archFolder + "/" + actualBinaryName;

            // Create subdirectory in the system's temp folder for this OS/Arch combination
            String subDirName = "natmp3_" + osFolder + "_" + archFolder;
            File targetDir = new File(System.getProperty("java.io.tmpdir"), subDirName);
            
            if (!targetDir.exists()) {
                targetDir.mkdirs();
            }

            // Create the target file path for the extracted binary
            File tempFile = new File(targetDir, actualBinaryName);
            
            // If the file has already been extracted and is ready, just return the path
            if (tempFile.exists() && tempFile.canExecute()) {
                return tempFile.getAbsolutePath();
            }

            // Read the executable from inside the NatMP3 JAR
            try (InputStream in = BinaryExtractor.class.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    throw new IOException("Internal binary not found in resource: " + resourcePath);
                }
                // Copy the raw data stream to the actual file in tmp
                Files.copy(in, tempFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }

            // Set executable permission (chmod +x) -- IMPORTANT FOR LINUX/MACOS!!
            tempFile.setExecutable(true);

            // Remove from quarantine and sign if ARM -- IMPORTANT FOR MACOS!!
            if (os.contains("mac")) {
                Runtime.getRuntime().exec(new String[]{"xattr", "-dr", "com.apple.quarantine", tempFile.getAbsolutePath()}).waitFor();
                
                // Ad-hoc sign if running on Apple Silicon ARM
                if (archFolder.equals("arm64")) {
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