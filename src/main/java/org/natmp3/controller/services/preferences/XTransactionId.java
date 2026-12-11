package org.natmp3.controller.services.preferences;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

import org.natmp3.controller.services.validation.ToolPathService;

/**
 * Utility class for generating X transaction IDs used in Twitter API requests.
 */
final class XTransactionId {

    private static final String RESOURCE = "/x-transaction/generate.mjs";

    /**
     * Private constructor to prevent instantiation.
     */
    private XTransactionId() {
    }

    /**
     * Generates a new X transaction ID by executing the Deno script.
     * 
     * @return The generated X transaction ID, or null if generation failed
     */
    static String generate() {
        Path script = null;
        Path output = null;
        Process process = null;
        try {
            script = Files.createTempFile("natmp3-x-transaction-", ".mjs");
            try (InputStream source = XTransactionId.class.getResourceAsStream(RESOURCE)) {
                if (source == null)
                    throw new IOException("Missing X transaction generator resource");
                Files.copy(source, script, StandardCopyOption.REPLACE_EXISTING);
            }
            output = Files.createTempFile("natmp3-x-transaction-output-", ".txt");
            String deno = new ToolPathService().getDenoPath();
            if (deno == null)
                throw new IOException("Deno executable is unavailable");
            ProcessBuilder builder = new ProcessBuilder(deno, "run",
                    "--no-config", "--no-lock", "--cached-only", "--no-prompt",
                    "--allow-net=x.com,abs.twimg.com", script.toString());
            builder.redirectErrorStream(true);
            builder.redirectOutput(output.toFile());
            process = builder.start();
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                System.err.println("[LiveSessionChecker] X transaction generation timed out.");
                return null;
            }
            if (process.exitValue() != 0 || Files.size(output) > 1024) {
                System.err.println("[LiveSessionChecker] X transaction generation failed (exit "
                        + process.exitValue() + ").");
                return null;
            }
            String id = Files.readString(output, StandardCharsets.UTF_8).trim();
            if (!id.matches("[A-Za-z0-9+/]{20,256}")) {
                System.err.println("[LiveSessionChecker] X transaction generator returned invalid output.");
                return null;
            }
            return id;
        } catch (IOException e) {
            System.err.println("[LiveSessionChecker] X transaction generation failed: " + e.getMessage());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("[LiveSessionChecker] X transaction generation interrupted.");
            return null;
        } finally {
            if (process != null && process.isAlive())
                process.destroyForcibly();
            deleteTemporaryFile(script);
            deleteTemporaryFile(output);
        }
    }

    /**
     * Deletes the specified temporary file if it exists.
     * 
     * @param file - The path to the temporary file to delete
     */
    private static void deleteTemporaryFile(Path file) {
        if (file == null)
            return;
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            System.err.println("[LiveSessionChecker] Could not delete temporary X generator file: " + e.getMessage());
        }
    }
}
