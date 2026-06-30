package org.natmp3.view.dialogs;

import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.stage.Stage;
import java.util.List;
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
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("File in Use");
        alert.setHeaderText("Cannot delete active conversion(s)");

        StringBuilder sb = new StringBuilder("The following file(s) are currently open or playing in another program :\n\n");
        for (String name : lockedFiles) {
            sb.append(name).append("\n");
        }
        sb.append("\nPlease close the player or application using them and try again.");
        alert.setContentText(sb.toString());

        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, alert);
        }

        alert.showAndWait();
    }
}