package com.example.view.dialogs;

import com.example.config.LanguageConfig;
import javafx.scene.control.Alert;
import javafx.scene.control.Dialog;
import javafx.stage.Stage;

import java.util.ResourceBundle;
import java.util.function.BiConsumer;

/*
 * Dialog to warn that the URL points to an image (unsupported media type).
 */
public final class ImageUrlDialog {

    /**
     * Private constructor to prevent instantiation.
     */
    private ImageUrlDialog() {}

    /**
     * Shows the image URL warning dialog.
     */
    public static void show() {
        show(null, null);
    }

    /**
     * Shows the image URL warning dialog with an owner stage.
     * 
     * @param owner - The owner stage of the dialog
     * @param centerDialogFunction - Function to center the dialog on the owner stage
     */
    public static void show(Stage owner, BiConsumer<Stage, Dialog<?>> centerDialogFunction) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(messages.getString("alert.image_url.title"));
        alert.setHeaderText(messages.getString("alert.image_url.header"));
        alert.setContentText(messages.getString("alert.image_url.content"));

        if (centerDialogFunction != null && owner != null) {
            centerDialogFunction.accept(owner, alert);
        } else if (owner != null) {
            alert.initOwner(owner);
        }

        alert.showAndWait();
    }
}
