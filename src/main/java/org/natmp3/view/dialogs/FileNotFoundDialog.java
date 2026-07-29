package org.natmp3.view.dialogs;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Stage;

import java.util.ResourceBundle;
import java.util.function.BiConsumer;

import org.natmp3.config.LanguageConfig;

/**
 * FileNotFoundDialog shows warnings when a conversion file is missing from disk.
 */
public final class FileNotFoundDialog {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private FileNotFoundDialog() {}

    /**
     * Shows a warning dialog when a file is missing during an action (Play, Open folder, Edit metadata).
     *
     * @param owner - Owner stage for the dialog
     * @param onRemove - Callback when the user chooses to remove from history
     * @param onRetry - Callback when the user chooses to retry the conversion
     * @param centerDialogFunction - Optional function to center the dialog on the owner
     */
    public static void showForAction(Stage owner, Runnable onRemove, Runnable onRetry,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {

        ResourceBundle msg = LanguageConfig.getInstance().getResources();

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(msg.getString("dialog.file_not_found.title"));
        alert.setHeaderText(msg.getString("dialog.file_not_found.header"));
        alert.setContentText(msg.getString("dialog.file_not_found.body"));

        ButtonType removeType = new ButtonType(
                msg.getString("dialog.file_not_found.remove"),
                ButtonBar.ButtonData.LEFT);
        ButtonType retryType = new ButtonType(
                msg.getString("dialog.file_not_found.retry"),
                ButtonBar.ButtonData.RIGHT);

        alert.getButtonTypes().setAll(removeType, retryType);

        if (owner != null) {
            alert.initOwner(owner);
        }
        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, alert);
        }

        alert.showAndWait().ifPresent(type -> {
            if (type == removeType && onRemove != null) {
                onRemove.run();
            } else if (type == retryType && onRetry != null) {
                onRetry.run();
            }
        });
    }

    /**
     * Shows an informational dialog when the user tries to delete a file that no longer exists.
     * After the user clicks OK, the entry is removed from history.
     *
     * @param owner - Owner stage for the dialog
     * @param onRemoveFromHistory - Callback executed after the user confirms
     * @param centerDialogFunction - Optional function to center the dialog on the owner
     */
    public static void showForDelete(Stage owner, Runnable onRemoveFromHistory,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {

        ResourceBundle msg = LanguageConfig.getInstance().getResources();

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(msg.getString("dialog.file_not_found.title"));
        alert.setHeaderText(msg.getString("dialog.file_not_found.delete.header"));
        alert.setContentText(msg.getString("dialog.file_not_found.delete.body"));

        alert.getButtonTypes().setAll(ButtonType.OK);

        if (owner != null) {
            alert.initOwner(owner);
        }
        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, alert);
        }

        alert.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK && onRemoveFromHistory != null) {
                onRemoveFromHistory.run();
            }
        });
    }

    /**
     * Shows a consolidated informational dialog when multiple files are missing during
     * a batch delete (e.g., "All Conversions"). Removes all missing entries from history
     * after the user confirms.
     *
     * @param owner - Owner stage for the dialog
     * @param count - Number of missing files
     * @param onRemoveFromHistory - Callback executed after the user confirms
     * @param centerDialogFunction - Optional function to center the dialog on the owner
     */
    public static void showForDeleteMultiple(Stage owner, int count, Runnable onRemoveFromHistory,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {

        ResourceBundle msg = LanguageConfig.getInstance().getResources();

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(msg.getString("dialog.file_not_found.title"));
        alert.setHeaderText(msg.getString("dialog.file_not_found.delete.header"));
        String body = msg.getString("dialog.file_not_found.delete_multiple.body")
                .replace("{0}", String.valueOf(count));
        alert.setContentText(body);

        alert.getButtonTypes().setAll(ButtonType.OK);

        if (owner != null) {
            alert.initOwner(owner);
        }
        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, alert);
        }

        alert.showAndWait().ifPresent(type -> {
            if (type == ButtonType.OK && onRemoveFromHistory != null) {
                onRemoveFromHistory.run();
            }
        });
    }
}
