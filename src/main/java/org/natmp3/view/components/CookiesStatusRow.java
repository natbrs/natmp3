package org.natmp3.view.components;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.validation.CookiesFileService;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Optional;
import java.util.ResourceBundle;

/**
 * Preferences UI row to manage the application's cookies.txt file.
 *
 * - Import cookies without commands (FileChooser)
 * - Replace or merge with existing cookies.txt
 * - Validate locally (format + platform domain presence)
 */
public final class CookiesStatusRow extends VBox {

    private final Stage parentStage;
    private final Path cookiesPath;

    private final Label label;
    private final TextField pathField;
    private final Button importBtn;
    private final Button validateBtn;
    private final FontIcon icon;
    private final Label statusLabel;

    private final HBox topRow;
    private final HBox actionsRow;

    /**
     * Constructor for CookiesStatusRow, initializes UI components and sets up event handlers.
     * 
     * @param parentStage - The parent stage for the file chooser dialog
     */
    public CookiesStatusRow(Stage parentStage) {
        super(6);
        this.parentStage = parentStage;
        this.cookiesPath = new File("cookies.txt").getAbsoluteFile().toPath();

        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        label = new Label(messages.getString("setup.cookies.label") + ":");
        label.setMinWidth(60);
        label.setPrefWidth(60);
        label.setMaxWidth(60);

        pathField = new TextField(cookiesPath.toString());
        pathField.setEditable(false);
        pathField.getStyleClass().add("setup-status-path");
        pathField.setFocusTraversable(false);

        importBtn = new Button(messages.getString("setup.cookies.import"));
        validateBtn = new Button(messages.getString("setup.cookies.validate"));

        icon = new FontIcon();
        statusLabel = new Label();
        statusLabel.getStyleClass().add("setup-status-text");

        topRow = new HBox(8, label, pathField, icon, statusLabel);
        topRow.getStyleClass().add("setup-status-row");
        topRow.setPadding(Insets.EMPTY);
        topRow.setAlignment(Pos.CENTER_LEFT);
        topRow.setFillHeight(false);
        HBox.setHgrow(pathField, Priority.ALWAYS);

        actionsRow = new HBox(8, importBtn, validateBtn);
        actionsRow.setAlignment(Pos.CENTER_LEFT);
        actionsRow.setPadding(new Insets(0, 0, 0, 68));

        getChildren().addAll(topRow, actionsRow);

        importBtn.setOnAction(e -> handleImport(messages));
        validateBtn.setOnAction(e -> {
            ResourceBundle res = LanguageConfig.getInstance().getResources();
            refresh(res);
            showValidationDialog(res);
        });

        refresh(messages);

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            label.setText(newRes.getString("setup.cookies.label") + ":");
            importBtn.setText(newRes.getString("setup.cookies.import"));
            validateBtn.setText(newRes.getString("setup.cookies.validate"));
            refresh(newRes);
        });
    }

    /**
     * Handles the import of cookies from a selected file.
     * 
     * @param messages - The resource bundle containing localized messages
     */
    private void handleImport(ResourceBundle messages) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(messages.getString("setup.cookies.select"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("cookies.txt", "*.txt", "*.cookies", "cookies.txt"));
        File sel = chooser.showOpenDialog(parentStage);
        if (sel == null) return;

        CookiesFileService.ImportMode mode = CookiesFileService.ImportMode.REPLACE;
        if (cookiesPath.toFile().exists()) {
            ButtonType replace = new ButtonType(messages.getString("setup.cookies.replace"), ButtonBar.ButtonData.OK_DONE);
            ButtonType merge = new ButtonType(messages.getString("setup.cookies.merge"), ButtonBar.ButtonData.OTHER);
            ButtonType cancel = new ButtonType(messages.getString("setup.cookies.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);

            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.initOwner(parentStage);
            alert.setTitle(messages.getString("setup.cookies.import"));
            alert.setHeaderText(messages.getString("setup.cookies.exists.header"));
            alert.setContentText(messages.getString("setup.cookies.exists.content"));
            alert.getButtonTypes().setAll(replace, merge, cancel);

            Optional<ButtonType> res = alert.showAndWait();
            if (res.isEmpty() || res.get() == cancel) return;
            mode = (res.get() == merge) ? CookiesFileService.ImportMode.MERGE : CookiesFileService.ImportMode.REPLACE;
        }

        Path source = sel.toPath();
        try {
            CookiesFileService.importCookies(source, cookiesPath, mode);
        } catch (Exception ex) {
            Alert err = new Alert(Alert.AlertType.ERROR);
            err.initOwner(parentStage);
            err.setTitle(messages.getString("setup.cookies.import"));
            err.setHeaderText(messages.getString("setup.cookies.import.error"));
            err.setContentText(ex.getMessage());
            err.showAndWait();
            return;
        }

        // Refresh UI (safe even if called on FX thread).
        Platform.runLater(() -> refresh(LanguageConfig.getInstance().getResources()));
    }

    /**
     * Refreshes the UI components based on the current cookies report.
     * 
     * @param messages - The resource bundle containing localized messages
     */
    private void refresh(ResourceBundle messages) {
        CookiesFileService.CookiesReport report = CookiesFileService.inspect(cookiesPath);

        // Reset styles
        icon.getStyleClass().removeIf(s -> s.startsWith("status-"));

        boolean fileFound = report.status() == CookiesFileService.CookiesStatus.OK;
        importBtn.setVisible(!fileFound);
        importBtn.setManaged(!fileFound);
        validateBtn.setVisible(fileFound);
        validateBtn.setManaged(fileFound);

        switch (report.status()) {
            case OK -> {
                icon.setIconLiteral("fas-check-circle");
                icon.getStyleClass().add("status-ok-icon");
                statusLabel.setText(messages.getString("setup.cookies.status.ok"));
            }
            case NOT_FOUND -> {
                icon.setIconLiteral("fas-times-circle");
                icon.getStyleClass().add("status-error-icon");
                statusLabel.setText(messages.getString("setup.cookies.status.not_found"));
            }
            case READ_ERROR -> {
                icon.setIconLiteral("fas-times-circle");
                icon.getStyleClass().add("status-error-icon");
                statusLabel.setText(messages.getString("setup.cookies.status.read_error"));
            }
            case EMPTY, INVALID_FORMAT -> {
                icon.setIconLiteral("fas-exclamation-triangle");
                icon.getStyleClass().add("status-warn-icon");
                statusLabel.setText(messages.getString("setup.cookies.status.invalid"));
            }
        }

        pathField.setText(cookiesPath.toString());
    }

    /**
     * Shows a dialog with the validation results for the cookies file, including platform presence.
     * 
     * @param messages - The resource bundle containing localized messages
     */
    private void showValidationDialog(ResourceBundle messages) {
        CookiesFileService.CookiesReport report = CookiesFileService.inspect(cookiesPath);
        CookiesFileService.PlatformPresence p = report.platforms();

        Alert dialog = new Alert(Alert.AlertType.INFORMATION);
        dialog.initOwner(parentStage);
        dialog.setTitle(messages.getString("setup.cookies.validate"));
        dialog.setHeaderText(messages.getString("setup.cookies.validate.header"));

        ArrayList<Label> platformLabels = new ArrayList<>();
        platformLabels.add(new Label(messages.getString("setup.cookies.platform.youtube") + ": " + messages.getString("setup.cookies.platform.checking")));
        platformLabels.add(new Label(messages.getString("setup.cookies.platform.tiktok") + ": " + messages.getString("setup.cookies.platform.checking")));
        platformLabels.add(new Label(messages.getString("setup.cookies.platform.vimeo") + ": " + messages.getString("setup.cookies.platform.checking")));
        platformLabels.add(new Label(messages.getString("setup.cookies.platform.soundcloud") + ": " + messages.getString("setup.cookies.platform.checking")));
        platformLabels.add(new Label(messages.getString("setup.cookies.platform.instagram") + ": " + messages.getString("setup.cookies.platform.checking")));
        platformLabels.add(new Label(messages.getString("setup.cookies.platform.facebook") + ": " + messages.getString("setup.cookies.platform.checking")));
        platformLabels.add(new Label(messages.getString("setup.cookies.platform.twitter") + ": " + messages.getString("setup.cookies.platform.checking")));

        VBox content = new VBox(6);
        content.getChildren().add(new Label(messages.getString("setup.cookies.validate.status") + ": " + statusLabel.getText()));
        content.getChildren().addAll(platformLabels);
        dialog.getDialogPane().setContent(content);
        dialog.show();

        Thread worker = new Thread(() -> {
            updatePlatformLabel(platformLabels.get(0), p.youtube(), messages);
            updatePlatformLabel(platformLabels.get(1), p.tiktok(), messages);
            updatePlatformLabel(platformLabels.get(2), p.vimeo(), messages);
            updatePlatformLabel(platformLabels.get(3), p.soundcloud(), messages);
            updatePlatformLabel(platformLabels.get(4), p.instagram(), messages);
            updatePlatformLabel(platformLabels.get(5), p.facebook(), messages);
            updatePlatformLabel(platformLabels.get(6), p.twitter(), messages);
        }, "cookies-validate-dialog");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Updates a platform label with the validation result, simulating a delay for checking.
     * 
     * @param label - The label to update
     * @param present - Whether the platform's cookies are present in the file
     * @param messages - The resource bundle containing localized messages
     */
    private void updatePlatformLabel(Label label, boolean present, ResourceBundle messages) {
        try {
            Thread.sleep(350L);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }

        Platform.runLater(() -> {
            String platform = label.getText().split(":", 2)[0];
            String value = present
                ? messages.getString("setup.cookies.platform.present")
                : messages.getString("setup.cookies.platform.missing");
            label.setText(platform + ": " + value);
        });
    }
}