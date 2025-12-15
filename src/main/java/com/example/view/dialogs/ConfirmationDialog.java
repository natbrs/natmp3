package com.example.view.dialogs;

import com.example.config.LanguageConfig;
import javafx.scene.control.*;
import javafx.stage.Stage;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;

/*
 * ConfirmationDialog provides static methods to show confirmation dialogs.
 */
public final class ConfirmationDialog {
    /*
     * Private constructor to prevent instantiation.
     */
    private ConfirmationDialog() {}

    /**
     * Show a confirmation dialog for deleting items.
     * 
     * @param owner - The owner stage of the dialog
     * @param count - Number of items to delete
     * @param centerDialogFunction - Function to center the dialog
     * @return true if user confirms deletion, false otherwise
     */
    public static boolean confirmDelete(Stage owner, int count, BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle(messages.getString("dialog.delete.title"));
        confirm.setHeaderText(null);
        confirm.setContentText(messages.getString("dialog.delete.message").replace("{0}", String.valueOf(count)));
        ButtonType yes = new ButtonType(messages.getString("dialog.delete.yes"), ButtonBar.ButtonData.OK_DONE);
        ButtonType no = new ButtonType(messages.getString("dialog.delete.no"), ButtonBar.ButtonData.CANCEL_CLOSE);
        confirm.getButtonTypes().setAll(yes, no);
        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, confirm);
        }
        return confirm.showAndWait().orElse(no) == yes;
    }
}