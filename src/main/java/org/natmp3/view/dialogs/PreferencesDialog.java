package org.natmp3.view.dialogs;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.DirectoryChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Consumer;

import org.natmp3.config.AppConfig;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.AuthSetupController;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.view.components.AuthSettingsPane;
import org.natmp3.view.components.ToolStatusRow;
import org.natmp3.view.utils.DialogUtils;

/**
 * PreferencesDialog manages download directory, UI language and authentication settings.
 */
public class PreferencesDialog {
    private static Stage openStage;

    private final Stage parentStage;
    private final Consumer<String> onDirectoryChanged;
    private final Consumer<String> onLanguageChanged;
    private final ToolPathService toolPathService;
    private final boolean forceAuthSetup;
    private final String focusAuthPlatform;
    private final AuthSetupController authController;
    private final AuthSettingsPane authPane;

    private String pendingDirectory;
    private String pendingLanguage;

    private ComboBox<String> languageComboBox;
    private TextField directoryField;

    private final List<Button> commitButtons = new ArrayList<>();

    /**
     * Supported language codes for the application.
     */
    private static final String[] SUPPORTED_LANGUAGE_CODES = {
            "en", "pt", "es", "fr", "de", "ja", "ru", "zh"
    };

    /**
     * Constructs the Preferences dialog.
     * 
     * @param parentStage        - Owner stage
     * @param initialDirectory   - Starting download directory
     * @param onDirectoryChanged - Callback on directory apply
     * @param onLanguageChanged  - Callback on language apply
     */
    public PreferencesDialog(Stage parentStage, String initialDirectory,
            Consumer<String> onDirectoryChanged, Consumer<String> onLanguageChanged,
            ToolPathService toolPathService) {
        this(parentStage, initialDirectory, onDirectoryChanged, onLanguageChanged,
                toolPathService, new PreferencesService(), false, null);
    }

    /**
     * Constructs the Preferences dialog with auth setup behavior controls.
     * 
     * @param parentStage        - Owner stage
     * @param initialDirectory   - Starting download directory
     * @param onDirectoryChanged - Callback on directory apply
     * @param onLanguageChanged  - Callback on language apply
     * @param toolPathService    - Service for tool path management
     * @param preferencesService - Service for preferences management
     * @param forceAuthSetup     - Whether to force authentication setup
     * @param focusAuthPlatform  - Platform key to focus on for authentication
     */
    public PreferencesDialog(Stage parentStage, String initialDirectory,
            Consumer<String> onDirectoryChanged, Consumer<String> onLanguageChanged,
            ToolPathService toolPathService,
            PreferencesService preferencesService,
            boolean forceAuthSetup,
            String focusAuthPlatform) {
        this.parentStage = parentStage;
        this.onDirectoryChanged = onDirectoryChanged;
        this.onLanguageChanged = onLanguageChanged;
        this.toolPathService = toolPathService;
        this.forceAuthSetup = forceAuthSetup;
        this.focusAuthPlatform = focusAuthPlatform;
        this.authController = new AuthSetupController(preferencesService);
        this.authPane = new AuthSettingsPane(parentStage, authController);

        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String curCode = msg.getLocale().getLanguage().toLowerCase();
        this.pendingDirectory = initialDirectory;
        this.pendingLanguage = isSupportedLanguage(curCode) ? curCode : "en";
    }

