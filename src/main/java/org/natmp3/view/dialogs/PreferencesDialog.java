package org.natmp3.view.dialogs;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.Alert.AlertType;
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
import javafx.stage.Window;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import org.kordamp.ikonli.javafx.FontIcon;
import org.natmp3.config.AppConfig;
import org.natmp3.config.LanguageConfig;
import org.natmp3.config.UserDirs;
import org.natmp3.controller.services.preferences.AuthSetupController;
import org.natmp3.controller.services.preferences.NotificationMode;
import org.natmp3.controller.services.preferences.PreferencesHelper;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.preferences.UpdateMode;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.view.components.AuthSettingsPane;
import org.natmp3.view.components.ToolStatusRow;
import org.natmp3.view.utils.DialogUtils;

/**
 * PreferencesDialog manages download directory, UI language and authentication
 * settings.
 */
public class PreferencesDialog {
    private static Stage openStage;
    private static volatile boolean authEditing;
    private static final AtomicLong authEditGeneration = new AtomicLong();

    /**
     * Marks the start of an authentication edit session.
     */
    public static void startAuthEditing() {
        authEditing = true;
        authEditGeneration.incrementAndGet();
    }

    /**
     * Rebuilds the update mode items in the update combo box based on the provided
     * resource bundle.
     *
     * @param messages the resource bundle containing localized strings
     */
    private void rebuildUpdateItems(ResourceBundle messages) {
        updateComboBox.getItems().setAll(messages.getString("preferences.update.manual"),
                messages.getString("preferences.update.auto"), messages.getString("preferences.update.disabled"));
        updateComboBox.getSelectionModel().select(pendingUpdateMode.ordinal());
    }

    /**
     * Marks the end of an authentication edit session.
     */
    public static void stopAuthEditing() {
        authEditing = false;
    }

    /**
     * Checks if an authentication edit session is currently active.
     * 
     * @return true if editing, false otherwise
     */
    public static boolean isAuthEditing() {
        return authEditing;
    }

    /**
     * Retrieves the current authentication edit generation.
     * 
     * @return the current auth edit generation
     */
    public static long authEditGeneration() {
        return authEditGeneration.get();
    }

    private final Stage parentStage;
    private final Consumer<String> onDirectoryChanged;
    private final Consumer<String> onLanguageChanged;
    private final Consumer<String> onThemeChanged;
    private final PreferencesService preferencesService;
    private Scene settingsScene;
    private final String originalLanguage;
    private final String originalTheme;
    private final String originalCloseBehavior;
    private final ToolPathService toolPathService;
    private final boolean forceAuthSetup;
    private final String focusAuthPlatform;
    private final AuthSetupController authController;
    private final AuthSettingsPane authPane;

    private ComboBox<String> languageComboBox;
    private ComboBox<String> themeComboBox;
    private ComboBox<String> closeBehaviorComboBox;
    private ComboBox<String> notificationComboBox;
    private ComboBox<String> updateComboBox;

    private final String originalDirectory;
    private String pendingDirectory;
    private String pendingLanguage;
    private String pendingTheme = "system";
    private String pendingCloseBehavior = "exit";
    private final NotificationMode originalNotificationMode;
    private NotificationMode pendingNotificationMode;
    private final UpdateMode originalUpdateMode;
    private UpdateMode pendingUpdateMode;

    private TextField directoryField;

    private boolean confirmedChanges = false;

