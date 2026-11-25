package org.natmp3.view.utils;

import javafx.application.Platform;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import java.io.File;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.storage.HistoryManager;
import org.natmp3.view.dialogs.ExitPromptDialog;

/*
 * Utility class for initializing the application.
 */
public class AppInitial {

    /**
     * Initializes application settings such as loading fonts,
     * 
     * @param primaryStage - The main application stage
     */
    public static void initialize(Stage primaryStage) {
        // Load font to support unicode characters
        Font.loadFont(AppInitial.class.getResourceAsStream("/fonts/NotoSansJP-VariableFont_wght.ttf"), 12);

        // Create the error_logs folder
        File errorLogDir = HistoryManager.ERROR_LOG_DIRECTORY.toFile();
        if (!errorLogDir.exists()) {
            errorLogDir.mkdirs();
        }

        // Set window title
        primaryStage.setTitle("NatMP3");
    }

    /**
     * Sets up a handler to perform actions before the application closes.
     * 
     * @param primaryStage - The main application stage
     * @param saveAction   - The action to perform before closing
     */
    public static void setupCloseHandler(Stage primaryStage, Runnable saveAction) {
        PreferencesService preferencesService = new PreferencesService();

        primaryStage.setOnCloseRequest(event -> {
            String behavior = preferencesService.getCloseBehavior();
            if (behavior == null || behavior.isBlank()) {
                behavior = "exit";
            }

            if ("tray".equalsIgnoreCase(behavior)) {
                event.consume(); 
                primaryStage.hide();

                SystemTrayManager.initTray(primaryStage, () -> {
                    saveAction.run();
                });

            } else if ("prompt".equalsIgnoreCase(behavior)) {
                event.consume(); 
                ExitPromptDialog.ExitChoice choice = ExitPromptDialog.show(primaryStage);

                if (choice == ExitPromptDialog.ExitChoice.EXIT) {
                    saveAction.run();
                    Platform.exit();
                    System.exit(0);
                } else if (choice == ExitPromptDialog.ExitChoice.TRAY) {
                    primaryStage.hide();
                    SystemTrayManager.initTray(primaryStage, () -> {
                        saveAction.run();
                    });
                }
            } else {
                saveAction.run();
                Platform.exit();
                System.exit(0);
            }
        });
    }
}