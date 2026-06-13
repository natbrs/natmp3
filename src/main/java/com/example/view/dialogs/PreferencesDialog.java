package com.example.view.dialogs;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import java.io.File;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Consumer;

import com.example.config.LanguageConfig;
import com.example.config.AppConfig;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import com.example.controller.services.validation.ToolPathService;
import com.example.view.components.ToolStatusRow;
import com.example.view.components.CookiesStatusRow;

/**
 * PreferencesDialog manages download directory and UI language settings.
 */
public class PreferencesDialog {
    private static Stage openStage;

    private final Stage parentStage;
    private final Consumer<String> onDirectoryChanged;
    private final Consumer<String> onLanguageChanged;
    private final ToolPathService toolPathService;      

    private String pendingDirectory;
    private String pendingLanguage;
    private ComboBox<String> languageComboBox;
    private TextField directoryField;

    /**
     * Constructs the Preferences dialog.
     * 
     * @param parentStage - Owner stage
     * @param initialDirectory - Starting download directory
     * @param onDirectoryChanged - Callback on directory apply
     * @param onLanguageChanged - Callback on language apply
     */
    public PreferencesDialog(Stage parentStage, String initialDirectory,
        Consumer<String> onDirectoryChanged, Consumer<String> onLanguageChanged,
        ToolPathService toolPathService) {                   
        this.parentStage = parentStage;
        this.onDirectoryChanged = onDirectoryChanged;
        this.onLanguageChanged = onLanguageChanged;
        this.toolPathService = toolPathService;                   

        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String curCode = "pt".equalsIgnoreCase(msg.getLocale().getLanguage()) ? "pt" : "en";
        this.pendingDirectory = initialDirectory;
        this.pendingLanguage = curCode;
    }

