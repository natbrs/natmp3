package org.natmp3.view.utils;

import java.io.IOException;
import java.net.URL;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.Parent;
import javafx.scene.Scene;

/**
 * Manages the application theme (light, dark, or system) and applies it to scenes and dialog panes.
 * - Supports automatic detection of the system theme and updates the UI accordingly.
 */
public final class ThemeManager {
    private static final ThemeManager INSTANCE = new ThemeManager();
    private final Map<Scene, Boolean> scenes = new WeakHashMap<>();
    private final Map<Parent, Boolean> dialogPanes = new WeakHashMap<>();
    private final SystemThemeDetector detector;
    private final ScheduledExecutorService monitor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "natmp3-system-theme");
        thread.setDaemon(true);
        return thread;
    });
    private final String darkCss;
    private volatile String mode = "system";
    private boolean systemDark;
    private boolean started;
    private boolean detectionFailed;

    /**
     * Constructs a ThemeManager with the default SystemThemeDetector.
     */
    ThemeManager() {
        this(new SystemThemeDetector());
    }

    /**
     * Constructs a ThemeManager with the specified SystemThemeDetector.
     *
     * @param detector - The SystemThemeDetector to use for detecting the system theme
     */
    ThemeManager(SystemThemeDetector detector) {
        this.detector = detector;
        URL resource = ThemeManager.class.getResource("/styles/dark-theme.css");
        if (resource == null) throw new IllegalStateException("Missing dark-theme.css");
        darkCss = resource.toExternalForm();
    }

    /**
     * Returns the singleton instance of the ThemeManager.
     *
     * @return the ThemeManager instance
     */
    public static ThemeManager getInstance() {
        return INSTANCE;
    }

    /**
     * Starts the ThemeManager with the specified saved mode.
     *
     * @param savedMode - The saved theme mode ("light", "dark", or "system")
     */
    public void start(String savedMode) {
        setMode(savedMode);
        if (!started) {
            started = true;
            monitor.scheduleWithFixedDelay(this::checkSystemTheme, 0, 3, TimeUnit.SECONDS);
        }
    }

    /**
     * Stops the ThemeManager and shuts down the system theme monitor.
     */
    void stop() {
        monitor.shutdownNow();
    }

    /**
     * Sets the theme mode for the application.
     *
     * @param themeMode - The theme mode ("light", "dark", or "system")
     */
    public void setMode(String themeMode) {
        mode = themeMode == null ? "system" : themeMode.toLowerCase(java.util.Locale.ROOT);
        updateScenes();
        if (started && "system".equals(mode)) monitor.execute(this::checkSystemTheme);
    }

    /**
     * Applies the current theme to the specified Scene.
     *
     * @param scene - The Scene to apply the theme to
     */
    public void applyTo(Scene scene) {
        if (scene == null) return;
        scenes.put(scene, Boolean.TRUE);
        apply(scene.getStylesheets());
    }

    /**
     * Applies the current theme to the specified dialog pane.
     *
     * @param dialogPane - The dialog pane to apply the theme to
     */
    void applyToDialog(Parent dialogPane) {
        dialogPanes.put(dialogPane, Boolean.TRUE);
        apply(dialogPane.getStylesheets());
    }

    /**
     * Updates the system theme status.
     *
     * @param dark - true if the system theme is dark, false otherwise
     */
    void systemThemeChanged(boolean dark) {
        systemDark = dark;
        if ("system".equals(mode)) updateScenes();
    }

    /**
     * Updates the theme for all registered scenes and dialog panes.
     */
    private void updateScenes() {
        for (Scene scene : scenes.keySet()) apply(scene.getStylesheets());
        for (Parent pane : dialogPanes.keySet()) apply(pane.getStylesheets());
    }

    /**
     * Applies the current theme to the specified list of stylesheets.
     *
     * @param stylesheets - The list of stylesheets to apply the theme to
     */
    private void apply(ObservableList<String> stylesheets) {
        boolean dark = "dark".equals(mode) || ("system".equals(mode) && systemDark);
        if (dark && !stylesheets.contains(darkCss)) {
            stylesheets.add(darkCss);
        } else if (!dark) {
            stylesheets.remove(darkCss);
        }
    }

    /**
     * Checks the system theme and updates the application theme accordingly.
     */
    private void checkSystemTheme() {
        if (!"system".equals(mode)) return;
        try {
            boolean dark = detector.isDark();
            detectionFailed = false;
            Platform.runLater(() -> systemThemeChanged(dark));
        } catch (IOException e) {
            if (!detectionFailed) {
                System.err.println("[ThemeManager] System theme detection failed: " + e.getMessage());
                detectionFailed = true;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}