    /**
     * Checks whether a language code is one of the supported languages.
     * 
     * @param code - Lowercase language code
     * @return true if the application has translations for the language
     */
    private static boolean isSupportedLanguage(String code) {
        for (String supported : SUPPORTED_LANGUAGE_CODES) {
            if (supported.equals(code)) {
                return true;
            }
        }
        return false;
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
        languageComboBox.setPrefWidth(170);

        rebuildLanguageItems(messages);

        languageComboBox.setOnAction(e -> {
            int selectedIndex = languageComboBox.getSelectionModel().getSelectedIndex();
            pendingLanguage = languageCodeFromIndex(selectedIndex);
        });

        HBox languageBox = new HBox(2, languageComboBox);
        VBox container = new VBox(10, languageLabel, languageBox);
        container.getStyleClass().add("settings-box");
        container.setPadding(new Insets(24, 24, 24, 24));

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            languageLabel.setText(safeGet(newRes, "preferences.language", "Language:"));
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
        directoryField.setPrefWidth(250);

        Button browseButton = new Button(messages.getString("preferences.download.browse"));
        browseButton.setOnAction(event -> {
            DirectoryChooser chooser = new DirectoryChooser();
            chooser.setTitle(messages.getString("preferences.download.select"));
            File initial = new File(pendingDirectory != null ? pendingDirectory : AppConfig.DEFAULT_DOWNLOAD_DIR);
            if (initial.exists() && initial.isDirectory())
                chooser.setInitialDirectory(initial);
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
     * @return ScrollPane setup section
     */
    private ScrollPane createSetupBox(ResourceBundle messages) {
        Label setupLabel = new Label(messages.getString("preferences.tab.setup"));

        ToolStatusRow ffmpegRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.FFMPEG, toolPathService, parentStage);
        ToolStatusRow ytRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.YTDLP, toolPathService, parentStage);

        VBox setupBox = new VBox(10, setupLabel, ffmpegRow, ytRow);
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
        String deLabel = safeGet(messages, "preferences.language.de", "German");
        String enLabel = safeGet(messages, "preferences.language.en", "English");
        String esLabel = safeGet(messages, "preferences.language.es", "Spanish");
        String frLabel = safeGet(messages, "preferences.language.fr", "French");
        String jaLabel = safeGet(messages, "preferences.language.ja", "Japanese");
        String ptLabel = safeGet(messages, "preferences.language.pt", "Portuguese");
        String ruLabel = safeGet(messages, "preferences.language.ru", "Russian");
        String zhLabel = safeGet(messages, "preferences.language.zh", "Chinese");
        languageComboBox.getItems().setAll(enLabel, ptLabel, esLabel, frLabel, deLabel, jaLabel, ruLabel, zhLabel);
        selectLanguageByCode(pendingLanguage);
    }

    /**
     * Restores default pending values.
     */
    private void restoreDefaults() {
        pendingDirectory = AppConfig.DEFAULT_DOWNLOAD_DIR;

        // Detect system language and set pendingLanguage accordingly, defaulting to
        // English if unsupported
        String sysLang = Locale.getDefault().getLanguage().toLowerCase();
        pendingLanguage = isSupportedLanguage(sysLang) ? sysLang : "en";

        // Update UI components to reflect restored defaults
        if (directoryField != null) {
            directoryField.setText(pendingDirectory);
        }
        if (languageComboBox != null) {
            selectLanguageByCode(pendingLanguage);
        }
        authController.restoreDefaults();
        authPane.refresh();
    }

    /**
     * Safely retrieves a string from the resource bundle, returning a fallback if
     * the key is missing or the value is blank.
     * 
     * @param bundle   - Resource bundle to query
     * @param key      - Key to look up
     * @param fallback - Fallback string if key is missing or value is blank
     * @return The string from the bundle or the fallback
     */
    private String safeGet(ResourceBundle bundle, String key, String fallback) {
        try {
            if (bundle != null && bundle.containsKey(key)) {
                String value = bundle.getString(key);
                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    /**
     * Returns the language code corresponding to the given index in the supported
     * languages array.
     * 
     * @param index - Index of the language in the supported languages array
     * @return Language code (e.g., "en", "pt") or "en" if index is out of bounds
     */
    private String languageCodeFromIndex(int index) {
        if (index >= 0 && index < SUPPORTED_LANGUAGE_CODES.length) {
            return SUPPORTED_LANGUAGE_CODES[index];
        }
        return "en";
    }

    /**
     * Returns the index of the given language code in the supported languages
     * array, or 0 if not found.
     * 
     * @param code - Language code to look up (e.g., "en", "pt")
     * @return Index of the language code in the supported languages array, or 0 if
     *         not found
     */
    private int languageIndexFromCode(String code) {
        if (code == null) {
            return 0;
        }
        String normalized = code.toLowerCase();
        for (int i = 0; i < SUPPORTED_LANGUAGE_CODES.length; i++) {
            if (SUPPORTED_LANGUAGE_CODES[i].equals(normalized)) {
                return i;
            }
        }
        return 0;
    }

    /**
     * Selects the language in the combo box based on the given language code.
     * 
     * @param code - Language code to select (e.g., "en", "pt")
     */
    private void selectLanguageByCode(String code) {
        if (languageComboBox == null) {
            return;
        }
        languageComboBox.getSelectionModel().select(languageIndexFromCode(code));
    }

    /**
     * Applies pending changes.
     * 
     * @param showConfirmation - Whether to show a confirmation dialog after applying changes
     */
    private void applyChanges(boolean showConfirmation) {
        System.out.println("[PreferencesDialog] Saving preference changes");

        if (pendingDirectory != null && !pendingDirectory.isBlank() && onDirectoryChanged != null) {
            onDirectoryChanged.accept(pendingDirectory);
        }
        if (pendingLanguage != null && onLanguageChanged != null) {
            onLanguageChanged.accept(pendingLanguage);
        }
        authController.apply();

        System.out.println("[PreferencesDialog] Preference changes saved successfully");
        if (showConfirmation) {
            showPreferencesSavedDialog();
        }
    }

    /**
     * Shows a confirmation dialog indicating that preferences have been saved successfully.
     */
    private void showPreferencesSavedDialog() {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(messages.getString("preferences.saved.title"));
        alert.setHeaderText(messages.getString("preferences.saved.header"));
        alert.setContentText(messages.getString("preferences.saved.body"));
        if (parentStage != null) {
            alert.initOwner(parentStage);
        }
        alert.showAndWait();
    }

    /**
     * Shows the dialog.
     */
    public void show() {
        if (!forceAuthSetup && openStage != null && openStage.isShowing()) {
            openStage.toFront();
            openStage.requestFocus();
            return;
        }

        Stage settingsStage = new Stage();
        if (!forceAuthSetup) {
            openStage = settingsStage;
        }

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        settingsStage.setTitle(forceAuthSetup
                ? messages.getString("preferences.auth.required.title")
                : messages.getString("preferences.title"));
        settingsStage.setResizable(false);

        if (forceAuthSetup) {
            settingsStage.initModality(Modality.APPLICATION_MODAL);
            settingsStage.initStyle(StageStyle.UNDECORATED);
        }

        VBox generalBox = createLanguageBox(messages);
        VBox downloadsBox = createDownloadsBox(messages);
        ScrollPane setupScroll = createSetupBox(messages);
        ScrollPane authScroll = authPane.build();

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab generalTab = new Tab(messages.getString("preferences.tab.general"), generalBox);
        Tab downloadsTab = new Tab(messages.getString("preferences.tab.download"), downloadsBox);
        Tab setupTab = new Tab(messages.getString("preferences.tab.setup"), setupScroll);
        Tab authTab = new Tab(messages.getString("preferences.tab.auth"), authScroll);
        tabPane.getTabs().addAll(generalTab, downloadsTab, setupTab, authTab);
        if (forceAuthSetup || (focusAuthPlatform != null && !focusAuthPlatform.isBlank())) {
            tabPane.getSelectionModel().select(authTab);
        }
        Button restoreBtn = new Button(
                messages.containsKey("preferences.restore") ? messages.getString("preferences.restore")
                        : "Restore defaults");
        Button applyBtn = new Button(
                messages.containsKey("preferences.apply") ? messages.getString("preferences.apply") : "Apply");
        Button cancelBtn = new Button(
                messages.containsKey("preferences.cancel") ? messages.getString("preferences.cancel") : "Cancel");
        Button okBtn = new Button(messages.containsKey("preferences.ok") ? messages.getString("preferences.ok") : "OK");

        restoreBtn.setOnAction(e -> restoreDefaults());
        applyBtn.setOnAction(e -> applyChanges(true));
        cancelBtn.setOnAction(e -> {
            authController.cancelPending();
            settingsStage.close();
        });
        okBtn.setOnAction(e -> {
            applyChanges(false);
            settingsStage.close();
        });
        commitButtons.add(applyBtn);
        commitButtons.add(okBtn);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        ToolBar bottomBar;
        if (forceAuthSetup) {
            Button configureBtn = new Button(messages.getString("preferences.auth.required.configure"));
            Button skipBtn = new Button(messages.getString("preferences.auth.required.skip"));
            configureBtn.setOnAction(e -> {
                applyChanges(false);
                authController.completeSetup();
                settingsStage.close();
            });
            skipBtn.setOnAction(e -> {
                authController.skipSetup();
                settingsStage.close();
            });
            commitButtons.add(configureBtn);
            bottomBar = new ToolBar(spacer, skipBtn, configureBtn);
        } else {
            bottomBar = new ToolBar(restoreBtn, spacer, applyBtn, cancelBtn, okBtn);
        }
        authPane.setBusyListener(busy -> commitButtons.forEach(button -> button.setDisable(busy)));
        bottomBar.setPadding(new Insets(4, 8, 4, 8));
        VBox root = new VBox(tabPane, bottomBar);
        if (forceAuthSetup) {
            Label required = new Label(messages.getString("preferences.auth.required.body"));
            required.setWrapText(true);
            required.setPadding(new Insets(10, 12, 0, 12));
            root.getChildren().add(0, required);
        }
        tabPane.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(tabPane, Priority.ALWAYS);
        VBox.setVgrow(bottomBar, Priority.NEVER);
        bottomBar.setMinHeight(Region.USE_PREF_SIZE);
        bottomBar.setPrefHeight(Region.USE_COMPUTED_SIZE);
        bottomBar.setMaxHeight(Region.USE_PREF_SIZE);
        root.setPadding(Insets.EMPTY);
        Scene settingsScene = new Scene(root, 480, forceAuthSetup ? 230 : 300);
        if (forceAuthSetup) {
            settingsScene.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
                if (ev.getCode() == KeyCode.ESCAPE) {
                    ev.consume();
                }
            });
        }
        settingsStage.setScene(settingsScene);
        settingsStage.initOwner(parentStage);
        DialogUtils.centerDialog(parentStage, settingsStage);
        if (forceAuthSetup) {
            settingsStage.setOnCloseRequest(e -> e.consume());
        }

        settingsStage.setOnHiding(e -> authController.cancelPending());
        settingsStage.setOnHidden(e -> {
            if (openStage == settingsStage) {
                openStage = null;
            }
        });

        settingsStage.setOnShown(e -> {
            if (focusAuthPlatform != null) {
                authPane.focusPlatform(focusAuthPlatform);
            }
        });

        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            settingsStage.setTitle(forceAuthSetup
                    ? newRes.getString("preferences.auth.required.title")
                    : newRes.getString("preferences.title"));
            generalTab.setText(newRes.getString("preferences.tab.general"));
            downloadsTab.setText(newRes.getString("preferences.tab.download"));
            setupTab.setText(newRes.getString("preferences.tab.setup"));
            authTab.setText(newRes.getString("preferences.tab.auth"));
            restoreBtn.setText(newRes.containsKey("preferences.restore") ? newRes.getString("preferences.restore")
                    : "Restore defaults");
            applyBtn.setText(newRes.containsKey("preferences.apply") ? newRes.getString("preferences.apply") : "Apply");
            cancelBtn.setText(
                    newRes.containsKey("preferences.cancel") ? newRes.getString("preferences.cancel") : "Cancel");
            okBtn.setText(newRes.containsKey("preferences.ok") ? newRes.getString("preferences.ok") : "OK");
        });

        settingsStage.show();
    }
}