     /**
     * Builds language settings box.
     * 
     * @param messages - Resource bundle
     * @return VBox language section
     */
    private VBox createLanguageBox(ResourceBundle messages) {
        Label languageLabel = new Label(messages.getString("preferences.language"));
        languageComboBox = new ComboBox<>();

        rebuildLanguageItems(messages);

        languageComboBox.setOnAction(e -> {
            String sel = languageComboBox.getValue();
            if (sel == null) return;

            ResourceBundle msg = LanguageConfig.getInstance().getResources();
            String ptLabel = msg.getString("preferences.language.pt");

            pendingLanguage = sel.equals(ptLabel) ? "pt" : "en";
        });

        HBox languageBox = new HBox(2, languageComboBox);
        VBox container = new VBox(10, languageLabel, languageBox);
        container.getStyleClass().add("settings-box");
        container.setPadding(new Insets(24, 24, 24, 24));

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            languageLabel.setText(newRes.getString("preferences.language"));
            rebuildLanguageItems(newRes);
        });

        return container;
    }

        /**
     * Builds downloads settings box.
     * 
     * @param messages - Resource bundle
     * @return VBox downloads section
     */
    private VBox createDownloadsBox(ResourceBundle messages) {
        Label currentDirectoryLabel = new Label(messages.getString("preferences.download.current"));
        directoryField = new TextField(pendingDirectory);
        directoryField.setEditable(false);

        Button browseButton = new Button(messages.getString("preferences.download.browse"));
        browseButton.setOnAction(event -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(messages.getString("preferences.download.select"));
            File initial = new File(pendingDirectory != null ? pendingDirectory : AppConfig.DEFAULT_DOWNLOAD_DIR);
            if (initial.exists() && initial.isDirectory()) chooser.setInitialDirectory(initial);
            File sel = chooser.showDialog(parentStage);
            if (sel != null) {
                pendingDirectory = sel.getAbsolutePath();
                directoryField.setText(pendingDirectory);
            }
        });
        HBox directoryBox = new HBox(2, directoryField, browseButton);
        VBox downloadsBox = new VBox(10, currentDirectoryLabel, directoryBox);
        downloadsBox.getStyleClass().add("settings-box");
        downloadsBox.setPadding(new Insets(24, 24, 24, 24));

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            currentDirectoryLabel.setText(newRes.getString("preferences.download.current"));
            browseButton.setText(newRes.getString("preferences.download.browse"));
        });

        return downloadsBox;
    }

    /**
     * Builds setup settings box for tool paths and statuses.
     * 
     * @param messages - Resource bundle
     * @return VBox setup section
     */
    private ScrollPane createSetupBox(ResourceBundle messages) {
        Label setupLabel = new Label(messages.getString("preferences.tab.setup"));

        ToolStatusRow ffmpegRow = new ToolStatusRow(
            ToolStatusRow.ToolKind.FFMPEG, toolPathService, parentStage
        );
        ToolStatusRow ytRow = new ToolStatusRow(
            ToolStatusRow.ToolKind.YTDLP, toolPathService, parentStage
        );

        CookiesStatusRow cookiesRow = new CookiesStatusRow(parentStage);

        VBox setupBox = new VBox(10, setupLabel, ffmpegRow, ytRow, cookiesRow);
        setupBox.getStyleClass().add("settings-box");
        setupBox.setPadding(new Insets(24, 24, 24, 24));

        ScrollPane scroll = new ScrollPane(setupBox);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPannable(true);

        // Update label text when language changes
        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            setupLabel.setText(newRes.getString("preferences.tab.setup"));
        });

        return scroll;
    }

    /**
     * Rebuilds language combo box items and selects based on pending language.
     * 
     * @param messages - Resource bundle for labels
     */
    private void rebuildLanguageItems(ResourceBundle messages) {
        String enLabel = messages.getString("preferences.language.en");
        String ptLabel = messages.getString("preferences.language.pt");
        languageComboBox.getItems().setAll(enLabel, ptLabel);

        // Select according to pending language code
        if ("pt".equalsIgnoreCase(pendingLanguage)) {
            languageComboBox.setValue(ptLabel);
        } else {
            languageComboBox.setValue(enLabel);
        }
    }

    /**
     * Restores default pending values.
     */
    private void restoreDefaults() {
        pendingDirectory = AppConfig.DEFAULT_DOWNLOAD_DIR;
        Locale sys = Locale.getDefault();
        pendingLanguage = "pt".equalsIgnoreCase(sys.getLanguage()) ? "pt" : "en";
        if (directoryField != null) directoryField.setText(pendingDirectory);
        if (languageComboBox != null) {
            ResourceBundle msg = LanguageConfig.getInstance().getResources();
            String label = "pt".equalsIgnoreCase(pendingLanguage)
                ? msg.getString("preferences.language.pt")
                : msg.getString("preferences.language.en");
            languageComboBox.setValue(label);
        }
    }

    /**
     * Applies pending changes.
     */
    private void applyChanges() {
        if (pendingDirectory != null && !pendingDirectory.isBlank() && onDirectoryChanged != null) {
            onDirectoryChanged.accept(pendingDirectory);
        }
        if (pendingLanguage != null && onLanguageChanged != null) {
            onLanguageChanged.accept(pendingLanguage);
        }
    }

    /**
     * Centers child window.
     * 
     * @param owner - Owner stage
     * @param child - Child stage
     */
    private void centerWindow(Stage owner, Stage child) {
        child.initOwner(owner);
        child.setOnShown(ev -> {
            child.setX(owner.getX() + (owner.getWidth() - child.getWidth()) / 2);
            child.setY(owner.getY() + (owner.getHeight() - child.getHeight()) / 2);
        });
    }

    /**
     * Shows the dialog.
     */
    public void show() {
        if (openStage != null && openStage.isShowing()) {
            openStage.toFront();
            openStage.requestFocus();
            return;
        }

        Stage settingsStage = new Stage();
        openStage = settingsStage;

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        settingsStage.setTitle(messages.getString("preferences.title"));
        settingsStage.setResizable(false);

        VBox generalBox = createLanguageBox(messages);
        VBox downloadsBox = createDownloadsBox(messages);
        ScrollPane setupScroll = createSetupBox(messages);

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab generalTab = new Tab(messages.getString("preferences.tab.general"), generalBox);
        Tab downloadsTab = new Tab(messages.getString("preferences.tab.download"), downloadsBox);
        Tab setupTab = new Tab(messages.getString("preferences.tab.setup"), setupScroll);
        tabPane.getTabs().addAll(generalTab, downloadsTab, setupTab);

        Button restoreBtn = new Button(messages.containsKey("preferences.restore") ? messages.getString("preferences.restore") : "Restore defaults");
        Button applyBtn   = new Button(messages.containsKey("preferences.apply")   ? messages.getString("preferences.apply")   : "Apply");
        Button cancelBtn  = new Button(messages.containsKey("preferences.cancel")  ? messages.getString("preferences.cancel")  : "Cancel");
        Button okBtn      = new Button(messages.containsKey("preferences.ok")      ? messages.getString("preferences.ok")      : "OK");

        restoreBtn.setOnAction(e -> restoreDefaults());
        applyBtn.setOnAction(e -> applyChanges());
        cancelBtn.setOnAction(e -> settingsStage.close());
        okBtn.setOnAction(e -> { applyChanges(); settingsStage.close(); });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        ToolBar bottomBar = new ToolBar(restoreBtn, spacer, applyBtn, cancelBtn, okBtn);
        bottomBar.setPadding(new Insets(4, 8, 4, 8));

        VBox root = new VBox(tabPane, bottomBar);

        tabPane.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(tabPane, Priority.ALWAYS);
        VBox.setVgrow(bottomBar, Priority.NEVER);
        bottomBar.setMinHeight(Region.USE_PREF_SIZE);
        bottomBar.setPrefHeight(Region.USE_COMPUTED_SIZE);
        bottomBar.setMaxHeight(Region.USE_PREF_SIZE);
        root.setPadding(Insets.EMPTY);

        Scene settingsScene = new Scene(root, 480, 240);
        settingsStage.setScene(settingsScene);
        settingsStage.initOwner(parentStage);
        centerWindow(parentStage, settingsStage);
        settingsStage.setOnHidden(e -> {
            if (openStage == settingsStage) {
                openStage = null;
            }
        });

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            settingsStage.setTitle(newRes.getString("preferences.title"));
            generalTab.setText(newRes.getString("preferences.tab.general"));
            downloadsTab.setText(newRes.getString("preferences.tab.download"));
            setupTab.setText(newRes.getString("preferences.tab.setup"));
            restoreBtn.setText(newRes.containsKey("preferences.restore") ? newRes.getString("preferences.restore") : "Restore defaults");
            applyBtn.setText(newRes.containsKey("preferences.apply") ? newRes.getString("preferences.apply") : "Apply");
            cancelBtn.setText(newRes.containsKey("preferences.cancel") ? newRes.getString("preferences.cancel") : "Cancel");
            okBtn.setText(newRes.containsKey("preferences.ok") ? newRes.getString("preferences.ok") : "OK");
        });

        settingsStage.show();
    }
}