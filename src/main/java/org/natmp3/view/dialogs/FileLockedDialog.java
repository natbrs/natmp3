package org.natmp3.view.dialogs;

import org.natmp3.config.LanguageConfig;
import org.natmp3.view.utils.DialogUtils;

import javafx.application.Platform;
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

    private FileLockedDialog() {
    }

    /**
     * Shows a warning dialog listing files currently locked by another process.
     * 
     * @param owner                - The owner stage of the dialog
     * @param lockedFiles          - List of file names that are locked
     * @param centerDialogFunction - Function to center the dialog
     */
    public static void showLockedWarning(Stage owner, List<String> lockedFiles,
            BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        System.out.println("[DEBUG] showLockedWarning called from: " + new Throwable().getStackTrace()[1]);
        if (owner != null && !Platform.isFxApplicationThread()) {
            Platform.runLater(() -> showLockedWarning(owner, lockedFiles, centerDialogFunction));
            return;
        }

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(messages.getString("dialog.file_locked.title"));
        alert.setHeaderText(messages.getString("dialog.file_locked.header"));

        StringBuilder sb = new StringBuilder(messages.getString("dialog.file_locked.body.prefix")).append("\n\n");
        if (lockedFiles != null) {
            for (String name : lockedFiles) {
                sb.append(name).append("\n");
            }
        }
        sb.append("\n").append(messages.getString("dialog.file_locked.body.suffix"));
        alert.setContentText(sb.toString());

        if (owner != null) {
            alert.initOwner(owner);
        }
        DialogUtils.applyTheme(alert);
        DialogUtils.showCenteredAlert(alert);
    }
}