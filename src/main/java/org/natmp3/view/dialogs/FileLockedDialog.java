package org.natmp3.view.dialogs;

import org.natmp3.config.LanguageConfig;

import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.stage.Stage;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;

/**
 * FileLockedDialog provides warning dialogs for files locked by the OS.
 */
public final class FileLockedDialog {

    private FileLockedDialog() {}

    /**
     * Shows a warning dialog listing files currently locked by another process.
     * 
     * @param owner - The owner stage of the dialog
     * @param lockedFiles - List of file names that are locked
     * @param centerDialogFunction - Function to center the dialog
     */
    public static void showLockedWarning(Stage owner, List<String> lockedFiles, BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(messages.getString("dialog.file_locked.title"));
        alert.setHeaderText(messages.getString("dialog.file_locked.header"));

        StringBuilder sb = new StringBuilder(messages.getString("dialog.file_locked.body.prefix")).append("\n\n");
        for (String name : lockedFiles) {
            sb.append(name).append("\n");
        }
        sb.append("\n").append(messages.getString("dialog.file_locked.body.suffix"));
        alert.setContentText(sb.toString());

        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, alert);
        }

        alert.showAndWait();
    }
}