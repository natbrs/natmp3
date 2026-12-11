package org.natmp3.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/**
 * Tests for the MacBinaryPreparation utility class.
 */
public class MacBinPrepTest {

    /**
     * Verifies that the MacBinaryPreparation utility correctly removes the quarantine
     * attribute and signs the binary only when requested.
     * 
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void removesQuarantineAndSignsOnlyWhenRequested() throws Exception {
        Path binary = Path.of("binary.tmp");
        List<List<String>> commands = new ArrayList<>();
        MacBinPrep.CommandRunner runner = command -> {
            commands.add(List.of(command));
            return new MacBinPrep.ProcessResult(0, "");
        };
        MacBinPrep.prepare(binary, false, "binary", runner);
        assertEquals(List.of(List.of("xattr", "-d", "com.apple.quarantine", binary.toString())), commands);

        commands.clear();
        MacBinPrep.prepare(binary, true, "binary", runner);
        assertEquals(List.of("codesign", "--force", "-s", "-", binary.toString()), commands.get(1));
    }

    /**
     * Verifies that the MacBinaryPreparation utility reports failures correctly
     * but allows missing quarantine attributes without throwing an exception.
     * 
     * @throws Exception if an error occurs during the test execution
     */
    @Test
    public void ReportFailureAllowingMissingQuarantine() throws Exception {
        Path binary = Path.of("binary.tmp");
        MacBinPrep.prepare(binary, false, "binary",
                command -> new MacBinPrep.ProcessResult(1, "No such xattr"));
        IOException quarantine = assertThrows(IOException.class, () ->
                MacBinPrep.prepare(binary, true, "binary",
                        command -> new MacBinPrep.ProcessResult(1, "permission denied")));
        assertTrue(quarantine.getMessage().contains("permission denied"));
        IOException signing = assertThrows(IOException.class, () ->
                MacBinPrep.prepare(binary, true, "binary", command ->
                        command[0].equals("xattr")
                                ? new MacBinPrep.ProcessResult(0, "")
                                : new MacBinPrep.ProcessResult(1, "signing error")));
        assertTrue(signing.getMessage().contains("signing error"));
    }
}
