package org.natmp3.view.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.natmp3.config.LanguageConfig;
import org.natmp3.view.dialogs.ExitPromptDialog;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

/**
 * Tests for the lifecycle of the system tray integration in the application.
 */
public class TrayLifecycleTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    /**
     * Tests that the application hides only after the tray is ready and keeps
     * JavaFX alive.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void hidesOnlyAfterTrayIsReadyAndKeepsJavaFxAlive() throws Exception {
        runInFreshJvm("direct-available");
        runInFreshJvm("prompt-available");
    }

    /**
     * Tests that the application keeps the window open if the system tray is
     * unavailable.
     *
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void keepsWindowOpenIfTrayIsUnavailable() throws Exception {
        runInFreshJvm("direct-unavailable");
        runInFreshJvm("prompt-unavailable");
    }

    /**
     * Tests that the application reports an unsupported tray in a headless
     * environment.
     *
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void reportsUnsupportedTrayInHeadlessEnvironment() throws Exception {
        runInFreshJvm("headless");
    }

    /**
     * Tests that the real system tray is initialized when it is available.
     *
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void initializesRealSystemTrayWhenAvailable() throws Exception {
        runInFreshJvm("native");
    }

    /**
     * Tests that a warning is displayed when the system tray is unavailable.
     *
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void displaysWarningWhenSystemTrayIsUnavailable() throws Exception {
        runInFreshJvm("no-tray-dialog");
    }

    /**
     * Runs the tray lifecycle test in a fresh JVM with the specified scenario.
     *
     * @param scenario - The scenario to test
     * @throws Exception if an error occurs during the test
     */
    private void runInFreshJvm(String scenario) throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!"headless".equals(scenario)) {
            Assume.assumeTrue(!os.contains("linux") || System.getenv("DISPLAY") != null);
        }
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        boolean headlessAwt = "headless".equals(scenario) || "no-tray-dialog".equals(scenario);
        ProcessBuilder builder = new ProcessBuilder(java, "-Djava.awt.headless=" + headlessAwt,
                "-cp", System.getProperty("java.class.path"), getClass().getName(), scenario);
        Path log = temporaryFolder.newFile("tray-" + scenario + ".log").toPath();
        Process process = builder.redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            boolean exited = process.waitFor(20, TimeUnit.SECONDS);
            if (!exited) {
                process.destroyForcibly();
                process.waitFor(10, TimeUnit.SECONDS);
            }
            String output = Files.readString(log, StandardCharsets.UTF_8);
            assertTrue("Tray lifecycle process timed out (" + scenario + "):\n" + output, exited);
            assertEquals(output, 0, process.exitValue());
            if ("native".equals(scenario)) {
                Assume.assumeFalse(output.contains("Native tray not available"));
                assertTrue(output, output.contains("Native tray initialized."));
            }
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(10, TimeUnit.SECONDS);
            }
        }
    }

    /**
     * Entry point for running the tray lifecycle test scenarios.
     *
     * @param args - The test scenario arguments
     * @throws Exception if an error occurs during the test
     */
    public static void main(String[] args) throws Exception {
        try {
            runScenario(args);
            System.exit(0);
        } catch (Throwable t) {
            t.printStackTrace();
            System.exit(1);
        }
    }

    private static void runScenario(String[] args) throws Exception {
        if ("headless".equals(args[0])) {
            if (SystemTrayManager.initTray(null, () -> {
            })) {
                throw new AssertionError("A headless system cannot provide a tray");
            }
            return;
        }

        boolean available = args[0].endsWith("-available");
        boolean prompt = args[0].startsWith("prompt-");
        boolean nativeTray = "native".equals(args[0]);
        boolean noTrayDialog = "no-tray-dialog".equals(args[0]);
        AtomicBoolean warned = new AtomicBoolean();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch finished = new CountDownLatch(1);
        Platform.startup(() -> Platform.runLater(() -> {
            try {
                Stage stage = new Stage();
                stage.setScene(new Scene(new StackPane(), 100, 100));
                stage.show();
                if (noTrayDialog) {
                    Platform.runLater(() -> {
                        var windows = new ArrayList<>(Window.getWindows());
                        try {
                            DialogPane pane = windows.stream().map(Window::getScene)
                                    .filter(scene -> scene != null && scene.getRoot() instanceof DialogPane)
                                    .map(scene -> (DialogPane) scene.getRoot()).findFirst().orElseThrow();
                            if (!LanguageConfig.getInstance().getString("tray.unavailable.message")
                                    .equals(pane.getContentText()) || !stage.isShowing()) {
                                throw new AssertionError("Wrong warning or main window state");
                            }
                            warned.set(true);
                        } catch (Throwable t) {
                            failure.set(t);
                        } finally {
                            windows.stream().filter(window -> window != stage).forEach(Window::hide);
                        }
                    });
                    AppInitial.minimizeToTray(stage, () -> {
                    });
                    if (!warned.get() || !stage.isShowing()) {
                        throw new AssertionError("Missing warning or main window");
                    }
                    finished.countDown();
                    Platform.exit();
                    return;
                }
                if (nativeTray) {
                    System.out.println("[TrayLifecycleTest] Checking native tray support.");
                    if (java.awt.SystemTray.isSupported()) {
                        System.out.println("[TrayLifecycleTest] Initializing native tray.");
                        if (!SystemTrayManager.initTray(stage, () -> {
                        })) {
                            throw new AssertionError("Could not initialize the supported system tray");
                        }
                        java.awt.SystemTray tray = java.awt.SystemTray.getSystemTray();
                        java.awt.TrayIcon[] icons = tray.getTrayIcons();
                        if (icons.length != 1)
                            throw new AssertionError("Tray icon was not added");
                        // macOS tray removal may need the JavaFX thread to service native events.
                        Thread trayTest = new Thread(() -> {
                            try {
                                System.out.println("[TrayLifecycleTest] Recreating native tray icon.");
                                tray.remove(icons[0]);
                                if (!SystemTrayManager.initTray(stage, () -> {
                                }) || tray.getTrayIcons().length != 1) {
                                    throw new AssertionError("Removed tray icon was not recreated");
                                }
                                System.out.println("[TrayLifecycleTest] Native tray initialized.");
                                System.out.println("[TrayLifecycleTest] Removing native tray.");
                                SystemTrayManager.removeTray();
                                System.out.println("[TrayLifecycleTest] Native tray scenario completed.");
                            } catch (Throwable t) {
                                failure.set(t);
                            } finally {
                                finished.countDown();
                                Platform.runLater(Platform::exit);
                            }
                        }, "native-tray-test");
                        trayTest.setDaemon(true);
                        trayTest.start();
                    } else {
                        System.out.println("[TrayLifecycleTest] Native tray not available in this session.");
                        finished.countDown();
                        Platform.exit();
                    }
                    return;
                }
                AppInitial.setupCloseHandler(stage, () -> {
                }, () -> prompt ? "prompt" : "tray",
                        ignored -> ExitPromptDialog.ExitChoice.TRAY,
                        (window, save) -> AppInitial.minimizeToTray(window, () -> {
                            if (!window.isShowing()) {
                                throw new AssertionError("Window hidden before tray initialization");
                            }
                            return available;
                        }, () -> warned.set(true)));
                WindowEvent close = new WindowEvent(stage, WindowEvent.WINDOW_CLOSE_REQUEST);
                stage.fireEvent(close);
                if (!close.isConsumed())
                    throw new AssertionError("Close event was not consumed");
                if (stage.isShowing() == available || warned.get() == available) {
                    throw new AssertionError("Unexpected window or warning state");
                }
                Platform.runLater(() -> {
                    try {
                        if (available) {
                            stage.show();
                            if (!stage.isShowing())
                                throw new AssertionError("Could not restore the window");
                        }
                    } catch (Throwable t) {
                        failure.set(t);
                    } finally {
                        finished.countDown();
                        Platform.exit();
                    }
                });
            } catch (Throwable t) {
                failure.set(t);
                finished.countDown();
                Platform.exit();
            }
        }));
        if (!finished.await(15, TimeUnit.SECONDS)) {
            Thread.getAllStackTraces().forEach((thread, stack) -> {
                System.err.println("Thread: " + thread.getName() + " (" + thread.getState() + ")");
                for (StackTraceElement element : stack) {
                    System.err.println("\tat " + element);
                }
            });
            throw new AssertionError("JavaFX scenario timed out: " + args[0]);
        }
        if (failure.get() != null) {
            throw new AssertionError("Tray lifecycle failed", failure.get());
        }
    }
}
