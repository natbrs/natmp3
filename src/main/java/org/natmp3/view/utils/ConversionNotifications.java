package org.natmp3.view.utils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import javafx.application.Platform;
import javafx.stage.Stage;
import org.natmp3.config.LanguageConfig;
import org.natmp3.config.UserDirs;
import org.natmp3.controller.services.conversion.ConversionResult;
import org.natmp3.controller.services.preferences.NotificationMode;
import org.natmp3.controller.services.preferences.PreferencesService;

/**
 * Utility class for displaying conversion notifications to the user.
 */
public final class ConversionNotifications {
    private final Stage stage;
    private final PreferencesService preferences;
    private final Runnable onExit;

    /**
     * Constructs a ConversionNotifications instance.
     * 
     * @param stage       - Primary stage of the application
     * @param preferences - Preferences service for user settings
     * @param onExit      - Runnable to execute on exit
     */
    public ConversionNotifications(Stage stage, PreferencesService preferences, Runnable onExit) {
        this.stage = stage;
        this.preferences = preferences;
        this.onExit = onExit;
    }

    /**
     * Handles the result of a conversion and displays a notification if
     * appropriate.
     * 
     * @param result - Conversion result to process
     */
    public void onResult(ConversionResult result) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> onResult(result));
            return;
        }
        NotificationMode mode = preferences.getNotificationMode();
        if (!mode.shouldNotify(!stage.isShowing())) {
            return;
        }
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        boolean failed = !result.playlist() && (result.failed() > 0 || result.cancelled() > 0);
        String title = messages.getString(titleKey(result));
        String name = result.name() == null ? "" : result.name();
        String text = result.playlist()
                ? MessageFormat.format(messages.getString("notification.playlist"), name,
                        result.completed(), result.failed(), result.cancelled())
                : name;
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (UserDirs.isMac()) {
            runNotification(List.of("osascript", "-e",
                    "on run argv\n display notification (item 2 of argv) with title (item 1 of argv)\nend run",
                    title, text));
        } else if (os.contains("win")) {
            if (SystemTrayManager.initTray(stage, onExit)) {
                SystemTrayManager.showNotification(title, text, failed);
            }
        } else if (os.contains("linux")) {
            runNotification(List.of("notify-send", "--app-name=NatMP3", "--", title, text));
        } else {
            System.err.println("[ConversionNotifications] Unsupported operating system: " + os);
        }
    }

    /**
     * Determines the appropriate title key for a conversion result.
     * 
     * @param result - Conversion result to evaluate
     * @return The resource key for the notification title
     */
    static String titleKey(ConversionResult result) {
        if (result.playlist())
            return "notification.playlist.completed";
        if (result.cancelled() > 0)
            return "notification.cancelled";
        return result.failed() > 0 ? "notification.failed" : "notification.completed";
    }

    /**
     * Executes a system notification command in a separate thread.
     * 
     * @param command - List of command arguments to run the notification
     */
    private void runNotification(List<String> command) {
        Thread thread = new Thread(() -> {
            try {
                Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
                String output = new String(process.getInputStream().readAllBytes(),
                        StandardCharsets.UTF_8);
                int exitCode = process.waitFor();
                if (exitCode != 0) {
                    System.err.println("[ConversionNotifications] Notification failed (" + exitCode + "): " + output);
                }
            } catch (IOException e) {
                System.err.println("[ConversionNotifications] Cannot send notification: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.err.println("[ConversionNotifications] Notification interrupted.");
            }
        }, "conversion-notification");
        thread.setDaemon(true);
        thread.start();
    }
}
