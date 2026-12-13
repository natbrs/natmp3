package org.natmp3.controller.services.lifecycle;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.natmp3.config.LanguageConfig;
import org.natmp3.view.MainView;

import javafx.application.Platform;
import javafx.scene.control.DialogPane;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Unit tests for the SingleInstanceGuard class.
 */
public class SingleInstanceGuardTest {

    /**
     * Temporary folder rule for creating isolated test directories.
     */
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    /**
     * Ensures that the tests are run on the JavaFX Application Thread.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void blocksOtherProcessesAndReleasesOnNormalExit() throws Exception {
        Path directory = temporaryFolder.getRoot().toPath();
        Process owner = startOwner(directory);
        try {
            assertEquals(3, probe(directory));
            owner.getOutputStream().write(1);
            owner.getOutputStream().flush();
            assertTrue(owner.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, owner.exitValue());
            assertEquals(0, probe(directory));
        } finally {
            stop(owner);
        }
    }

    /**
     * Ensures that the lock is released after an abrupt process termination.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void releasesLockAfterAbruptProcessTermination() throws Exception {
        Path directory = temporaryFolder.getRoot().toPath();
        Process owner = startOwner(directory);
        try {
            assertEquals(3, probe(directory));
            owner.destroyForcibly();
            assertTrue(owner.waitFor(10, TimeUnit.SECONDS));
            assertEquals(0, probe(directory));
        } finally {
            stop(owner);
        }
    }

    /**
     * Ensures that acquiring a duplicate lock in the same JVM does not release the original lock.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void duplicateInSameJvmDoesNotReleaseTheOriginalLock() throws Exception {
        Path directory = temporaryFolder.getRoot().toPath();
        try (SingleInstanceGuard guard = SingleInstanceGuard.acquire(directory).orElseThrow()) {
            assertTrue(SingleInstanceGuard.acquire(directory).isEmpty());
            assertEquals(3, probe(directory));
        }
        assertEquals(0, probe(directory));
    }

    /**
     * Ensures that attempting to acquire a lock on an invalid directory throws an exception.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void rejectsInvalidLockDirectory() throws Exception {
        Path file = temporaryFolder.newFile().toPath();
        assertThrows(IOException.class, () -> SingleInstanceGuard.acquire(file));
    }

    /**
     * Ensures that activation only occurs when the correct token is provided.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void activatesOnlyWithMatchingToken() throws Exception {
        Path directory = temporaryFolder.getRoot().toPath();
        try (SingleInstanceGuard guard = SingleInstanceGuard.acquire(directory).orElseThrow()) {
            guard.startActivation(directory);
            CountDownLatch activated = new CountDownLatch(1);
            guard.setActivationHandler(activated::countDown);

            int port = Integer.parseInt(Files.readAllLines(directory.resolve("instance.activation"),
                    StandardCharsets.US_ASCII).get(0));
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress("127.0.0.1", port), 1000);
                socket.getOutputStream().write(new byte[32]);
            }
            assertFalse(activated.await(300, TimeUnit.MILLISECONDS));
            SingleInstanceGuard.requestActivation(directory);
            assertTrue(activated.await(5, TimeUnit.SECONDS));
        }
    }

    /**
     * Ensures that activation can be requested before the window is ready and still be handled correctly.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void activationCanArriveBeforeWindowIsReady() throws Exception {
        Path directory = temporaryFolder.getRoot().toPath();
        try (SingleInstanceGuard guard = SingleInstanceGuard.acquire(directory).orElseThrow()) {
            guard.startActivation(directory);
            SingleInstanceGuard.requestActivation(directory);
            CountDownLatch activated = new CountDownLatch(1);
            guard.setActivationHandler(activated::countDown);
            assertTrue(activated.await(5, TimeUnit.SECONDS));
        }
    }

    /**
     * Ensures that attempting to start a duplicate instance shows a warning without opening the main window.
     * 
     * @throws Exception if an error occurs during the test
     */
    @Test
    public void duplicateShowsWarningWithoutOpeningMainWindow() throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        Assume.assumeTrue(!os.contains("linux") || System.getenv("DISPLAY") != null);
        Path home = temporaryFolder.getRoot().toPath();
        try (SingleInstanceGuard guard = SingleInstanceGuard.acquire(home.resolve(".natmp3")).orElseThrow()) {
            guard.startActivation(home.resolve(".natmp3"));
            String executable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            Process process = new ProcessBuilder(executable, "-Duser.home=" + home, "-cp",
                    System.getProperty("java.class.path"), SingleInstanceGuardTest.class.getName(), "ui")
                    .redirectError(ProcessBuilder.Redirect.INHERIT)
                    .redirectOutput(ProcessBuilder.Redirect.INHERIT).start();
            try {
                assertTrue("Duplicate UI process timed out", process.waitFor(20, TimeUnit.SECONDS));
                assertEquals(0, process.exitValue());
            } finally {
                stop(process);
            }
        }
    }

    /**
     * Starts an owner process that holds the lock on the specified directory.
     * 
     * @param directory the directory to lock
     * @return the started process
     * @throws Exception if an error occurs during the test
     */
    private Process startOwner(Path directory) throws Exception {
        Path ready = directory.resolve("ready");
        Process process = child("hold", directory, ready);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!Files.exists(ready) && process.isAlive() && System.nanoTime() < deadline) {
            Thread.sleep(25);
        }
        if (!Files.exists(ready)) {
            stop(process);
            throw new AssertionError("Owner process did not acquire the lock");
        }
        return process;
    }

    /**
     * Probes the lock on the specified directory by starting a child process.
     * 
     * @param directory the directory to probe
     * @return the exit value of the probe process
     * @throws Exception if an error occurs during the test
     */
    private int probe(Path directory) throws Exception {
        Process process = child("probe", directory, directory.resolve("unused"));
        try {
            assertTrue("Probe timed out", process.waitFor(10, TimeUnit.SECONDS));
            return process.exitValue();
        } finally {
            stop(process);
        }
    }

    /**
     * Starts a child process with the specified action, directory, and ready file.
     * 
     * @param action    the action to perform ("hold" or "probe")
     * @param directory the directory to operate on
     * @param ready     the file to indicate readiness
     * @return the started process
     * @throws IOException if an I/O error occurs
     */
    private Process child(String action, Path directory, Path ready) throws IOException {
        String executable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        return new ProcessBuilder(executable, "-cp", System.getProperty("java.class.path"),
                SingleInstanceGuardTest.class.getName(), action, directory.toString(), ready.toString())
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
    }

    /**
     * Stops the specified process if it is still alive.
     * 
     * @param process the process to stop
     * @throws InterruptedException if the current thread is interrupted while waiting
     */
    private void stop(Process process) throws InterruptedException {
        if (process.isAlive()) {
            process.destroyForcibly();
            process.waitFor(10, TimeUnit.SECONDS);
        }
    }

    public static void main(String[] args) throws Exception {
        if ("ui".equals(args[0])) {
            checkDuplicateUi();
            return;
        }
        var acquired = SingleInstanceGuard.acquire(Path.of(args[1]));
        if (acquired.isEmpty()) {
            System.exit(3);
        }
        try (SingleInstanceGuard guard = acquired.orElseThrow()) {
            if ("hold".equals(args[0])) {
                Files.createFile(Path.of(args[2]));
                System.in.read();
            }
        }
    }

    /**
     * Checks that attempting to start a duplicate instance shows a warning without opening the main window.
     * 
     * @throws Exception if an error occurs during the test
     */
    private static void checkDuplicateUi() throws Exception {
        MainView view = new MainView();
        view.init();
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.startup(() -> Platform.runLater(() -> {
            Stage stage = new Stage();
            Platform.runLater(() -> {
                var windows = new ArrayList<>(Window.getWindows());
                try {
                    DialogPane pane = windows.stream()
                            .map(Window::getScene)
                            .filter(scene -> scene != null && scene.getRoot() instanceof DialogPane)
                            .map(scene -> (DialogPane) scene.getRoot())
                            .findFirst().orElseThrow();
                    assertEquals(LanguageConfig.getInstance().getString("instance.already_running"),
                            pane.getContentText());
                    assertFalse(stage.isShowing());
                } catch (Throwable t) {
                    failure.set(t);
                } finally {
                    windows.forEach(Window::hide);
                }
            });
            try {
                view.start(stage);
                assertFalse(stage.isShowing());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                finished.countDown();
            }
        }));
        if (!finished.await(15, TimeUnit.SECONDS)) {
            throw new AssertionError("Duplicate UI did not finish");
        }
        if (failure.get() != null) {
            throw new AssertionError("Duplicate UI failed", failure.get());
        }
    }
}