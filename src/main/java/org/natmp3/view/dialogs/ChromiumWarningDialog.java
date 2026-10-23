package org.natmp3.view.dialogs;

import org.natmp3.config.LanguageConfig;
import org.natmp3.view.utils.DialogUtils;

import java.text.MessageFormat;
import java.util.ResourceBundle;
import java.util.function.BiConsumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

/**
 * Dialog for warning users about Chromium-based browser cookie extraction
 * limitations.
 */
public class ChromiumWarningDialog {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private ChromiumWarningDialog() {
    }

    public enum Choice {
        INSERT_COOKIES,
        CLOSE
    }

    /**
     * Shows a warning dialog regarding Chromium-based browser cookie extraction
     * limitations.
     * 
     * @param parentStage  - The parent stage of the dialog.
     * @param browserName  - The name of the Chromium-based browser.
     * @param centerDialog - Whether to center the dialog relative to the parent
     *                     stage.
     * @return The user's choice from the dialog.
     */
    public static Choice show(Stage parentStage, String browserName, BiConsumer<Stage, Stage> centerDialogFunction) {
        Stage dialog = new Stage();
        dialog.initModality(Modality.APPLICATION_MODAL);
        dialog.initOwner(parentStage);
        ResourceBundle msg = LanguageConfig.getInstance().getResources();

        dialog.setTitle(
                msg.containsKey("alert.chromium_warning.title")
                        ? msg.getString("alert.chromium_warning.title")
                        : "Chromium-based Browser Cookie Extraction Warning");

        String rawContent = msg.containsKey("alert.chromium_warning.content")
                ? msg.getString("alert.chromium_warning.content")
                : "Due to DPAPI/AppBound encryption limitations on Windows, cookie extraction for {0} may fail.";

        String formattedContent = MessageFormat.format(rawContent, browserName);

        Label warningLabel = new Label(formattedContent);
        warningLabel.setWrapText(true);

        Button btnInsert = new Button(
                msg.containsKey("alert.chromium_warning.insert_cookies")
                        ? msg.getString("alert.chromium_warning.insert_cookies")
                        : "Insert Cookies Manually");
        Button btnClose = new Button(
                msg.containsKey("alert.chromium_warning.close")
                        ? msg.getString("alert.chromium_warning.close")
                        : "Close");

        final Choice[] userChoice = new Choice[] { Choice.CLOSE };

        btnInsert.setOnAction(e -> {
            userChoice[0] = Choice.INSERT_COOKIES;
            dialog.close();
        });

        btnClose.setOnAction(e -> {
            userChoice[0] = Choice.CLOSE;
            dialog.close();
        });

        HBox buttonBox = new HBox(10, btnInsert, btnClose);
        buttonBox.setAlignment(Pos.CENTER_RIGHT);

        VBox layout = new VBox(16, warningLabel, buttonBox);
        layout.setPadding(new Insets(16));

        Scene scene = new Scene(layout, 420, 145);

        try {
            scene.getStylesheets().add(
                    ChromiumWarningDialog.class.getResource("/styles/dialogs.css").toExternalForm());
        } catch (Exception ignored) {
        }
        DialogUtils.applyTheme(scene);
        dialog.setScene(scene);
        dialog.setOnShown(ev -> {
            if (centerDialogFunction != null) {
                centerDialogFunction.accept(parentStage, dialog);
            } else if (parentStage != null) {
                dialog.setX(parentStage.getX() + (parentStage.getWidth() - dialog.getWidth()) / 2);
                dialog.setY(parentStage.getY() + (parentStage.getHeight() - dialog.getHeight()) / 2);
            }
        });
        dialog.showAndWait();
        return userChoice[0];
    }
}