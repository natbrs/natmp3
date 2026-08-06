package org.natmp3.view.dialogs;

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

import org.natmp3.config.AppConfig;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.validation.ToolPathService;
// import org.natmp3.view.components.CookiesStatusRow;
import org.natmp3.view.components.ToolStatusRow;

import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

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

    private static final String[] SUPPORTED_LANGUAGE_CODES = {
        "en", "pt", "es", "fr", "de", "ja", "ru", "zh"
    };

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
        String curCode = msg.getLocale().getLanguage().toLowerCase();
        // Support only Portuguese, English, Spanish, French, German, Japanese, Russian, and Chinese, default to English for others
        if (!curCode.equals("pt") && 
            !curCode.equals("de") &&
            !curCode.equals("en") && 
            !curCode.equals("es") && 
            !curCode.equals("fr") && 
            !curCode.equals("ja") && 
            !curCode.equals("ru") && 
            !curCode.equals("zh")) {
            curCode = "en"; 
        }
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

        // CookiesStatusRow cookiesRow = new CookiesStatusRow(parentStage);

        VBox setupBox = new VBox(10, setupLabel, ffmpegRow, ytRow /*, cookiesRow */);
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
        
        // Detect system language and set pendingLanguage accordingly, defaulting to English if unsupported
        Locale sys = Locale.getDefault();
        String sysLang = sys.getLanguage().toLowerCase();
        
        // Support only Portuguese, English, Spanish, French, German, Japanese, Russian, and Chinese, default to English for others
        if (sysLang.equals("pt") || 
        sysLang.equals("de") ||
        sysLang.equals("en") || 
        sysLang.equals("es") || 
        sysLang.equals("fr") || 
        sysLang.equals("ja") || 
        sysLang.equals("ru") || 
        sysLang.equals("zh"))  {
            pendingLanguage = sysLang;
        } else {
            pendingLanguage = "en"; 
        }
        
        // Update UI components to reflect restored defaults
        if (directoryField != null) {
            directoryField.setText(pendingDirectory);
        }
        
        // Update language combo box selection based on pendingLanguage
        if (languageComboBox != null) {
            selectLanguageByCode(pendingLanguage);
        }
    }

    /**
     * Safely retrieves a string from the resource bundle, returning a fallback if the key is missing or the value is blank.
     *  
     * @param bundle - Resource bundle to query
     * @param key - Key to look up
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
        } catch (Exception ignored) {}
        return fallback;
    }

    /**
     * Returns the language code corresponding to the given index in the supported languages array.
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
     * Returns the index of the given language code in the supported languages array, or 0 if not found.
     * 
     * @param code - Language code to look up (e.g., "en", "pt")
     * @return Index of the language code in the supported languages array, or 0 if not found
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
        int idx = languageIndexFromCode(code);
        languageComboBox.getSelectionModel().select(idx);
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