package org.natmp3.view.utils;

import java.awt.Taskbar;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.natmp3.config.AppConfig;

import javafx.collections.ListChangeListener;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Loads icons for the application windows, taskbar/dock and system tray.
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
     * Loads the application icon as an AWT image for the taskbar.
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
        try (InputStream input = AppIconProvider.class.getResourceAsStream(AppConfig.TRAY_ICON_PATH)) {
            if (input == null) {
                throw new IOException("Resource not found: " + AppConfig.TRAY_ICON_PATH);
            }
            return readMultiResolutionImage(input);
        } catch (IOException e) {
            System.err.println("[AppIconProvider] Failed to load tray icon: " + e.getMessage()
                    + "; using application icon.");
            return loadAwtImage();
        }
    }

    /**
     * Reads a multi-resolution image from the given input stream.
     * 
     * @param input - The input stream containing the image data.
     * @return The loaded multi-resolution image.
     * @throws IOException If an error occurs while reading the image.
     */
    static java.awt.Image readMultiResolutionImage(InputStream input) throws IOException {
        try (ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw new IOException("Cannot open image stream");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new IOException("No image reader found for tray icon");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput);
                int count = reader.getNumImages(true);
                if (count == 0) {
                    throw new IOException("Tray icon contains no images");
                }
                List<BufferedImage> images = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    images.add(reader.read(i));
                }
                images.sort(Comparator.comparingLong(image -> (long) image.getWidth() * image.getHeight()));
                return new BaseMultiResolutionImage(images.toArray(new BufferedImage[0]));
            } finally {
                reader.dispose();
            }
        }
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
