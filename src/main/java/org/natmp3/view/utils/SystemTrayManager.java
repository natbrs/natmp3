package org.natmp3.view.utils;

import javafx.application.Platform;
import javafx.stage.Stage;
import java.awt.*;
import java.util.Arrays;
import java.util.ResourceBundle;

import org.natmp3.config.LanguageConfig;

/**
 * Manages the system tray icon and its interactions for the NatMP3 application.
 */
public class SystemTrayManager {
    private static TrayIcon trayIcon;
    private static boolean isInitialized = false;

    /**
     * Initializes the system tray icon and its menu for the application.
     * 
     * @param primaryStage - The primary stage of the JavaFX application.
     * @param onExit       - A runnable to execute when the application is exiting.
     * @return true when the tray icon is available.
     */
    public static boolean initTray(Stage primaryStage, Runnable onExit) {
        try {
            if (!SystemTray.isSupported()) {
                System.err.println("[SystemTrayManager] System tray is not supported by this desktop session.");
                return false;
            }
            SystemTray tray = SystemTray.getSystemTray();
            if (isInitialized && Arrays.asList(tray.getTrayIcons()).contains(trayIcon)) {
                return true;
            }
            isInitialized = false;
            Image image = AppIconProvider.loadTrayImage();
            if (image == null) {
                System.err.println("[SystemTrayManager] Cannot load the tray icon.");
                return false;
            }

            ResourceBundle messages = LanguageConfig.getInstance().getResources();
            String openLabel = safeGet(messages, "tray.menu.open", "Open NatMP3");
            String exitLabel = safeGet(messages, "tray.menu.exit", "Exit");

            PopupMenu popup = new PopupMenu();

            MenuItem openItem = new MenuItem(openLabel);
            openItem.addActionListener(e -> Platform.runLater(() -> {
                primaryStage.show();
                primaryStage.toFront();
            }));

            MenuItem exitItem = new MenuItem(exitLabel);
            exitItem.addActionListener(e -> {
                tray.remove(trayIcon);
                onExit.run();
                Platform.exit();
                System.exit(0);
            });

            popup.add(openItem);
            popup.addSeparator();
            popup.add(exitItem);

            TrayIcon icon = new TrayIcon(image, "NatMP3", popup);
            icon.setImageAutoSize(true);
            icon.addActionListener(e -> Platform.runLater(() -> {
                primaryStage.show();
                primaryStage.toFront();
            }));

            tray.add(icon);
            trayIcon = icon;
            isInitialized = true;
            return true;
        } catch (AWTException | UnsupportedOperationException | SecurityException e) {
            System.err.println("[SystemTrayManager] Error initializing system tray: " + e.getMessage());
            return false;
        }
    }

    /**
     * Removes the system tray icon if it has been initialized.
     */
    public static void removeTray() {
        if (isInitialized && SystemTray.isSupported()) {
            try {
                SystemTray.getSystemTray().remove(trayIcon);
            } catch (Exception ignored) {
            }
            isInitialized = false;
        }
    }

    /**
     * Shows a system tray notification with the specified title, message, and error
     * status.
     * 
     * @param title   - The title of the notification.
     * @param message - The message content of the notification.
     * @param error   - Whether the notification represents an error.
     * @return true if the notification was successfully shown, false otherwise.
     */
    public static boolean showNotification(String title, String message, boolean error) {
        if (!isInitialized || trayIcon == null) {
            System.err.println("[SystemTrayManager] Cannot show notification: system tray is unavailable.");
            return false;
        }
        trayIcon.displayMessage(title, message, error ? TrayIcon.MessageType.ERROR : TrayIcon.MessageType.INFO);
        return true;
    }

    /**
     * Safely retrieves a string value from the resource bundle.
     * 
     * @param bundle   - The resource bundle to retrieve the value from.
     * @param key      - The key of the string value to retrieve.
     * @param fallback - The fallback value to return if the key is not found or the
     *                 value is blank.
     * @return The retrieved string value, or the fallback if not found or blank.
     */
    private static String safeGet(ResourceBundle bundle, String key, String fallback) {
        try {
            if (bundle != null && bundle.containsKey(key)) {
                String val = bundle.getString(key);
                if (val != null && !val.isBlank())
                    return val;
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }
}