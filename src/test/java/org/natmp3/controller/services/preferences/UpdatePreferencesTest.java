package org.natmp3.controller.services.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertFalse;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.prefs.Preferences;

import org.junit.Test;
import org.natmp3.controller.storage.AuthPreferencesRepository;

/**
 * Tests for the UpdatePreferences functionality, ensuring correct default
 * values and persistence of update modes.
 */
public class UpdatePreferencesTest {

    /**
     * Ensures that all update-related messages exist in every supported language.
     * 
     * @throws Exception if any I/O error occurs while loading the message properties
     */
    @Test
    public void updateMessagesExistInEveryLanguage() throws Exception {
        List<String> keys = List.of("preferences.update", "preferences.update.manual",
                "preferences.update.auto", "preferences.update.disabled", "update.available",
                "update.open", "update.ready", "update.ready.body", "update.error", "update.windows.uninstall");
        for (String language : List.of("en", "pt", "es", "fr", "de", "ja", "ru", "zh")) {
            Properties messages = new Properties();
            try (InputStream input = getClass().getResourceAsStream("/i18n/msg_" + language + ".properties")) {
                messages.load(new InputStreamReader(input, StandardCharsets.UTF_8));
            }
            for (String key : keys) {
                assertFalse(language + ": " + key, messages.getProperty(key, "").isBlank());
            }
        }
    }

    /**
     * Tests that the default update mode is MANUAL and that update modes are
     * correctly persisted.
     * 
     * @throws Exception if any preference operation fails
     */
    @Test
    public void defaultsToManualAndPersistsModes() throws Exception {
        Preferences node = Preferences.userRoot().node("natmp3-test-" + UUID.randomUUID());
        try {
            PreferencesService first = new PreferencesService(new AuthPreferencesRepository(), node);
            assertEquals(UpdateMode.MANUAL, first.getUpdateMode());
            for (UpdateMode mode : UpdateMode.values()) {
                first.setUpdateMode(mode);
                assertEquals(mode, first.updateModeProperty().get());
                node.flush();
                PreferencesService reloaded = new PreferencesService(new AuthPreferencesRepository(),
                        Preferences.userRoot().node(node.absolutePath()));
                assertEquals(mode, reloaded.getUpdateMode());
            }
            assertThrows(NullPointerException.class, () -> first.setUpdateMode(null));
            node.put("update_mode", "invalid");
            assertEquals(UpdateMode.MANUAL, first.getUpdateMode());
        } finally {
            node.removeNode();
            Preferences.userRoot().flush();
        }
    }
}
