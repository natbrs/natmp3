package org.natmp3.view.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.view.build.MenuBarBuilder;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * Tests for the MenuBarBuilder class.
 */
public class MenuBarBuilderTest {

    /**
     * Initializes the JavaFX platform before running any tests.
     * 
     * @throws Exception if an error occurs during JavaFX startup.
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
        assertTrue("JavaFX startup timed out", started.await(20, TimeUnit.SECONDS));
    }

    /**
     * Tests that the "About" menu item correctly formats the application version in
     * the dialog content.
     * 
     * @throws Exception if an error occurs during the test execution.
     */
    @Test
    public void menuAboutFormatsApplicationVersion() throws Exception {
        FutureTask<Void> test = new FutureTask<>(() -> {
            Stage owner = new Stage();
            owner.setScene(new Scene(new StackPane()));
            AtomicReference<String> content = new AtomicReference<>();
            MenuBarBuilder builder = new MenuBarBuilder(owner, () -> "", ignored -> {
            }, () -> {
            },
                    (stage, dialog) -> {
                        Alert alert = (Alert) dialog;
                        content.set(alert.getContentText());
                        alert.setOnShown(event -> Platform.runLater(alert::close));
                    }, new PreferencesService());
            try {
                MenuBar menu = builder.build();
                menu.getMenus().get(3).getItems().get(0).fire();
                ResourceBundle messages = LanguageConfig.getInstance().getResources();
                assertEquals(DialogUtils.aboutContent(messages), content.get());
            } finally {
                owner.close();
            }
            return null;
        });
        Platform.runLater(test);
        test.get(30, TimeUnit.SECONDS);
    }
}
