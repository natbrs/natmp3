package org.natmp3.view.utils;

import javafx.application.Platform;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.InputStream;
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
     */
    public static void initTray(Stage primaryStage, Runnable onExit) {
        if (isInitialized || !SystemTray.isSupported()) {
            return;
        }

        Platform.setImplicitExit(false);
        SystemTray tray = SystemTray.getSystemTray();

        try {
            InputStream imageStream = SystemTrayManager.class.getResourceAsStream("/images/tray-icon.png");
            Image image;
            if (imageStream != null) {
                image = ImageIO.read(imageStream);
            } else {
                image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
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

            trayIcon = new TrayIcon(image, "NatMP3", popup);
            trayIcon.setImageAutoSize(true);
            trayIcon.addActionListener(e -> Platform.runLater(() -> {
                primaryStage.show();
                primaryStage.toFront();
            }));

            tray.add(trayIcon);
            isInitialized = true;
        } catch (Exception e) {
            System.err.println("[SystemTrayManager] Error initializing system tray: " + e.getMessage());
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