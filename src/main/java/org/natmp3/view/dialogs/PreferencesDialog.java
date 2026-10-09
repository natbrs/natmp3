package org.natmp3.view.dialogs;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.paint.Color;
import javafx.stage.DirectoryChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.natmp3.config.AppConfig;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.services.preferences.AuthVerificationService;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.ChromiumDetector;
import org.natmp3.controller.services.validation.CookiesFileService;
import org.natmp3.controller.services.validation.ToolPathService;
// import org.natmp3.view.components.CookiesStatusRow;
import org.natmp3.view.components.ToolStatusRow;
import org.natmp3.view.utils.DialogUtils;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * PreferencesDialog manages download directory and UI language settings.
 */
public class PreferencesDialog {
    private static Stage openStage;

    private final Stage parentStage;
    private final Consumer<String> onDirectoryChanged;
    private final Consumer<String> onLanguageChanged;
    private final ToolPathService toolPathService;
    private final PreferencesService preferencesService;
    private final boolean forceAuthSetup;
    private final String focusAuthPlatform;

    private String pendingDirectory;
    private String pendingLanguage;
    private final Map<String, String> pendingAuthBrowsers = new LinkedHashMap<>();
    private final Map<String, ComboBox<String>> authCombos = new LinkedHashMap<>();
    private final Map<String, Label> authPlatformLabels = new LinkedHashMap<>();
    private final Map<String, StackPane> authStatusIcons = new LinkedHashMap<>();

    private final Map<String, EventHandler<ActionEvent>> comboHandlers = new HashMap<>();
    private final Map<String, String> pendingCookiesToSave = new HashMap<>();
    private final Map<String, String> validationTokens = new HashMap<>();
    private final Set<String> pendingCookiesToDelete = new HashSet<>();

    private Label authDescriptionLabel;
    private ComboBox<String> languageComboBox;
    private TextField directoryField;

    private Button applyBtn;

    /**
     * Supported language codes for the application.
     */
    private static final String[] SUPPORTED_LANGUAGE_CODES = {
            "en", "pt", "es", "fr", "de", "ja", "ru", "zh"
    };

    /**
     * Platform keys for authentication setup.
     */
    private static final String[] PLATFORM_KEYS = {
            "youtube", "tiktok", "vimeo", "soundcloud", "instagram", "facebook", "twitter"
    };

    /**
     * Represents the authentication status of a platform.
     */
    private enum AuthStatus {
        NONE,
        LOADING,
        AUTHENTICATED
    }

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
        this.preferencesService = preferencesService;
        this.forceAuthSetup = forceAuthSetup;
        this.focusAuthPlatform = focusAuthPlatform;

