package org.natmp3.view.dialogs;

import org.natmp3.config.LanguageConfig;

import javafx.scene.control.*;
import javafx.stage.Stage;

import java.text.MessageFormat;
import java.util.ResourceBundle;

/*
 * QualityAdjustDialog prompts user to confirm quality adjustment. 
 */
public final class QualityAdjustDialog {

    /*
     * Private constructor to prevent instantiation 
     */
    private QualityAdjustDialog() {}

    /**
     * Shows a confirmation dialog for quality adjustment.
     * 
     * @param owner - Parent stage
     * @param requestedQuality - Originally requested quality
     * @param adjustedQuality - Adjusted quality to confirm
     */
    public static boolean confirm(Stage owner, String requestedQuality, String adjustedQuality) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(messages.getString("dialog.quality_adjust.title"));
        alert.setHeaderText(messages.getString("dialog.quality_adjust.header"));
        alert.setContentText(MessageFormat.format(
            messages.getString("dialog.quality_adjust.content"),
            requestedQuality,
            adjustedQuality
        ));
        ButtonType okBtn = new ButtonType(messages.getString("dialog.quality_adjust.ok"), ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType(messages.getString("dialog.quality_adjust.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(okBtn, cancelBtn);
        if (owner != null) alert.initOwner(owner);
        return alert.showAndWait().orElse(cancelBtn) == okBtn;
    }
}