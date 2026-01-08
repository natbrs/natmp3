package com.example.view.dialogs;

import javafx.scene.control.*;
import javafx.stage.Stage;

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
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Quality adjustment");
        alert.setHeaderText("Selected quality not available");
        alert.setContentText("The original video does not have " + requestedQuality + ". Convert to " + adjustedQuality + " instead?");
        ButtonType okBtn = new ButtonType("Ok", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelBtn = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(okBtn, cancelBtn);
        if (owner != null) alert.initOwner(owner);
        return alert.showAndWait().orElse(cancelBtn) == okBtn;
    }
}