package org.natmp3.view.dialogs;

import java.io.File;
import java.util.List;
import java.util.ResourceBundle;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.LanguageConfig;
import org.natmp3.config.UserDirs;
import org.natmp3.controller.services.preferences.BrowserPickerController;
import org.natmp3.controller.services.preferences.CustomBrowserService.AddResult;
import org.natmp3.model.BrowserProfile;
import org.natmp3.view.utils.DialogUtils;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Toggle;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;

/**
 * Modal panel to pick the browser linked to a platform. It only renders the state held by the
 * {@link BrowserPickerController} and forwards the user's actions to it.
 */
public class BrowserPickerDialog {

    private final Stage owner;
    private final String platformLabel;
    private final BrowserPickerController controller;

    private final ToggleGroup toggleGroup = new ToggleGroup();
    private final VBox detectedBox = new VBox(2);
    private final VBox customBox = new VBox(2);
    private final Label errorLabel = new Label();
    private final Button saveButton = new Button();
    private final Button unlinkButton = new Button();

    private Stage stage;

    /**
     * Creates the picker panel.
     * 
     * @param owner         - The window that owns the modal
     * @param platformLabel - The user-friendly name of the platform being configured
     * @param controller    - The state/controller of this selection session
     */
    public BrowserPickerDialog(Stage owner, String platformLabel, BrowserPickerController controller) {
        this.owner = owner;
        this.platformLabel = platformLabel;
        this.controller = controller;
    }

    /**
     * Shows the panel and blocks until it is closed. The outcome is read from the controller.
     */
    public void showAndWait() {
        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.WINDOW_MODAL);
        stage.setResizable(false);
        String header = msg.getString("preferences.auth.picker.header").replace("{0}", platformLabel);
        stage.setTitle(header);

        Label headerLabel = new Label(header);
        headerLabel.getStyleClass().add("browser-picker-header");
        Label hintLabel = new Label(msg.getString("preferences.auth.picker.hint"));
        hintLabel.getStyleClass().add("browser-picker-hint");
        hintLabel.setWrapText(true);

        VBox content = new VBox(14,
                section(msg.getString("preferences.auth.picker.detected"), detectedBox),
                customSection(msg));
        content.setPadding(new Insets(2, 2, 2, 2));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        errorLabel.getStyleClass().add("browser-picker-error");
        errorLabel.setWrapText(true);
        errorLabel.setManaged(false);

        VBox body = new VBox(10, headerLabel, hintLabel, scroll, errorLabel);
        body.setPadding(new Insets(16, 16, 12, 16));
        VBox.setVgrow(body, Priority.ALWAYS);

        VBox root = new VBox(body, buildFooter(msg));
        root.getStyleClass().add("browser-picker-root");

        Scene scene = new Scene(root, 460, 540);
        var css = BrowserPickerDialog.class.getResource("/styles/auth-picker.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        DialogUtils.applyTheme(scene);
        stage.setScene(scene);
        stage.setOnShown(e -> DialogUtils.centerDialog(owner, stage));

        render(msg);
        stage.showAndWait();
    }