    private final List<Button> commitButtons = new ArrayList<>();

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
            Consumer<String> onThemeChanged, ToolPathService toolPathService) {
        this(parentStage, initialDirectory, onDirectoryChanged, onLanguageChanged, onThemeChanged,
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
    public PreferencesDialog(Stage parentStage, String initialDirectory, Consumer<String> onDirectoryChanged,
            Consumer<String> onLanguageChanged, Consumer<String> onThemeChanged,
            ToolPathService toolPathService, PreferencesService preferencesService, boolean forceAuthSetup,
            String focusAuthPlatform) {
        this.parentStage = parentStage;
        this.onDirectoryChanged = onDirectoryChanged;
        this.onLanguageChanged = onLanguageChanged;
        this.onThemeChanged = onThemeChanged;
        this.toolPathService = toolPathService;
        this.preferencesService = preferencesService;
        this.forceAuthSetup = forceAuthSetup;
        this.focusAuthPlatform = focusAuthPlatform;
        this.authController = new AuthSetupController(preferencesService);
        this.authPane = new AuthSettingsPane(parentStage, authController);
        this.pendingDirectory = initialDirectory;
        String savedDir = preferencesService != null ? preferencesService.getDownloadDirectory() : initialDirectory;
        this.originalDirectory = (savedDir != null && !savedDir.isBlank()) ? savedDir : AppConfig.getDownloadDir();
        this.pendingDirectory = this.originalDirectory;
        String savedLang = preferencesService.getAppLanguage();
        this.originalLanguage = (savedLang != null && !savedLang.isBlank()) ? savedLang : "auto";
        this.pendingLanguage = this.originalLanguage;
        String savedTheme = preferencesService.getAppTheme();
        this.originalTheme = (savedTheme != null && !savedTheme.isBlank()) ? savedTheme : "system";
        this.pendingTheme = this.originalTheme;
        String savedClose = preferencesService.getCloseBehavior();
        this.originalCloseBehavior = (savedClose != null && !savedClose.isBlank()) ? savedClose : "exit";
        this.pendingCloseBehavior = this.originalCloseBehavior;
        this.originalNotificationMode = preferencesService.getNotificationMode();
        this.pendingNotificationMode = originalNotificationMode;
        this.originalUpdateMode = preferencesService.getUpdateMode();
        this.pendingUpdateMode = originalUpdateMode;
    }

    /**
     * Builds language settings box.
     * 
     * @param messages - Resource bundle
     * @return VBox language section
     */
    private VBox createGeneralBox(ResourceBundle messages) {
        // Language settings
        Label languageLabel = new Label(messages.getString("preferences.language"));
        languageComboBox = new ComboBox<>();
        languageComboBox.setPrefWidth(200);
        rebuildLanguageItems(messages);
        languageComboBox.setOnAction(e -> {
            int selectedIndex = languageComboBox.getSelectionModel().getSelectedIndex();
            pendingLanguage = PreferencesHelper.languageCodeFromIndex(selectedIndex);
        });
        HBox languageRow = new HBox(12, languageLabel, languageComboBox);
        languageRow.setAlignment(Pos.CENTER_LEFT);
        languageLabel.setMinWidth(110);

        // Theme settings
        Label themeLabel = new Label(PreferencesHelper.safeGet(messages, "preferences.theme", "Theme:"));
        themeComboBox = new ComboBox<>();
        themeComboBox.setPrefWidth(200);
        rebuildThemeItems(messages);
        themeComboBox.setOnAction(e -> {
            int selectedIndex = themeComboBox.getSelectionModel().getSelectedIndex();
            pendingTheme = PreferencesHelper.themeCodeFromIndex(selectedIndex);
        });
        HBox themeRow = new HBox(12, themeLabel, themeComboBox);
        themeRow.setAlignment(Pos.CENTER_LEFT);
        themeLabel.setMinWidth(110);

        // Close Behavior settings
        Label closeBehaviorLabel = new Label(
                PreferencesHelper.safeGet(messages, "preferences.close.behavior", "On Close:"));
        closeBehaviorComboBox = new ComboBox<>();
        closeBehaviorComboBox.setPrefWidth(200);
        rebuildCloseBehaviorItems(messages);
        closeBehaviorComboBox.setOnAction(e -> {
            int selectedIndex = closeBehaviorComboBox.getSelectionModel().getSelectedIndex();
            pendingCloseBehavior = switch (selectedIndex) {
                case 0 -> "tray";
                case 1 -> "prompt";
                default -> "exit";
            };
        });
        HBox closeBehaviorRow = new HBox(12, closeBehaviorLabel, closeBehaviorComboBox);
        closeBehaviorRow.setAlignment(Pos.CENTER_LEFT);
        closeBehaviorLabel.setMinWidth(110);

        Label notificationLabel = new Label(messages.getString("preferences.notifications"));
        notificationComboBox = new ComboBox<>();
        notificationComboBox.setPrefWidth(200);
        rebuildNotificationItems(messages);
        notificationComboBox.setOnAction(e -> {
            int index = notificationComboBox.getSelectionModel().getSelectedIndex();
            if (index >= 0)
                pendingNotificationMode = NotificationMode.values()[index];
        });
        HBox notificationRow = new HBox(12, notificationLabel, notificationComboBox);
        notificationRow.setAlignment(Pos.CENTER_LEFT);
        notificationLabel.setMinWidth(110);

        Label updateLabel = new Label(messages.getString("preferences.update"));
        updateComboBox = new ComboBox<>();
        updateComboBox.setPrefWidth(200);
        rebuildUpdateItems(messages);
        updateComboBox.setOnAction(e -> {
            int index = updateComboBox.getSelectionModel().getSelectedIndex();
            if (index >= 0)
                pendingUpdateMode = UpdateMode.values()[index];
        });
        HBox updateRow = new HBox(12, updateLabel, updateComboBox);
        updateRow.setAlignment(Pos.CENTER_LEFT);
        updateLabel.setMinWidth(110);

        boolean mac = UserDirs.isMac();
        VBox container = new VBox(mac ? 8 : 16, languageRow, themeRow, closeBehaviorRow, notificationRow, updateRow);
        Label notificationWarning = new Label();
        if (mac) {
            notificationWarning.setText(messages.getString("preferences.notifications.macos.warning"));
            FontIcon warningIcon = new FontIcon("fas-exclamation-circle");
            warningIcon.getStyleClass().add("notification-warning-icon");
            notificationWarning.setGraphic(warningIcon);
            notificationWarning.setGraphicTextGap(8);
            notificationWarning.setWrapText(true);
            notificationWarning.setMinHeight(Region.USE_PREF_SIZE);
            VBox.setMargin(notificationWarning, new Insets(4, 0, 0, 0));
            container.getChildren().add(notificationWarning);
        }
        container.getStyleClass().add("settings-box");
        if (mac) {
            container.getStyleClass().add("macos-general-settings");
        }
        container.setPadding(new Insets(24, 24, 24, 24));

        // Listen for changes in the language resources and update the UI accordingly
        LanguageConfig.getInstance().resourcesProperty().addListener((obs, oldRes, newRes) -> {
            languageLabel.setText(PreferencesHelper.safeGet(newRes, "preferences.language", "Language:"));
            themeLabel.setText(PreferencesHelper.safeGet(newRes, "preferences.theme", "Theme:"));
            closeBehaviorLabel.setText(PreferencesHelper.safeGet(newRes, "preferences.close.behavior", "On Close:"));
            notificationLabel.setText(newRes.getString("preferences.notifications"));
            updateLabel.setText(newRes.getString("preferences.update"));
            if (mac) {
                notificationWarning.setText(newRes.getString("preferences.notifications.macos.warning"));
            }
            rebuildLanguageItems(newRes);
            rebuildThemeItems(newRes);
            rebuildCloseBehaviorItems(newRes);
            rebuildNotificationItems(newRes);
            rebuildUpdateItems(newRes);
        });

        return container;
    }

    /**
     * Rebuilds notification combo box items and selects based on pending
     * notification mode.
     * 
     * @param messages - Resource bundle for labels
     */
    private void rebuildNotificationItems(ResourceBundle messages) {
        notificationComboBox.getItems().setAll(
                messages.getString("preferences.notifications.disabled"),
                messages.getString("preferences.notifications.always"),
                messages.getString("preferences.notifications.tray"));
        notificationComboBox.getSelectionModel().select(pendingNotificationMode.ordinal());
    }

    /**
     * Rebuilds theme combo box items and selects based on pending theme.
     * 
     * @param messages - Resource bundle for labels
     */
    private void rebuildThemeItems(ResourceBundle messages) {
        String systemLabel = PreferencesHelper.safeGet(messages, "preferences.theme.system", "Automatic (System)");
        String lightLabel = PreferencesHelper.safeGet(messages, "preferences.theme.light", "Light");
        String darkLabel = PreferencesHelper.safeGet(messages, "preferences.theme.dark", "Dark");

        themeComboBox.getItems().setAll(systemLabel, lightLabel, darkLabel);
        themeComboBox.getSelectionModel().select(PreferencesHelper.themeIndexFromCode(pendingTheme));
    }

    /**
     * Rebuilds close behavior combo box items.
     * 
     * @param messages - Resource bundle for labels
     */
    private void rebuildCloseBehaviorItems(ResourceBundle messages) {
        String trayLabel = PreferencesHelper.safeGet(messages, "preferences.close.tray", "Minimize to tray");
        String promptLabel = PreferencesHelper.safeGet(messages, "preferences.close.prompt", "Ask every time");
        String exitLabel = PreferencesHelper.safeGet(messages, "preferences.close.exit", "Exit application");
        closeBehaviorComboBox.getItems().setAll(trayLabel, promptLabel, exitLabel);

        int index = switch (pendingCloseBehavior) {
            case "tray" -> 0;
            case "prompt" -> 1;
            default -> 2;
        };
        closeBehaviorComboBox.getSelectionModel().select(index);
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

        ToolStatusRow ffprobeRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.FFPROBE, toolPathService, parentStage);
        ToolStatusRow ffmpegRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.FFMPEG, toolPathService, parentStage, ffprobeRow::refresh);
        ToolStatusRow ytRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.YTDLP, toolPathService, parentStage);
        ToolStatusRow denoRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.DENO, toolPathService, parentStage);

        VBox setupBox = new VBox(10, ffmpegRow, ffprobeRow, ytRow, denoRow);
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
        String autoLabel = PreferencesHelper.safeGet(messages, "preferences.language.auto", "Automatic (System)");
        String deLabel = safeGet(messages, "preferences.language.de", "German");
        String enLabel = safeGet(messages, "preferences.language.en", "English");
        String esLabel = safeGet(messages, "preferences.language.es", "Spanish");
        String frLabel = safeGet(messages, "preferences.language.fr", "French");
        String jaLabel = safeGet(messages, "preferences.language.ja", "Japanese");
        String ptLabel = safeGet(messages, "preferences.language.pt", "Portuguese");
        String ruLabel = safeGet(messages, "preferences.language.ru", "Russian");
        String zhLabel = safeGet(messages, "preferences.language.zh", "Chinese");
        languageComboBox.getItems().setAll(autoLabel, enLabel, ptLabel, esLabel, frLabel, deLabel, jaLabel, ruLabel,
                zhLabel);
        languageComboBox.getSelectionModel().select(PreferencesHelper.languageIndexFromCode(pendingLanguage));
    }

    /**
     * Restores default pending values.
     */
    private void restoreDefaults() {
        pendingDirectory = AppConfig.getDownloadDir();
        pendingLanguage = "auto";
        pendingTheme = "system";
        pendingCloseBehavior = "exit";
        pendingNotificationMode = NotificationMode.DISABLED;
        pendingUpdateMode = UpdateMode.MANUAL;

        // Update UI components to reflect restored defaults
        if (directoryField != null) {
            directoryField.setText(pendingDirectory);
        }
        if (languageComboBox != null) {
            languageComboBox.getSelectionModel().select(PreferencesHelper.languageIndexFromCode(pendingLanguage));
        }
        if (themeComboBox != null) {
            themeComboBox.getSelectionModel().select(PreferencesHelper.themeIndexFromCode(pendingTheme));
        }
        if (closeBehaviorComboBox != null) {
            closeBehaviorComboBox.getSelectionModel().select(2);
        }
        if (notificationComboBox != null) {
            notificationComboBox.getSelectionModel().select(NotificationMode.DISABLED.ordinal());
        }
        if (updateComboBox != null) {
            updateComboBox.getSelectionModel().select(UpdateMode.MANUAL.ordinal());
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
     * Applies pending changes.
     * 
     * @param showConfirmation - Whether to show a confirmation dialog after
     *                         applying changes
     */
    private boolean applyChanges(boolean showConfirmation) {
        System.out.println("[PreferencesDialog] Saving preference changes");
        try {
            authController.apply();
        } catch (IllegalStateException e) {
            Alert alert = new Alert(AlertType.ERROR);
            alert.initOwner(settingsScene.getWindow());
            alert.setHeaderText(null);
            alert.setContentText(e.getMessage());
            alert.showAndWait();
            return false;
        }
        if (pendingDirectory != null && !pendingDirectory.isBlank()) {
            if (preferencesService != null) {
                preferencesService.setDownloadDirectory(pendingDirectory);
            }
            if (onDirectoryChanged != null) {
                onDirectoryChanged.accept(pendingDirectory);
            }
        }
        if (pendingDirectory != null && !pendingDirectory.isBlank() && onDirectoryChanged != null) {
            onDirectoryChanged.accept(pendingDirectory);
        }
        if (pendingLanguage != null && onLanguageChanged != null) {
            onLanguageChanged.accept(pendingLanguage);
            if (preferencesService != null) {
                preferencesService.setAppLanguage(pendingLanguage);
            }
        }
        if (pendingTheme != null && onThemeChanged != null) {
            onThemeChanged.accept(pendingTheme);
            if (preferencesService != null) {
                preferencesService.setAppTheme(pendingTheme);
            }
            DialogUtils.applyTheme(settingsScene);
        }
        if (pendingCloseBehavior != null && preferencesService != null) {
            preferencesService.setCloseBehavior(pendingCloseBehavior);
        }
        preferencesService.setNotificationMode(pendingNotificationMode);
        preferencesService.setUpdateMode(pendingUpdateMode);
        System.out.println("[PreferencesDialog] Preference changes saved successfully");
        if (showConfirmation) {
            showPreferencesSavedDialog();
        }
        return true;
    }

    /**
     * Shows a confirmation dialog indicating that preferences have been saved
     * successfully.
     */
    private void showPreferencesSavedDialog() {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(messages.getString("preferences.saved.title"));
        alert.setHeaderText(messages.getString("preferences.saved.header"));
        alert.setContentText(messages.getString("preferences.saved.body"));

        Window owner = settingsScene != null && settingsScene.getWindow() != null
                ? settingsScene.getWindow()
                : parentStage;
        if (owner != null) {
            alert.initOwner(owner);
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
        authEditing = true;
        authEditGeneration.incrementAndGet();
        if (!forceAuthSetup) {
            openStage = settingsStage;
        }

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        settingsStage.setTitle(forceAuthSetup
                ? messages.getString("preferences.auth.required.title")
                : messages.getString("preferences.title"));
        settingsStage.setResizable(false);
        settingsStage.initModality(forceAuthSetup ? Modality.APPLICATION_MODAL : Modality.WINDOW_MODAL);
        if (forceAuthSetup) {
            settingsStage.initStyle(StageStyle.UNDECORATED);
        }

        VBox generalBox = createGeneralBox(messages);
        VBox downloadsBox = createDownloadsBox(messages);
        ScrollPane setupScroll = createSetupBox(messages);
        ScrollPane authScroll = authPane.build();

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab generalTab = new Tab(messages.getString("preferences.tab.general"), generalBox);
        ScrollPane generalScroll = new ScrollPane(generalBox);
        generalScroll.setFitToWidth(true);
        generalScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        generalScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        generalTab.setContent(generalScroll);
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
        Button okBtn = new Button(
                messages.containsKey("preferences.ok") ? messages.getString("preferences.ok") : "OK");

        restoreBtn.setOnAction(e -> restoreDefaults());
        applyBtn.setOnAction(e -> applyChanges(true));

        cancelBtn.setOnAction(e -> {
            if (onDirectoryChanged != null) {
                onDirectoryChanged.accept(originalDirectory);
            }
            if (preferencesService != null) {
                preferencesService.setDownloadDirectory(originalDirectory);
            }
            if (onLanguageChanged != null) {
                onLanguageChanged.accept(originalLanguage);
            }
            if (preferencesService != null) {
                preferencesService.setAppLanguage(originalLanguage);
            }
            if (onThemeChanged != null) {
                onThemeChanged.accept(originalTheme);
                preferencesService.setAppTheme(originalTheme);
                DialogUtils.applyTheme(settingsScene);
            }
            if (preferencesService != null) {
                preferencesService.setCloseBehavior(originalCloseBehavior);
                preferencesService.setNotificationMode(originalNotificationMode);
                preferencesService.setUpdateMode(originalUpdateMode);
            }
            authController.restoreOriginal();
            settingsStage.close();
        });

        okBtn.setOnAction(e -> {
            if (applyChanges(false)) {
                confirmedChanges = true;
                settingsStage.close();
            }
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
                if (applyChanges(false)) {
                    confirmedChanges = true;
                    authController.completeSetup();
                    settingsStage.close();
                }
            });
            skipBtn.setOnAction(e -> {
                confirmedChanges = true;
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

        settingsScene = new Scene(root, 480, forceAuthSetup ? 230 : 300);
        DialogUtils.applyTheme(settingsScene);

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

        settingsStage.setOnHiding(e -> {
            authPane.stop();
            if (!confirmedChanges) {
                if (onDirectoryChanged != null) {
                    onDirectoryChanged.accept(originalDirectory);
                }
                if (preferencesService != null) {
                    preferencesService.setDownloadDirectory(originalDirectory);
                }
                if (onLanguageChanged != null) {
                    onLanguageChanged.accept(originalLanguage);
                }
                if (onThemeChanged != null) {
                    onThemeChanged.accept(originalTheme);
                    if (preferencesService != null) {
                        preferencesService.setAppTheme(originalTheme);
                    }
                }
                if (preferencesService != null) {
                    preferencesService.setCloseBehavior(originalCloseBehavior);
                    preferencesService.setNotificationMode(originalNotificationMode);
                    preferencesService.setUpdateMode(originalUpdateMode);
                }
                authController.restoreOriginal();
            } else {
                authController.cancelPending();
            }
        });

        settingsStage.setOnHidden(e -> {
            authEditGeneration.incrementAndGet();
            authEditing = false;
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
            applyBtn.setText(
                    newRes.containsKey("preferences.apply") ? newRes.getString("preferences.apply") : "Apply");
            cancelBtn.setText(
                    newRes.containsKey("preferences.cancel") ? newRes.getString("preferences.cancel") : "Cancel");
            okBtn.setText(newRes.containsKey("preferences.ok") ? newRes.getString("preferences.ok") : "OK");
        });

        settingsStage.show();
    }
}
