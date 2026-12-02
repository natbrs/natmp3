package org.natmp3.view.dialogs;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.natmp3.config.LanguageConfig;
import org.natmp3.view.utils.DialogUtils;

import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Dialog for manually inserting cookies exported from a browser.
 */
public final class ManualCookieDialog {

    private ManualCookieDialog() {}

    /**
     * Shows the manual cookie insertion dialog and centers it relative to the owner.
     * 
     * @param owner - The owner stage of the dialog.
     * @return An Optional containing the manually inserted cookies, or empty if canceled.
     */
    public static Optional<String> show(Stage owner) {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();

        Stage dialogStage = new Stage();
        dialogStage.setTitle(
            msg.containsKey("dialog.manual_cookie.title") 
                ? msg.getString("dialog.manual_cookie.title") 
                : "Insert Cookies Manually"
        );
        dialogStage.setResizable(false);

        Label headerLabel = new Label(
            msg.containsKey("dialog.manual_cookie.header") 
                ? msg.getString("dialog.manual_cookie.header") 
                : "Paste the cookies exported from your browser for this platform below:"
        );
        headerLabel.setWrapText(true);
        headerLabel.setMaxWidth(580);

        TextArea cookieArea = new TextArea();
        cookieArea.setPromptText(
            msg.containsKey("dialog.manual_cookie.prompt") 
                ? msg.getString("dialog.manual_cookie.prompt") 
                : "Paste your cookies here (Netscape cookies.txt format)..."
        );
        cookieArea.setEditable(true);
        cookieArea.setWrapText(true);
        cookieArea.setPrefWidth(450);
        cookieArea.setPrefHeight(300);

        Button saveBtn = new Button(
            msg.containsKey("dialog.manual_cookie.save") 
                ? msg.getString("dialog.manual_cookie.save") 
                : "Save Cookies"
        );
        Button cancelBtn = new Button(
            msg.containsKey("dialog.manual_cookie.cancel") 
                ? msg.getString("dialog.manual_cookie.cancel") 
                : "Cancel"
        );

        final String[] result = new String[1];

        saveBtn.setOnAction(e -> {
            result[0] = cookieArea.getText();
            dialogStage.close();
        });

        cancelBtn.setOnAction(e -> {
            result[0] = null;
            dialogStage.close();
        });

        HBox bottomBar = new HBox(10, saveBtn, cancelBtn);
        bottomBar.setPadding(new Insets(8, 8, 8, 8));
        bottomBar.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(10, headerLabel, cookieArea, bottomBar);
        root.setPadding(new Insets(10, 10, 0, 10));

        Scene scene = new Scene(root);
        
        try {
            scene.getStylesheets().add(ManualCookieDialog.class.getResource("/styles/dialogs.css").toExternalForm());
        } catch (Exception ignored) {}
        DialogUtils.applyTheme(scene);
        dialogStage.setScene(scene);

        if (owner != null) {
            dialogStage.initOwner(owner);
            dialogStage.initModality(Modality.WINDOW_MODAL);
            dialogStage.setOnShown(e -> DialogUtils.centerDialog(owner, dialogStage));
        }

        dialogStage.showAndWait();

        if (result[0] != null && !result[0].isBlank()) {
            return Optional.of(result[0]);
        }
        return Optional.empty();
    }
}