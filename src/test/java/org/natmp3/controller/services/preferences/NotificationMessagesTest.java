package org.natmp3.controller.services.preferences;

import static org.junit.Assert.assertFalse;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.Test;

/**
 * Tests for the NotificationMessages class, ensuring that all supported languages
 * have the necessary notification messages.
 */
public class NotificationMessagesTest {

    /**
     * Tests that every supported language has the necessary notification messages.
     */
    @Test
    public void allLanguagesHaveNotificationMessages() {
        List<String> keys = List.of("preferences.notifications", "preferences.notifications.disabled",
                "preferences.notifications.always", "preferences.notifications.tray",
                "notification.completed", "notification.failed", "notification.cancelled",
                "notification.playlist.completed", "notification.playlist");
        for (String language : List.of("en", "pt", "es", "fr", "de", "ja", "ru", "zh")) {
            ResourceBundle bundle = ResourceBundle.getBundle("i18n.msg", Locale.forLanguageTag(language));
            for (String key : keys) {
                assertFalse(language + ": " + key, bundle.getString(key).isBlank());
            }
            String summary = MessageFormat.format(bundle.getString("notification.playlist"), "Playlist", 3, 2, 1);
            assertFalse(summary.contains("{"));
        }
    }
}
