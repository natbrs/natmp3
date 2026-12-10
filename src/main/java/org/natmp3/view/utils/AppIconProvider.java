package org.natmp3.view.utils;

import java.awt.Taskbar;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import org.natmp3.config.AppConfig;

import javafx.collections.ListChangeListener;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Single source for the application icon, shared by the window, the OS
 * taskbar/dock and the system tray.
 */
public final class AppIconProvider {

    private static boolean installed;
    private static Image fxIcon;

    private AppIconProvider() {
    }

    /**
     * Applies the icon to the stage (window/taskbar) and, where supported, to the
     * macOS Dock / taskbar through AWT.
     * 
     * @param stage - The stage that receives the icon.
     */
    public static void apply(Stage stage) {
        if (stage == null)
            return;
        Image icon = fxIcon();
        if (icon != null)
            stage.getIcons().setAll(icon);
        applyTaskbarIcon();
    }

    /**
     * Gives the app icon to every window (dialogs, alerts, secondary stages) that
     * is opened without an icon of its own. Safe to call more than once.
     */
    public static synchronized void installOnAllWindows() {
        if (installed)
            return;
        installed = true;
        Window.getWindows().forEach(AppIconProvider::applyIfMissing);
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                if (change.wasAdded())
                    change.getAddedSubList().forEach(AppIconProvider::applyIfMissing);
            }
        });
    }

    /**
     * Applies the app icon to the given window if it does not already have one.]
     * 
     * @param window - The window to which the icon should be applied if missing.
     */
    private static void applyIfMissing(Window window) {
        if (window instanceof Stage stage && stage.getIcons().isEmpty()) {
            Image icon = fxIcon();
            if (icon != null)
                stage.getIcons().add(icon);
        }
    }

    /**
     * Returns the JavaFX app icon, loading it if necessary.
     * 
     * @return The JavaFX app icon, or null if it cannot be loaded.
     */
    private static synchronized javafx.scene.image.Image fxIcon() {
        if (fxIcon == null) {
            try (InputStream is = open()) {
                if (is == null) {
                    System.err.println("[AppIconProvider] Icon not found: " + AppConfig.APP_ICON_PATH);
                } else {
                    fxIcon = new Image(is);
                }
            } catch (IOException e) {
                System.err.println("[AppIconProvider] Failed to load icon: " + e.getMessage());
            }
        }
        return fxIcon;
    }

    /**
     * Loads the icon as an AWT image for the system tray.
     * 
     * @return The icon, or null if it cannot be loaded.
     */
    public static java.awt.Image loadAwtImage() {
        return readAwt(AppConfig.APP_ICON_PATH);
    }

    /**
     * Loads the dedicated small icon for the system tray.
     * 
     * @return The tray icon, falling back to the app icon if missing.
     */
    public static java.awt.Image loadTrayImage() {
        java.awt.Image image = readAwt(AppConfig.TRAY_ICON_PATH);
        return image != null ? image : loadAwtImage();
    }

    /**
     * Reads an AWT image from the given path.
     * 
     * @param path - The path to the image resource.
     * @return The loaded AWT image, or null if it cannot be loaded.
     */
    private static java.awt.Image readAwt(String path) {
        try (InputStream is = AppIconProvider.class.getResourceAsStream(path)) {
            BufferedImage image = is == null ? null : ImageIO.read(is);
            return image;
        } catch (IOException e) {
            System.err.println("[AppIconProvider] Failed to load tray icon: " + e.getMessage());
            return null;
        }
    }

    /**
     * Applies the icon to the system taskbar using AWT, if supported.
     */
    private static void applyTaskbarIcon() {
        try {
            if (!Taskbar.isTaskbarSupported())
                return;
            Taskbar taskbar = Taskbar.getTaskbar();
            if (!taskbar.isSupported(Taskbar.Feature.ICON_IMAGE))
                return;
            java.awt.Image image = loadAwtImage();
            if (image != null)
                taskbar.setIconImage(image);
        } catch (UnsupportedOperationException | SecurityException e) {
            // Not available on this platform; the window icon is still applied.
        }
    }

    /**
     * Opens the application icon as an input stream.
     * 
     * @return The input stream of the icon, or null if it cannot be found.
     */
    private static InputStream open() {
        return AppIconProvider.class.getResourceAsStream(AppConfig.APP_ICON_PATH);
    }
}
