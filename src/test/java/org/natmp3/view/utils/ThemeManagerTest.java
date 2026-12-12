package org.natmp3.view.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * Unit tests for the ThemeManager class.
 */
public class ThemeManagerTest {

    /**
     * Initializes the JavaFX platform before running tests.
     * 
     * @throws Exception if the JavaFX platform fails to start.
     */
    @BeforeClass
    public static void startJavaFx() throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Assume.assumeTrue(!os.contains("linux") || System.getenv("DISPLAY") != null);
        CountDownLatch started = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                started.countDown();
            });
        } catch (IllegalStateException alreadyStarted) {
            started.countDown();
        }
        assertTrue(started.await(20, TimeUnit.SECONDS));
    }

    /**
     * Tests that the ThemeManager follows the system theme only in automatic mode
     * and updates dialogs accordingly.
     * 
     * @throws Exception if the test encounters an error.
     */
    @Test
    public void followsSystemOnlyInAutomaticModeAndUpdatesDialogs() throws Exception {
        FutureTask<Void> test = new FutureTask<>(() -> {
            ThemeManager themes = new ThemeManager();
            Scene main = new Scene(new StackPane());
            Scene dialog = new Scene(new StackPane());
            themes.applyTo(main);
            themes.applyTo(dialog);
            themes.setMode("system");
            themes.systemThemeChanged(true);
            assertTrue(isDark(main));
            assertTrue(isDark(dialog));
            themes.setMode("light");
            themes.systemThemeChanged(true);
            assertFalse(isDark(main));
            assertFalse(isDark(dialog));
            themes.setMode("dark");
            themes.systemThemeChanged(false);
            assertTrue(isDark(main));
            assertTrue(isDark(dialog));
            themes.setMode("system");
            assertFalse(isDark(main));
            assertFalse(isDark(dialog));
            return null;
        });
        Platform.runLater(test);
        test.get(30, TimeUnit.SECONDS);
    }

    /**
     * Tests that the ThemeManager detects system theme changes while running.
     * 
     * @throws Exception if the test encounters an error.
     */
    @Test
    public void detectsSystemChangesWhileRunning() throws Exception {
        AtomicBoolean systemDark = new AtomicBoolean(false);
        SystemThemeDetector detector = new SystemThemeDetector("Windows 11", "",
                command -> "AppsUseLightTheme REG_DWORD " + (systemDark.get() ? "0x0" : "0x1"));
        ThemeManager themes = new ThemeManager(detector);
        FutureTask<Scene> setup = new FutureTask<>(() -> {
            Scene scene = new Scene(new StackPane());
            themes.applyTo(scene);
            themes.start("system");
            return scene;
        });
        Platform.runLater(setup);
        Scene scene = setup.get(20, TimeUnit.SECONDS);
        try {
            systemDark.set(true);
            awaitTheme(scene, true);
            systemDark.set(false);
            awaitTheme(scene, false);
        } finally {
            themes.stop();
        }
    }

    /**
     * Tests that update style alerts follow their owner window.
     * 
     * @throws Exception if the test encounters an error.
     */
    @Test
    public void updateStyleAlertsFollowTheirOwner() throws Exception {
        FutureTask<Void> test = new FutureTask<>(() -> {
            ThemeManager themes = ThemeManager.getInstance();
            Stage owner = new Stage();
            Scene scene = new Scene(new StackPane());
            owner.setScene(scene);
            themes.setMode("dark");
            themes.applyTo(scene);
            Thread thread = Thread.currentThread();
            Thread.UncaughtExceptionHandler previousHandler = thread.getUncaughtExceptionHandler();
            AtomicReference<Throwable> uncaught = new AtomicReference<>();
            thread.setUncaughtExceptionHandler((ignored, error) -> uncaught.set(error));
            try {
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.initOwner(owner);
                DialogUtils.applyTheme(alert);
                assertTrue(isDark(alert.getDialogPane().getScene()));
                assertTrue(alert.getDialogPane().getStylesheets().stream()
                        .anyMatch(path -> path.endsWith("dark-theme.css")));
                themes.setMode("light");
                assertFalse(isDark(alert.getDialogPane().getScene()));
                assertTrue(alert.getDialogPane().getStylesheets().isEmpty());
                assertNull(uncaught.get());
            } finally {
                owner.close();
                themes.setMode("system");
                thread.setUncaughtExceptionHandler(previousHandler);
            }
            return null;
        });
        Platform.runLater(test);
        test.get(30, TimeUnit.SECONDS);
    }

    /**
     * Checks if the given scene is using the dark theme.
     * 
     * @param scene - The scene to check.
     * @return True if the scene is using the dark theme, false otherwise.
     * 
     */
    private static boolean isDark(Scene scene) {
        return scene.getStylesheets().stream().anyMatch(path -> path.endsWith("dark-theme.css"));
    }

    /**
     * Waits until the given scene has the specified theme applied.
     * 
     * @param scene The scene to check.
     * @param dark  True if waiting for the dark theme, false for the light theme.
     * @throws Exception if the theme is not applied within the timeout.
     */
    private static void awaitTheme(Scene scene, boolean dark) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        while (System.nanoTime() < deadline) {
            FutureTask<Boolean> read = new FutureTask<>(() -> isDark(scene) == dark);
            Platform.runLater(read);
            if (read.get(2, TimeUnit.SECONDS))
                return;
            Thread.sleep(50);
        }
        throw new AssertionError("System theme change was not applied");
    }
}
