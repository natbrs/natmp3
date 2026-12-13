package org.natmp3.view.utils;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import java.io.File;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import org.natmp3.config.LanguageConfig;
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
        setupCloseHandler(primaryStage, saveAction, preferencesService::getCloseBehavior,
                ExitPromptDialog::show, AppInitial::minimizeToTray);
    }

    /**
     * Sets up a handler to perform actions before the application closes based on
     * the specified close behavior.
     * 
     * @param primaryStage  - The main application stage
     * @param saveAction    - The action to perform before closing
     * @param closeBehavior - Supplier providing the close behavior setting
     * @param prompt        - Function to show the exit prompt dialog
     * @param minimize      - BiConsumer to handle minimizing to tray
     */
    static void setupCloseHandler(Stage primaryStage, Runnable saveAction, Supplier<String> closeBehavior,
            Function<Stage, ExitPromptDialog.ExitChoice> prompt, BiConsumer<Stage, Runnable> minimize) {
        primaryStage.setOnCloseRequest(event -> {
            String behavior = closeBehavior.get();
            if (behavior == null || behavior.isBlank()) {
                behavior = "exit";
            }

            if ("tray".equalsIgnoreCase(behavior)) {
                event.consume();
                minimize.accept(primaryStage, saveAction);

            } else if ("prompt".equalsIgnoreCase(behavior)) {
                event.consume();
                ExitPromptDialog.ExitChoice choice = prompt.apply(primaryStage);

                if (choice == ExitPromptDialog.ExitChoice.EXIT) {
                    saveAction.run();
                    Platform.exit();
                    System.exit(0);
                } else if (choice == ExitPromptDialog.ExitChoice.TRAY) {
                    minimize.accept(primaryStage, saveAction);
                }
            } else {
                saveAction.run();
                Platform.exit();
                System.exit(0);
            }
        });
    }

    /**
     * Minimizes the application to the system tray.
     * 
     * @param stage      - The main application stage
     * @param saveAction - The action to perform before minimizing to tray
     */
    static void minimizeToTray(Stage stage, Runnable saveAction) {
        minimizeToTray(stage, () -> SystemTrayManager.initTray(stage, saveAction),
                () -> showTrayUnavailable(stage));
    }

    /**
     * Minimizes the application to the system tray with custom initialization and
     * unavailable handling.
     * 
     * @param stage          - The main application stage
     * @param initializeTray - BooleanSupplier to initialize the system tray
     * @param onUnavailable  - Runnable to execute if the tray is unavailable
     */
    static void minimizeToTray(Stage stage, BooleanSupplier initializeTray, Runnable onUnavailable) {
        if (!initializeTray.getAsBoolean()) {
            onUnavailable.run();
            return;
        }
        Platform.setImplicitExit(false);
        stage.hide();
    }

    /**
     * Shows a warning dialog indicating that the system tray is unavailable.
     * 
     * @param owner - The owner stage for the dialog
     */
    private static void showTrayUnavailable(Stage owner) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.initOwner(owner);
        alert.setTitle(messages.getString("tray.unavailable.title"));
        alert.setHeaderText(null);
        alert.setContentText(messages.getString("tray.unavailable.message"));
        DialogUtils.applyTheme(alert);
        alert.showAndWait();
    }
}