        ResourceBundle msg = LanguageConfig.getInstance().getResources();
        String curCode = msg.getLocale().getLanguage().toLowerCase();
        // Support only Portuguese, English, Spanish, French, German, Japanese, Russian,
        // and Chinese, default to English for others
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
        this.pendingAuthBrowsers.putAll(preferencesService.getPlatformBrowsers());
        ensureAuthDefaults();
    }

    /**
     * Ensures that all platform keys have a default browser value in
     * pendingAuthBrowsers.
     */
    private void ensureAuthDefaults() {
        for (String key : PLATFORM_KEYS) {
            pendingAuthBrowsers.putIfAbsent(key, PreferencesService.BROWSER_NONE);
        }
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
     * @return VBox setup section
     */
    private ScrollPane createSetupBox(ResourceBundle messages) {
        Label setupLabel = new Label(messages.getString("preferences.tab.setup"));

        ToolStatusRow ffmpegRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.FFMPEG, toolPathService, parentStage);
        ToolStatusRow ytRow = new ToolStatusRow(
                ToolStatusRow.ToolKind.YTDLP, toolPathService, parentStage);

        // CookiesStatusRow cookiesRow = new CookiesStatusRow(parentStage);
        VBox setupBox = new VBox(10, setupLabel, ffmpegRow, ytRow /* , cookiesRow */ );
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
     * Builds authentication settings box for platform browser selection.
     * 
     * @param messages - Resource bundle
     * @return VBox authentication section
     */
    private ScrollPane createAuthBox(ResourceBundle messages) {
        Label authLabel = new Label(messages.getString("preferences.tab.auth"));
        authDescriptionLabel = new Label(messages.getString("preferences.auth.description"));
        authDescriptionLabel.setWrapText(true);

        VBox rows = new VBox(8);
        authCombos.clear();
        authPlatformLabels.clear();
        authStatusIcons.clear();
        comboHandlers.clear();

        for (String key : PLATFORM_KEYS) {
            final String currentPlatformKey = key;
            Label platformLabel = new Label(AuthDialog.platformLabelFor(currentPlatformKey, messages));
            platformLabel.setMinWidth(110);

            ComboBox<String> browserCombo = new ComboBox<>();
            browserCombo.setPrefWidth(170);
            rebuildBrowserItems(browserCombo, messages, pendingAuthBrowsers.get(currentPlatformKey));

            FontIcon authCheckIcon = new FontIcon("fas-check-circle");
            ProgressIndicator authLoadingIndicator = new ProgressIndicator();
            StackPane authStatusIcon = new StackPane(authCheckIcon, authLoadingIndicator);
            authStatusIcon.setMinSize(16, 16);
            authStatusIcon.setPrefSize(16, 16);
            authStatusIcon.setMaxSize(16, 16);
            authStatusIcon.getStyleClass().add("auth-status-icon");
            authStatusIcons.put(currentPlatformKey, authStatusIcon);

            EventHandler<ActionEvent> comboHandler = new EventHandler<>() {
                @Override
                public void handle(ActionEvent e) {
                    String selectedLabel = browserCombo.getSelectionModel().getSelectedItem();
                    String browserValue = AuthDialog.browserValueFromLabel(selectedLabel, messages);

                    if (PreferencesService.BROWSER_NONE.equalsIgnoreCase(browserValue)) {
                        pendingAuthBrowsers.put(currentPlatformKey, PreferencesService.BROWSER_NONE);
                        pendingCookiesToDelete.add(currentPlatformKey);
                        pendingCookiesToSave.remove(currentPlatformKey);
                        setAuthStatus(currentPlatformKey, AuthStatus.NONE);
                        return;
                    }

                    String previousBrowser = pendingAuthBrowsers.getOrDefault(currentPlatformKey,
                            PreferencesService.BROWSER_NONE);

                    String currentToken = UUID.randomUUID().toString();
                    validationTokens.put(currentPlatformKey, currentToken);

                    browserCombo.setDisable(true);
                    setAuthStatus(currentPlatformKey, AuthStatus.LOADING);
                    if (applyBtn != null)
                        applyBtn.setDisable(true);
                    final EventHandler<ActionEvent> selfHandler = this;

                    File existingCookieFile = CookiesFileService.getCookieFile(currentPlatformKey);
                    boolean hasCookiesOnDisk = pendingCookiesToSave.containsKey(currentPlatformKey) ||
                            (existingCookieFile != null && existingCookieFile.exists()
                                    && existingCookieFile.length() > 0
                                    && !pendingCookiesToDelete.contains(currentPlatformKey));

                    // For Chromium browsers, a saved cookie file is only a valid fallback if it
                    boolean effectiveHasCookies = hasCookiesOnDisk;
                    if (ChromiumDetector.requiresManualCookieCheck(browserValue) && hasCookiesOnDisk) {
                        boolean sessionValid = pendingCookiesToSave.containsKey(currentPlatformKey)
                                ? CookiesFileService.hasLoggedInSessionCookiesFromContent(currentPlatformKey,
                                        pendingCookiesToSave.get(currentPlatformKey))
                                : CookiesFileService.hasLoggedInSessionCookies(currentPlatformKey,
                                        existingCookieFile.toPath());
                        if (!sessionValid) {
                            effectiveHasCookies = false;
                            System.out.println("[PreferencesDialog] Saved cookie file for " + currentPlatformKey
                                    + " has no valid session; requiring manual cookie insertion.");
                        }
                    }
                    final boolean hasExistingCookies = effectiveHasCookies;

                    AuthVerificationService.verifyBrowserAuth(currentPlatformKey, browserValue)
                            .thenAccept(result -> Platform.runLater(() -> {
                                if (!currentToken.equals(validationTokens.get(currentPlatformKey))) {
                                    return;
                                }
                                validationTokens.remove(currentPlatformKey);
                                browserCombo.setDisable(false);
                                if (applyBtn != null)
                                    applyBtn.setDisable(false);

                                System.out.println("[PreferencesDialog] Validation finished for: " + currentPlatformKey);
                                System.out.println("[PreferencesDialog] Result authenticated? " + result.authenticated());
                                System.out.println("[PreferencesDialog] Result message: " + result.message());
                                System.out.println("[PreferencesDialog] Has existing cookies? " + hasExistingCookies);

                                String pLabel = AuthDialog.platformLabelFor(currentPlatformKey, messages);

                                if (result.authenticated()) {
                                    setAuthStatus(currentPlatformKey, AuthStatus.AUTHENTICATED);
                                    pendingAuthBrowsers.put(currentPlatformKey, browserValue);
                                    pendingCookiesToDelete.add(currentPlatformKey);
                                    pendingCookiesToSave.remove(currentPlatformKey);
                                    AuthDialog.showAuthSuccessDialog(pLabel, selectedLabel);
                                } else if (hasExistingCookies) {
                                    if (applyBtn != null)
                                        applyBtn.setDisable(true);
                                    AuthVerificationService.verifySavedCookiesAuth(currentPlatformKey)
                                            .thenAccept(cookieResult -> Platform.runLater(() -> {
                                                if (cookieResult.authenticated()) {
                                                    setAuthStatus(currentPlatformKey, AuthStatus.AUTHENTICATED);
                                                    pendingAuthBrowsers.put(currentPlatformKey, browserValue);
                                                    pendingCookiesToDelete.remove(currentPlatformKey);
                                                    AuthDialog.showAuthSuccessDialog(pLabel, selectedLabel);
                                                } else {
                                                    setAuthStatus(currentPlatformKey, AuthStatus.NONE);
                                                    revertCombo(browserCombo, currentPlatformKey, previousBrowser,
                                                            messages, selfHandler);
                                                    AuthDialog.showAuthFailedDialog(pLabel, selectedLabel,
                                                            cookieResult.message());
                                                }
                                            }));
                                } else {
                                    handleManualCookieOrRevert(currentPlatformKey, browserValue, previousBrowser,
                                            selectedLabel, pLabel, browserCombo, selfHandler);
                                }
                            }));
                }
            };

            browserCombo.setOnAction(comboHandler);
            authCombos.put(currentPlatformKey, browserCombo);
            authPlatformLabels.put(currentPlatformKey, platformLabel);
            comboHandlers.put(currentPlatformKey, comboHandler);

            HBox row = new HBox(10, platformLabel, browserCombo, authStatusIcon);
            row.getStyleClass().add("setup-status-row");
            row.setAlignment(Pos.CENTER_LEFT);
            rows.getChildren().add(row);
        }
        validateConfiguredAuthStatus();
        VBox authBox = new VBox(10, authLabel, authDescriptionLabel, rows);
        authBox.getStyleClass().add("settings-box");
        authBox.setPadding(new Insets(24, 24, 24, 24));

        ScrollPane scroll = new ScrollPane(authBox);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPannable(true);

        return scroll;
    }

    /**
     * Validates the authentication status for all configured platforms and updates the UI accordingly.
     */
    private void validateConfiguredAuthStatus() {
        List<String> toValidate = new ArrayList<>();
        for (String platformKey : PLATFORM_KEYS) {
            String browser = pendingAuthBrowsers.get(platformKey);
            if (browser == null || browser.isBlank()
                    || PreferencesService.BROWSER_NONE.equalsIgnoreCase(browser)) {
                setAuthStatus(platformKey, AuthStatus.NONE);
                continue;
            }
            setAuthStatus(platformKey, AuthStatus.LOADING);
            toValidate.add(platformKey);
        }
        if (toValidate.isEmpty()) {
            return;
        }

        // Sequential with retries: parallel reads of the same browser cookie DB and transient 5xx cause false negatives
        Thread worker = new Thread(() -> {
            for (String platformKey : toValidate) {
                String browser = pendingAuthBrowsers.get(platformKey);
                boolean ok = false;
                for (int attempt = 0; attempt < 3 && !ok; attempt++) {
                    try {
                        var result = AuthVerificationService
                                .verifyBrowserAuthCached(platformKey, browser,TimeUnit.HOURS.toMillis(12)).join();
                        boolean retryable = result.retryable();
                        if (!result.authenticated()) {
                            result = AuthVerificationService.verifySavedCookiesAuth(platformKey).join();
                        }
                        ok = result.authenticated();
                        // A confirmed logged-out state will not change by retrying
                        if (!ok && !retryable) {
                            break;
                        }
                    } catch (Exception ignored) {
                    }
                }
                final boolean authenticated = ok;
                Platform.runLater(() -> setAuthStatus(platformKey,
                        authenticated ? AuthStatus.AUTHENTICATED : AuthStatus.NONE));
            }
        }, "auth-status-validation");
        worker.setDaemon(true);
        worker.start();
    }

    /**
     * Handles the case where manual cookie input is required or reverts the
     * selection to the previous browser.
     * 
     * @param currentPlatformKey - The key of the current platform.
     * @param browserValue       - The value of the selected browser.
     * @param previousBrowser    - The previously selected browser.
     * @param selectedLabel      - The label of the selected browser.
     * @param pLabel             - The label of the platform.
     * @param browserCombo       - The ComboBox for browser selection.
     * @param selfHandler        - The event handler for the ComboBox action.
     */
    private void handleManualCookieOrRevert(String currentPlatformKey, String browserValue, String previousBrowser,
            String selectedLabel, String pLabel, ComboBox<String> browserCombo, EventHandler<ActionEvent> selfHandler) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        if (ChromiumDetector.requiresManualCookieCheck(browserValue)) {
            setAuthStatus(currentPlatformKey, AuthStatus.LOADING);
            ChromiumWarningDialog.Choice choice = ChromiumWarningDialog.show(parentStage, selectedLabel, null);
            if (choice == ChromiumWarningDialog.Choice.INSERT_COOKIES) {
                setAuthStatus(currentPlatformKey, AuthStatus.LOADING);
                Optional<String> rawCookies = ManualCookieDialog.show(parentStage);
                if (rawCookies.isPresent() && !rawCookies.get().isBlank()) {
                    String cookiesContent = rawCookies.get();

                    // The pasted cookies must contain an actual logged-in session for the platform
                    boolean sessionValid = CookiesFileService.hasLoggedInSessionCookiesFromContent(currentPlatformKey, cookiesContent);
                    if (sessionValid && "tiktok".equalsIgnoreCase(currentPlatformKey)) {
                        String cookieHeader = formatCookieHeaderFromRaw(cookiesContent);
                        sessionValid = AuthVerificationService.checkTikTokPassportApi(cookieHeader);
                    }

                    if (!sessionValid) {
                        setAuthStatus(currentPlatformKey, AuthStatus.NONE);
                        revertCombo(browserCombo, currentPlatformKey, previousBrowser, messages, selfHandler);
                        String noSessionDetails = messages.containsKey("dialog.auth_failed.no_session")
                                ? messages.getString("dialog.auth_failed.no_session").replace("{0}", pLabel)
                                : "No active login session was detected in the provided cookies for " + pLabel + ".";
                        AuthDialog.showAuthFailedDialog(pLabel, selectedLabel, noSessionDetails);
                        return;
                    }

                    // Save the manually inserted cookies for later application
                    pendingCookiesToSave.put(currentPlatformKey, cookiesContent);
                    pendingCookiesToDelete.remove(currentPlatformKey);

                    pendingAuthBrowsers.put(currentPlatformKey, browserValue);
                    browserCombo.setOnAction(null);
                    rebuildBrowserItems(browserCombo, messages, browserValue);
                    browserCombo.setOnAction(selfHandler);
                    setAuthStatus(currentPlatformKey, AuthStatus.AUTHENTICATED);
                    AuthDialog.showAuthSuccessDialog(pLabel, selectedLabel);
                } else {
                    setAuthStatus(currentPlatformKey, AuthStatus.NONE);
                    revertCombo(browserCombo, currentPlatformKey, previousBrowser, messages, selfHandler);
                }
            } else {
                setAuthStatus(currentPlatformKey, AuthStatus.NONE);
                revertCombo(browserCombo, currentPlatformKey, previousBrowser, messages, selfHandler);
            }
        } else {
            setAuthStatus(currentPlatformKey, AuthStatus.NONE);
            revertCombo(browserCombo, currentPlatformKey, previousBrowser, messages, selfHandler);
            AuthDialog.showAuthFailedDialog(pLabel, selectedLabel, messages.getString("dialog.auth_failed.details"));
        }
    }

    /**
     * Sets the authentication status icon for the specified platform.
     * 
     * @param platformKey - The key identifying the platform
     * @param status - The authentication status to set
     */
    private void setAuthStatus(String platformKey, AuthStatus status) {
        StackPane statusPane = authStatusIcons.get(platformKey);
        if (statusPane == null) {
            return;
        }
        boolean visible = status != AuthStatus.NONE;
        statusPane.setVisible(visible);
        statusPane.setManaged(visible);
        FontIcon checkIcon = (FontIcon) statusPane.getChildren().get(0);
        ProgressIndicator loadingIndicator = (ProgressIndicator) statusPane.getChildren().get(1);
        checkIcon.getStyleClass().removeIf(style -> style.startsWith("status-"));
        switch (status) {
            case LOADING -> {
                checkIcon.setVisible(false);
                loadingIndicator.setVisible(true);
                loadingIndicator.setManaged(true);
            }
            case AUTHENTICATED -> {
                checkIcon.setVisible(true);
                checkIcon.setManaged(true);
                checkIcon.setIconColor(Color.web("#69c779"));
                checkIcon.getStyleClass().add("status-ok-icon");
                loadingIndicator.setVisible(false);
                loadingIndicator.setManaged(false);
            }
            case NONE -> {
                checkIcon.setVisible(false);
                checkIcon.setManaged(false);
                loadingIndicator.setVisible(false);
                loadingIndicator.setManaged(false);
            }
        }
    }

    /**
     * Rebuilds the items in the browser selection combo box based on the provided
     * resource
     * bundle and selects the item corresponding to the given selected value.
     * 
     * @param combo         - The ComboBox to rebuild
     * @param messages      - Resource bundle for labels
     * @param selectedValue - The currently selected browser value (e.g., "chrome",
     *                      "firefox")
     */
    private void rebuildBrowserItems(ComboBox<String> combo, ResourceBundle messages, String selectedValue) {
        String none = messages.getString("preferences.auth.browser.none");
        String chrome = messages.getString("preferences.auth.browser.chrome");
        String firefox = messages.getString("preferences.auth.browser.firefox");
        String safari = messages.getString("preferences.auth.browser.safari");
        String brave = messages.getString("preferences.auth.browser.brave");
        String edge = messages.getString("preferences.auth.browser.edge");

        combo.getItems().setAll(none, chrome, firefox, safari, brave, edge);
        combo.getSelectionModel().select(AuthDialog.browserLabelFromValue(selectedValue, messages));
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
        pendingAuthBrowsers.clear();
        for (String key : PLATFORM_KEYS) {
            pendingAuthBrowsers.put(key, PreferencesService.BROWSER_NONE);
        }

        // Detect system language and set pendingLanguage accordingly, defaulting to
        // English if unsupported
        Locale sys = Locale.getDefault();
        String sysLang = sys.getLanguage().toLowerCase();

        // Support only Portuguese, English, Spanish, French, German, Japanese, Russian,
        // and Chinese, default to English for others
        if (sysLang.equals("pt") ||
                sysLang.equals("de") ||
                sysLang.equals("en") ||
                sysLang.equals("es") ||
                sysLang.equals("fr") ||
                sysLang.equals("ja") ||
                sysLang.equals("ru") ||
                sysLang.equals("zh")) {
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
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        for (String key : PLATFORM_KEYS) {
            ComboBox<String> combo = authCombos.get(key);
            if (combo != null) {
                combo.getSelectionModel()
                        .select(AuthDialog.browserLabelFromValue(PreferencesService.BROWSER_NONE, messages));
            }
        }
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
        int idx = languageIndexFromCode(code);
        languageComboBox.getSelectionModel().select(idx);
    }

    /**
     * Cancels any pending authentication verifications and reverts the UI to the
     * last saved state.
     */
    private void cancelPendingVerifications() {
        if (validationTokens.isEmpty()) {
            return;
        }

        // Clear all pending validation tokens to prevent any further processing of
        // authentication results
        validationTokens.clear();
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Map<String, String> savedBrowsers = preferencesService.getPlatformBrowsers();

        for (String key : PLATFORM_KEYS) {
            ComboBox<String> combo = authCombos.get(key);
            if (combo != null) {
                combo.setDisable(false);

                // Revert the combo box selection to the last saved browser value for this
                // platform
                String originalBrowser = savedBrowsers.getOrDefault(key, PreferencesService.BROWSER_NONE);
                pendingAuthBrowsers.put(key, originalBrowser);

                EventHandler<ActionEvent> handler = comboHandlers.get(key);
                revertCombo(combo, key, originalBrowser, messages, handler);
            }
        }

        if (applyBtn != null) {
            applyBtn.setDisable(false);
        }
    }

    /**
     * Applies pending changes.
     * 
     * @param showConfirmation - Whether to show a confirmation dialog after applying changes
     */
    private void applyChanges(boolean showConfirmation) {
        validationTokens.clear();

        boolean directoryChanged = pendingDirectory != null && !pendingDirectory.isBlank();
        boolean languageChanged = pendingLanguage != null && !pendingLanguage.isBlank();
        boolean authChanged = !pendingCookiesToDelete.isEmpty() || !pendingCookiesToSave.isEmpty()
            || !pendingAuthBrowsers.isEmpty();
        System.out.println("[PreferencesDialog] Saving preference changes"
            + " | directory=" + directoryChanged
            + " | language=" + languageChanged
            + " | auth=" + authChanged);

        if (pendingDirectory != null && !pendingDirectory.isBlank() && onDirectoryChanged != null) {
            onDirectoryChanged.accept(pendingDirectory);
        }
        if (pendingLanguage != null && onLanguageChanged != null) {
            onLanguageChanged.accept(pendingLanguage);
        }

        for (String platformKey : pendingCookiesToDelete) {
            CookiesFileService.deleteCookies(platformKey);
        }
        for (Map.Entry<String, String> entry : pendingCookiesToSave.entrySet()) {
            CookiesFileService.saveCookies(entry.getKey(), entry.getValue());
        }

        pendingCookiesToDelete.clear();
        pendingCookiesToSave.clear();
        preferencesService.setPlatformBrowsers(new LinkedHashMap<>(pendingAuthBrowsers));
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
        ScrollPane authScroll = createAuthBox(messages);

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
        applyBtn = new Button(
                messages.containsKey("preferences.apply") ? messages.getString("preferences.apply") : "Apply");
        Button cancelBtn = new Button(
                messages.containsKey("preferences.cancel") ? messages.getString("preferences.cancel") : "Cancel");
        Button okBtn = new Button(messages.containsKey("preferences.ok") ? messages.getString("preferences.ok") : "OK");

        restoreBtn.setOnAction(e -> restoreDefaults());
        applyBtn.setOnAction(e -> applyChanges(true));
        cancelBtn.setOnAction(e -> {
            cancelPendingVerifications();
            settingsStage.close();
        });
        okBtn.setOnAction(e -> {
            applyChanges(false);
            settingsStage.close();
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        ToolBar bottomBar;
        if (forceAuthSetup) {
            Button configureBtn = new Button(messages.getString("preferences.auth.required.configure"));
            Button skipBtn = new Button(messages.getString("preferences.auth.required.skip"));
            configureBtn.setOnAction(e -> {
                applyChanges(false);
                preferencesService.markFirstRunAuthSetupCompleted();
                settingsStage.close();
            });
            skipBtn.setOnAction(e -> {
                cancelPendingVerifications();
                preferencesService.clearAuthBrowsersToNone();
                preferencesService.markFirstRunAuthSetupCompleted();
                settingsStage.close();
            });
            bottomBar = new ToolBar(spacer, skipBtn, configureBtn);
        } else {
            bottomBar = new ToolBar(restoreBtn, spacer, applyBtn, cancelBtn, okBtn);
        }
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
        Scene settingsScene = new Scene(root, 480, forceAuthSetup ? 230 : 250);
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

        settingsStage.setOnHiding(e -> cancelPendingVerifications());
        settingsStage.setOnHidden(e -> {
            if (openStage == settingsStage) {
                openStage = null;
            }
        });

        settingsStage.setOnShown(e -> {
            if (focusAuthPlatform != null && authCombos.containsKey(focusAuthPlatform)) {
                ComboBox<String> combo = authCombos.get(focusAuthPlatform);
                if (combo != null)
                    combo.requestFocus();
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

    /**
     * Reverts the selection of a ComboBox to a previous browser value and rebuilds
     * its items.
     * 
     * @param combo           - The ComboBox to revert
     * @param platformKey     - The key of the platform associated with the ComboBox
     * @param previousBrowser - The previous browser value to revert to
     * @param messages        - Resource bundle for labels
     * @param handler         - Event handler to reassign after rebuilding items
     */
    private void revertCombo(ComboBox<String> combo, String platformKey, String previousBrowser,
            ResourceBundle messages, EventHandler<ActionEvent> handler) {
        pendingAuthBrowsers.put(platformKey, previousBrowser);
        combo.setOnAction(null);
        rebuildBrowserItems(combo, messages, previousBrowser);
        combo.setOnAction(handler);
    }

    /**
     * Formats raw pasted cookie content (Netscape or Header format) into a standard Cookie header string.
     *
     * @param rawCookies - The raw cookie content
     * @return Formatted Cookie header string
     */
    private static String formatCookieHeaderFromRaw(String rawCookies) {
        if (rawCookies == null || rawCookies.isBlank()) return "";
        StringBuilder sb = new StringBuilder();
        for (String rawLine : rawCookies.split("\\R")) {
            String line = rawLine == null ? "" : rawLine.trim();
            if (line.isEmpty() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) {
                continue;
            }
            if (line.contains("\t")) {
                String[] parts = line.split("\t");
                if (parts.length >= 7) {
                    String name = parts[5].trim();
                    String val = parts[6].trim();
                    if (!name.isEmpty() && !val.isEmpty()) {
                        if (sb.length() > 0) sb.append("; ");
                        sb.append(name).append("=").append(val);
                    }
                }
            } else {
                for (String pair : line.split(";")) {
                    int eq = pair.indexOf('=');
                    if (eq > 0) {
                        String name = pair.substring(0, eq).trim();
                        int colon = name.indexOf(':');
                        if (colon >= 0) name = name.substring(colon + 1).trim();
                        String val = pair.substring(eq + 1).trim();
                        if (!name.isEmpty() && !val.isEmpty()) {
                            if (sb.length() > 0) sb.append("; ");
                            sb.append(name).append("=").append(val);
                        }
                    }
                }
            }
        }
        return sb.toString();
    }

    public static Stage getOpenStage() {
        return openStage;
    }
}