package org.natmp3.controller.services.preferences;

import static org.junit.Assert.*;

import java.util.UUID;
import java.util.prefs.Preferences;
import org.junit.Test;
import org.natmp3.controller.storage.AuthPreferencesRepository;

/**
 * Tests for the NotificationPreferences class, ensuring correct behavior of
 * notification mode persistence and tray state handling.
 */
public class NotificationPreferencesTest {

    /**
     * Tests that notification mode preferences persist correctly and default to
     * DISABLED.
     * 
     * @throws Exception if an error occurs while accessing the preferences node.
     */
    @Test
    public void preferencesPersistAndDefaultToDisabled() throws Exception {
        Preferences node = Preferences.userRoot().node("natmp3-test-" + UUID.randomUUID());
        try {
            PreferencesService first = new PreferencesService(new AuthPreferencesRepository(), node);
            assertEquals(NotificationMode.DISABLED, first.getNotificationMode());
            first.setNotificationMode(NotificationMode.TRAY_ONLY);
            node.flush();
            PreferencesService restarted = new PreferencesService(new AuthPreferencesRepository(),
                    Preferences.userRoot().node(node.absolutePath()));
            assertEquals(NotificationMode.TRAY_ONLY, restarted.getNotificationMode());
            restarted.setNotificationMode(NotificationMode.ALWAYS);
            assertEquals(NotificationMode.ALWAYS, first.getNotificationMode());
        } finally {
            node.removeNode();
            Preferences.userRoot().flush();
        }
    }

    /**
     * Tests that the notification modes respect the tray state correctly.
     */
    @Test
    public void modesRespectTrayState() {
        assertFalse(NotificationMode.DISABLED.shouldNotify(false));
        assertFalse(NotificationMode.DISABLED.shouldNotify(true));
        assertTrue(NotificationMode.ALWAYS.shouldNotify(false));
        assertTrue(NotificationMode.ALWAYS.shouldNotify(true));
        assertFalse(NotificationMode.TRAY_ONLY.shouldNotify(false));
        assertTrue(NotificationMode.TRAY_ONLY.shouldNotify(true));
    }
}
