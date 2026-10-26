package org.natmp3.view.dialogs;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Stage;
import java.util.Optional;
import java.util.ResourceBundle;
import org.natmp3.config.LanguageConfig;

/**
 * ExitPromptDialog manages the confirmation prompt when attempting to close the application.
 */
public class ExitPromptDialog {

    /**
     * Represents the possible choices a user can make in the exit prompt dialog.
     */
    public enum ExitChoice {
        EXIT,
        TRAY,
        CANCEL
    }

    /**
     * Shows the exit prompt confirmation dialog.
     * 
     * @param owner - The owner stage
     * @return ExitChoice - The user's choice
     */
    public static ExitChoice show(Stage owner) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(safeGetBundle(messages, "exit.prompt.title", "Confirm Exit"));
        alert.setHeaderText(safeGetBundle(messages, "exit.prompt.header", "Do you want to exit NatMP3?"));
        alert.setContentText(safeGetBundle(messages, "exit.prompt.body", "Choose an option to proceed."));

        ButtonType exitBtn = new ButtonType(safeGetBundle(messages, "exit.prompt.exit", "Exit"),
                ButtonBar.ButtonData.OK_DONE);
        ButtonType trayBtn = new ButtonType(safeGetBundle(messages, "exit.prompt.tray", "Minimize to Tray"),
                ButtonBar.ButtonData.APPLY);
        ButtonType cancelBtn = new ButtonType(safeGetBundle(messages, "exit.prompt.cancel", "Cancel"),
                ButtonBar.ButtonData.CANCEL_CLOSE);

        alert.getButtonTypes().setAll(exitBtn, trayBtn, cancelBtn);
        if (owner != null) {
            alert.initOwner(owner);
        }

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent()) {
            if (result.get() == exitBtn) {
                return ExitChoice.EXIT;
            } else if (result.get() == trayBtn) {
                return ExitChoice.TRAY;
            }
        }
        return ExitChoice.CANCEL;
    }

    /**
     * Safely retrieves a value from the resource bundle, falling back to a default if the key is missing or invalid.
     *
     * @param bundle   - The resource bundle
     * @param key      - The key to look up
     * @param fallback - The fallback value if the key is not found or invalid
     * @return The value from the bundle or the fallback
     */
    private static String safeGetBundle(ResourceBundle bundle, String key, String fallback) {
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