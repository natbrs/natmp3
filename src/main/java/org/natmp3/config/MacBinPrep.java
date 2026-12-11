package org.natmp3.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Prepares macOS binaries by removing quarantine attributes and optionally
 * signing them.
 */
final class MacBinPrep {

    /**
     * Private constructor to prevent instantiation.
     */
    private MacBinPrep() { }

    /**
     * Prepares a macOS binary by removing quarantine attributes and optionally
     * signing it.
     *
     * @param binary     - The path to the binary
     * @param sign       - Whether to sign the binary
     * @param binaryName - The name of the binary for error messages
     * @throws IOException if preparation fails
     */
    static void prepare(Path binary, boolean sign, String binaryName) throws IOException {
        prepare(binary, sign, binaryName, MacBinPrep::runCommand);
    }

    /**
     * Prepares a macOS binary by removing quarantine attributes and optionally
     * signing it using a custom command runner.
     *
     * @param binary     - The path to the binary
     * @param sign       - Whether to sign the binary
     * @param binaryName - The name of the binary for error messages
     * @param runner     - The command runner to execute system commands
     * @throws IOException if preparation fails
     */
    static void prepare(Path binary, boolean sign, String binaryName, CommandRunner runner) throws IOException {
        ProcessResult quarantine = runner.run("xattr", "-d", "com.apple.quarantine", binary.toString());
        if (quarantine.exitCode() != 0
                && !quarantine.output().toLowerCase(Locale.ROOT).contains("no such xattr")) {
            throw new IOException("Could not remove macOS quarantine from " + binary + ": " + quarantine.output());
        }
        if (sign) {
            ProcessResult signing = runner.run("codesign", "--force", "-s", "-", binary.toString());
            if (signing.exitCode() != 0) {
                throw new IOException("Ad-hoc signing failed for " + binaryName + ": " + signing.output());
            }
        }
    }

    /**
     * Runs a system command and returns the result.
     *
     * @param command the command and its arguments
     * @return the result of the command execution
     * @throws IOException if the command fails to start or is interrupted
     */
    private static ProcessResult runCommand(String... command) throws IOException {
        Process process;
        try {
            process = new ProcessBuilder(command).redirectErrorStream(true).start();
        } catch (IOException e) {
            throw new IOException("Could not start macOS binary preparation command: " + e.getMessage(), e);
        }
        try {
            String output = new String(process.getInputStream().readAllBytes());
            return new ProcessResult(process.waitFor(), output);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("macOS binary preparation was interrupted", e);
        }
    }

    /**
     * Functional interface for running system commands.
     */
    @FunctionalInterface
    interface CommandRunner {
        ProcessResult run(String... command) throws IOException;
    }

    /**
     * Represents the result of a system command execution.
     *
     * @param exitCode - The exit code of the command
     * @param output   - The combined standard output and error of the command
     */
    record ProcessResult(int exitCode, String output) { }
}
