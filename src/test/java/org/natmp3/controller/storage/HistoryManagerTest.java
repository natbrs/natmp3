package org.natmp3.controller.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javafx.collections.FXCollections;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.natmp3.controller.models.ConversionEntry;

/**
 * Unit tests for the HistoryManager class.
 */
public class HistoryManagerTest {

    /**
     * Rule for creating a temporary folder for test files.
     */
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    /**
     * Tests that the default HistoryManager writes the conversion history under the
     * user home directory.
     * 
     * @throws Exception if an I/O error occurs during the test
     */
    @Test
    public void defaultManagerWritesUnderUserHome() throws Exception {
        new HistoryManager();
        String oldHome = System.getProperty("user.home");
        try {
            System.setProperty("user.home", temporaryFolder.getRoot().getAbsolutePath());
            HistoryManager manager = new HistoryManager();
            manager.saveConversionHistory(FXCollections.observableArrayList());
            assertTrue(Files.isRegularFile(
                    temporaryFolder.getRoot().toPath().resolve(".natmp3").resolve("conversion_history.json")));
        } finally {
            System.setProperty("user.home", oldHome);
        }
    }

    /**
     * Tests that the HistoryManager loads the legacy history and saves it to the
     * new location without altering the legacy file.
     */
    @Test
    public void migratesLegacyWithoutModifyingIt() throws Exception {
        Path root = temporaryFolder.getRoot().toPath();
        Path legacy = root.resolve("conversion_history.json");
        Path current = root.resolve(".natmp3").resolve("conversion_history.json");
        String oldContent = """
                [{"youtubeUrl":"https://example.com/1","isCompleted":true,"comment":"Custom comment",
                  "filePath":"song.MP3"},
                 {"youtubeUrl":"https://example.com/2","isCompleted":true},
                 {"youtubeUrl":"https://example.com/3","isCompleted":true,"comment":""}]
                """;
        Files.writeString(legacy, oldContent);
        HistoryManager manager = new HistoryManager(current, legacy);

        List<ConversionEntry> loaded = manager.loadConversionHistory();
        assertEquals("Custom comment", loaded.get(0).getComment());
        assertEquals("mp3", loaded.get(0).getFormat());
        assertEquals("https://example.com/2", loaded.get(1).getComment());
        assertEquals("", loaded.get(2).getComment());
        assertFalse(Files.exists(current));

        manager.saveConversionHistory(FXCollections.observableArrayList(loaded));
        assertTrue(Files.isRegularFile(current));
        assertEquals(oldContent, Files.readString(legacy));
        assertEquals("Custom comment", manager.loadConversionHistory().get(0).getComment());
        manager.saveConversionHistory(FXCollections.observableArrayList());
        assertTrue(manager.loadConversionHistory().isEmpty());
    }

    /**
     * Tests that a malformed current history file does not fall back to the legacy
     * history.
     * 
     * @throws Exception if an I/O error occurs during the test
     */
    @Test
    public void ignoresLegacyWhenCurrentHistoryMalformed() throws Exception {
        Path root = temporaryFolder.getRoot().toPath();
        Path current = root.resolve("current.json");
        Path legacy = root.resolve("legacy.json");
        Files.writeString(current, "not json");
        Files.writeString(legacy, "[{\"youtubeUrl\":\"legacy\",\"isCompleted\":true}]");
        HistoryManager manager = new HistoryManager(current, legacy);
        assertThrows(IllegalStateException.class, manager::loadConversionHistory);
        assertEquals("not json", Files.readString(current));
    }
}