    /**
     * Creates a section with a title and a list of items.
     * 
     * @param title - The title of the section
     * @param list - The VBox containing the list of items for the section
     * @return A VBox representing the complete section with the title and list of items
     */
    private VBox section(String title, VBox list) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("browser-picker-section-title");
        VBox section = new VBox(6, titleLabel, list);
        section.getStyleClass().add("browser-picker-section");
        return section;
    }

    /**
     * Creates a custom section for adding custom browsers.
     * 
     * @param msg - The resource bundle containing localized messages
     * @return A VBox representing the custom section with an add button
     */
    private VBox customSection(ResourceBundle msg) {
        Button addButton = new Button(msg.getString("preferences.auth.picker.add"), new FontIcon("fas-plus"));
        addButton.setOnAction(e -> addCustomBrowser(msg));
        VBox section = section(msg.getString("preferences.auth.picker.custom"), customBox);
        section.getChildren().add(addButton);
        return section;
    }

    /**
     * Builds the footer section of the browser picker dialog, including the unlink, cancel, and save buttons.
     * 
     * @param msg - The resource bundle containing localized messages
     * @return An HBox representing the footer section with the action buttons
     */
    private HBox buildFooter(ResourceBundle msg) {
        unlinkButton.setText(msg.getString("preferences.auth.picker.unlink"));
        unlinkButton.setGraphic(new FontIcon("fas-unlink"));
        unlinkButton.setDisable(!controller.canUnlink());
        unlinkButton.setOnAction(e -> {
            controller.unlink();
            stage.close();
        });

        Button cancelButton = new Button(msg.getString("preferences.cancel"));
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(e -> stage.close());

        saveButton.setText(msg.getString("preferences.auth.picker.save"));
        saveButton.setDefaultButton(true);
        saveButton.setOnAction(e -> {
            controller.save();
            stage.close();
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox footer = new HBox(8, unlinkButton, spacer, cancelButton, saveButton);
        footer.setAlignment(Pos.CENTER_LEFT);
        footer.getStyleClass().add("browser-picker-footer");
        return footer;
    }

    /**
     * Opens a directory chooser to add a custom browser and handles the result.
     * 
     * @param msg - The resource bundle containing localized messages
     */
    private void addCustomBrowser(ResourceBundle msg) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(msg.getString("preferences.auth.picker.chooser.title"));
        File home = new File(UserDirs.getUserHome());
        if (home.isDirectory()) {
            chooser.setInitialDirectory(home);
        }
        File directory = chooser.showDialog(stage);
        if (directory == null) {
            return;
        }
        AddResult result = controller.addCustomBrowser(directory.toPath());
        switch (result.status()) {
            case ADDED -> showError(null);
            case INVALID_PROFILE -> showError(msg.getString("preferences.auth.picker.error.invalid"));
            case DUPLICATE -> showError(msg.getString("preferences.auth.picker.error.duplicate"));
        }
        render(msg);
    }

    /**
     * Displays an error message in the dialog.
     * 
     * @param message - The error message to display, or null to hide the error
     */
    private void showError(String message) {
        boolean visible = message != null;
        errorLabel.setText(visible ? message : "");
        errorLabel.setManaged(visible);
    }

    /**
     * Renders the browser picker dialog, updating the detected and custom browser lists and the selected toggle.
     * 
     * @param msg - The resource bundle containing localized messages
     */
    private void render(ResourceBundle msg) {
        toggleGroup.getToggles().clear();
        detectedBox.getChildren().clear();
        customBox.getChildren().clear();

        List<BrowserProfile> detected = controller.detectedBrowsers();
        if (detected.isEmpty()) {
            detectedBox.getChildren().add(emptyLabel(msg.getString("preferences.auth.picker.detected.empty")));
        }
        for (BrowserProfile profile : detected) {
            detectedBox.getChildren().add(browserRow(profile, msg));
        }

        List<BrowserProfile> custom = controller.customBrowsers();
        if (custom.isEmpty()) {
            customBox.getChildren().add(emptyLabel(msg.getString("preferences.auth.picker.custom.empty")));
        }
        for (BrowserProfile profile : custom) {
            customBox.getChildren().add(customBrowserRow(profile, msg));
        }

        for (Toggle toggle : toggleGroup.getToggles()) {
            if (toggle.getUserData().equals(controller.selectedValue())) {
                toggleGroup.selectToggle(toggle);
            }
        }
        saveButton.setDisable(!controller.canSave());
    }

    /**
     * Creates a label to display when a browser list is empty.
     * 
     * @param text - The text to display in the empty label
     * @return A Label configured to indicate an empty browser list
     */
    private Label emptyLabel(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("browser-picker-empty");
        label.setWrapText(true);
        return label;
    }

    /**
     * Creates a radio button for the given browser profile.
     * 
     * @param profile - The browser profile for which to create the radio button
     * @param msg - The resource bundle containing localized messages
     * @return A RadioButton representing the browser profile
     */
    private RadioButton radioFor(BrowserProfile profile, ResourceBundle msg) {
        RadioButton radio = new RadioButton(AuthDialog.browserLabelFromValue(profile.value(), msg));
        radio.setToggleGroup(toggleGroup);
        radio.setUserData(profile.value());
        radio.setOnAction(e -> {
            controller.select(profile.value());
            showError(null);
            saveButton.setDisable(!controller.canSave());
        });
        return radio;
    }

    /**
     * Creates a row for the given browser profile, including its radio button.
     * 
     * @param profile - The browser profile for which to create the row
     * @param msg - The resource bundle containing localized messages
     * @return An HBox representing the browser row
     */
    private HBox browserRow(BrowserProfile profile, ResourceBundle msg) {
        HBox row = new HBox(radioFor(profile, msg));
        row.getStyleClass().add("browser-picker-row");
        return row;
    }

    /**
     * Creates a row for a custom browser profile, including its radio button, path label, and remove button.
     * 
     * @param profile - The custom browser profile for which to create the row
     * @param msg - The resource bundle containing localized messages
     * @return An HBox representing the custom browser row
     */
    private HBox customBrowserRow(BrowserProfile profile, ResourceBundle msg) {
        Label pathLabel = new Label(profile.directory().toString());
        pathLabel.getStyleClass().add("browser-picker-path");
        pathLabel.setTextOverrun(OverrunStyle.CENTER_ELLIPSIS);
        pathLabel.setMaxWidth(320);
        pathLabel.setTooltip(new Tooltip(profile.directory().toString()));

        Button removeButton = new Button();
        removeButton.setGraphic(new FontIcon("fas-trash-alt"));
        removeButton.getStyleClass().add("browser-picker-remove");
        removeButton.setTooltip(new Tooltip(msg.getString("preferences.auth.picker.remove")));
        removeButton.setOnAction(e -> {
            controller.removeCustomBrowser(profile.value());
            render(msg);
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(8, new VBox(1, radioFor(profile, msg), pathLabel), spacer, removeButton);
        row.getStyleClass().add("browser-picker-row");
        return row;
    }
}
