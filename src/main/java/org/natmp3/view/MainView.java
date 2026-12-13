package org.natmp3.view;

import org.natmp3.config.AppConfig;
import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.lifecycle.SingleInstanceGuard;
import org.natmp3.controller.services.preferences.AuthVerificationService;
import org.natmp3.controller.services.preferences.PreferencesService;
import org.natmp3.controller.services.validation.CookiesFileService;
import org.natmp3.controller.services.validation.ToolPathService;
import org.natmp3.view.build.LayoutBuilder;
import org.natmp3.view.build.MenuBarBuilder;
import org.natmp3.view.cells.ConversionCell;
import org.natmp3.view.components.InputArea;
import org.natmp3.view.components.UpdateControl;
import org.natmp3.view.dialogs.AuthDialog;
import org.natmp3.view.dialogs.PreferencesDialog;
import org.natmp3.view.handlers.MainViewHandler;
import org.natmp3.view.orchestrators.ViewComponent;
import org.natmp3.view.utils.AppIconProvider;
import org.natmp3.view.utils.AppInitial;
import org.natmp3.view.utils.ConversionNotifications;
import org.natmp3.view.utils.DialogUtils;
import org.natmp3.view.utils.ThemeManager;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.scene.Node;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/*
 * MainView class to set up and launch the main application window.
 */
public class MainView extends Application {
    private String downloadDirectory;
    private InputArea inputArea;
    private ViewComponent viewComponent;
    private MenuBarBuilder menuBarBuilder;
    private MainViewHandler eventHandler;
    private ToolPathService toolPathService;
    private PreferencesService preferencesService;
    private Scene mainScene;
    private SingleInstanceGuard instanceGuard;
    private boolean alreadyRunning;
    private boolean instanceLockFailed;
    private static final long SESSION_CHECK_INTERVAL_SECONDS = 60;
    private static final long FOCUS_RECHECK_MIN_MILLIS = TimeUnit.SECONDS.toMillis(15);
    private static final int FAILURES_BEFORE_UNLINK = 2;

    private final Map<String, Integer> consecutiveFailures = new ConcurrentHashMap<>();
    private long checkedAuthEditGeneration = -1;
    private final AtomicLong lastSessionCheckAt = new AtomicLong();

    /**
     * Scheduled executor service for periodic session checks.
     */
    private final ScheduledExecutorService sessionCheckScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "natmp3-session-checker");
        t.setDaemon(true);
        return t;
    });

    /**
     * Initializes the application and sets up the single instance guard.
     */
    @Override
    public void init() {
        try {
            Path directory = SingleInstanceGuard.userDirectory();
            Optional<SingleInstanceGuard> acquired = SingleInstanceGuard.acquire(directory);
            if (acquired.isEmpty()) {
                alreadyRunning = true;
                requestExistingInstanceActivation(directory);
                return;
            }
            instanceGuard = acquired.get();
            try {
                instanceGuard.startActivation(directory);
            } catch (IOException | SecurityException e) {
                System.err.println("[SingleInstance] Activation service unavailable: " + e.getMessage());
            }
        } catch (IOException | SecurityException e) {
            instanceLockFailed = true;
            System.err.println("[SingleInstance] Could not establish lock: " + e.getMessage());
        }
    }

    /**
     * Requests activation of an existing instance of the application.
     *
     * @param directory - The directory to use for the signal file
     */
    private void requestExistingInstanceActivation(Path directory) {
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                SingleInstanceGuard.requestActivation(directory);
                return;
            } catch (IOException | SecurityException e) {
                if (attempt == 4) {
                    System.err.println("[SingleInstance] Could not focus existing instance: " + e.getMessage());
                    return;
                }
                try {
                    Thread.sleep(150);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    System.err.println("[SingleInstance] Activation request interrupted");
                    return;
                }
            }
        }
    }

    /**
     * Start the application
     * 
     * @param primaryStage - The primary stage for this application
     */
    @Override
    public void start(Stage primaryStage) {
        if (alreadyRunning || instanceLockFailed) {
            LanguageConfig.getInstance().setLanguage(new PreferencesService().getAppLanguage());
            Alert alert = new Alert(alreadyRunning ? Alert.AlertType.WARNING : Alert.AlertType.ERROR);
            alert.setTitle(LanguageConfig.getInstance().getString("instance.title"));
            alert.setHeaderText(null);
            alert.setContentText(LanguageConfig.getInstance().getString(
                    alreadyRunning ? "instance.already_running" : "instance.lock_error"));
            alert.showAndWait();
            Platform.exit();
            return;
        }
        AppInitial.initialize(primaryStage);
        AppIconProvider.apply(primaryStage);
        AppIconProvider.installOnAllWindows();

        preferencesService = new PreferencesService();
        downloadDirectory = preferencesService.getDownloadDirectory();
        toolPathService = new ToolPathService();

        String savedLang = preferencesService.getAppLanguage();
        if (savedLang != null && !savedLang.isBlank()) {
            LanguageConfig.getInstance().setLanguage(savedLang);
        }

        initializeComponents(primaryStage);

        ConverterController converterController = new ConverterController(
                viewComponent.getHistoryListView(), this::setStatus, toolPathService);
        Runnable saveOnExit = () -> {
            sessionCheckScheduler.shutdownNow();
            converterController.saveConversionHistory();
        };
        converterController.setConversionResultListener(
                new ConversionNotifications(primaryStage, preferencesService, saveOnExit)::onResult);

        viewComponent = new ViewComponent(converterController, primaryStage, downloadDirectory,
                this::centerDialog, this::openPreferences, this::openAbout);
        viewComponent.initializeComponents(this::handlePasteUrlFromClipboard);
        viewComponent.getFooterBar().getFooter().getChildren().add(new UpdateControl(primaryStage, preferencesService));

        eventHandler = new MainViewHandler(inputArea, viewComponent);

        menuBarBuilder = new MenuBarBuilder(primaryStage, () -> downloadDirectory, this::handlePasteUrl,
                this::openPreferences, this::centerDialog, preferencesService);

        Scene scene = buildScene();
        this.mainScene = scene;

        if (preferencesService != null) {
            String savedTheme = preferencesService.getAppTheme();
            ThemeManager.getInstance().start(savedTheme);
            ThemeManager.getInstance().applyTo(mainScene);
        }

        primaryStage.setScene(scene);
        primaryStage.setMinWidth(AppConfig.WINDOW_WIDTH);
        primaryStage.setMinHeight(AppConfig.WINDOW_HEIGHT);

        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.V, KeyCombination.SHORTCUT_DOWN),
                this::handlePasteUrlFromClipboard);

        viewComponent.bindViewMenuCheckItems(
                menuBarBuilder.getShowFiltersItem(),
                menuBarBuilder.getShowCountersItem());

        eventHandler.setupConvertButton(primaryStage);

        AppInitial.setupCloseHandler(primaryStage, saveOnExit);

        AuthDialog.setAuthSettingsCallback(platform -> Platform.runLater(() -> openPreferencesAuth(platform)));

        primaryStage.show();
        instanceGuard.setActivationHandler(() -> Platform.runLater(() -> {
            if (!primaryStage.isShowing())
                primaryStage.show();
            primaryStage.setIconified(false);
            primaryStage.toFront();
            primaryStage.requestFocus();
        }));
        primaryStage.setMinWidth(primaryStage.getWidth());
        primaryStage.setMinHeight(primaryStage.getHeight());

        updateUILanguage();

        Platform.runLater(() -> {
            if (preferencesService != null && preferencesService.isFirstRunAuthSetupRequired()) {
                showInitialAuthPrompt(primaryStage);
            }

            startPeriodicSessionVerification(primaryStage);
        });
    }

    /**
     * Stops the application and releases resources, including the single instance
     * guard.
     */
    @Override
    public void stop() {
        sessionCheckScheduler.shutdownNow();
        if (instanceGuard != null) {
            try {
                instanceGuard.close();
            } catch (IOException e) {
                System.err.println("[SingleInstance] Could not release lock: " + e.getMessage());
            }
        }
    }

    /**
     * Starts periodic sequential verification of all configured platform
     * authentication sessions.
     * 
     * @param primaryStage - The primary stage of the application, used to attach
     *                     focus listeners for session re-checks.
     */
    private void startPeriodicSessionVerification(Stage primaryStage) {
        // Re-check when the user comes back to the app (e.g. after logging out in the
        // browser)
        primaryStage.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (isFocused && System.currentTimeMillis() - lastSessionCheckAt.get() > FOCUS_RECHECK_MIN_MILLIS) {
                sessionCheckScheduler.execute(this::verifyLinkedSessions);
            }
        });
        sessionCheckScheduler.scheduleWithFixedDelay(this::verifyLinkedSessions, 5, SESSION_CHECK_INTERVAL_SECONDS,
                TimeUnit.SECONDS);
    }

    /**
     * Verifies, one platform at a time, every linked platform session. Runs on the
     * single session-check thread.
     */
    private void verifyLinkedSessions() {
        lastSessionCheckAt.set(System.currentTimeMillis());
        if (preferencesService == null || PreferencesDialog.isAuthEditing())
            return;
        long generation = PreferencesDialog.authEditGeneration();
        if (checkedAuthEditGeneration != generation) {
            consecutiveFailures.clear();
            checkedAuthEditGeneration = generation;
        }
        Map<String, String> platformBrowsers = preferencesService.getPlatformBrowsers();
        if (platformBrowsers == null || platformBrowsers.isEmpty())
            return;

        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        for (Map.Entry<String, String> entry : platformBrowsers.entrySet()) {
            if (PreferencesDialog.isAuthEditing() || generation != PreferencesDialog.authEditGeneration())
                return;
            String platformKey = entry.getKey();
            String browser = entry.getValue();

            if (browser == null || browser.isBlank()
                    || PreferencesService.BROWSER_NONE.equalsIgnoreCase(browser.trim())) {
                continue;
            }
            if (!browser.equals(preferencesService.getPlatformBrowser(platformKey)))
                continue;

            try {
                var result = AuthVerificationService.verifyBrowserAuthFresh(platformKey, browser).get();

                if (PreferencesDialog.isAuthEditing() || generation != PreferencesDialog.authEditGeneration()
                        || !browser.equals(preferencesService.getPlatformBrowser(platformKey))) {
                    consecutiveFailures.remove(platformKey);
                    continue;
                }

                if (result.authenticated()) {
                    consecutiveFailures.remove(platformKey);
                } else if (result.retryable()) {
                    consecutiveFailures.remove(platformKey);
                    System.out.println("[MainView] Session check inconclusive for " + platformKey + ": "
                            + result.message());
                } else {
                    // A confirmed logout is only acted on twice in a row, to ignore browser
                    // cookie-write lag
                    int failures = consecutiveFailures.merge(platformKey, 1, Integer::sum);
                    System.out.println("[MainView] Session check failed for " + platformKey + " (" + failures
                            + "/" + FAILURES_BEFORE_UNLINK + "): " + result.message());
                    if (failures < FAILURES_BEFORE_UNLINK) {
                        continue;
                    }
                    consecutiveFailures.remove(platformKey);
                    // Automatically reset platform authentication to 'none' and clean up cookies
                    preferencesService.setPlatformBrowser(platformKey, PreferencesService.BROWSER_NONE);
                    CookiesFileService.deleteCookies(platformKey);
                    String platformLabel = AuthDialog.platformLabelFor(platformKey, messages);
                    String browserLabel = AuthDialog.browserLabelFromValue(browser, messages);
                    Platform.runLater(() -> {
                        AuthDialog.showAuthFailedDialog(platformLabel, browserLabel, result.message());
                    });
                    break;
                }
            } catch (Exception e) {
                System.err.println("[MainView] Session check failed for " + platformKey + ": " + e.getMessage());
            }
        }
    }

    /**
     * Shows an initial authentication prompt if required by user preferences.
     * 
     * @param primaryStage - The primary stage of the application.
     */
    private void showInitialAuthPrompt(Stage primaryStage) {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle(messages.getString("preferences.auth.required.title"));
        alert.setHeaderText(null);
        alert.setContentText(messages.getString("preferences.auth.required.body"));

        ButtonType configure = new ButtonType(
                messages.getString("preferences.auth.required.configure"),
                ButtonBar.ButtonData.OK_DONE);
        ButtonType skip = new ButtonType(
                messages.getString("preferences.auth.required.skip"),
                ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(configure, skip);

        alert.showAndWait().ifPresent(choice -> {
            CompletableFuture.runAsync(() -> {
                preferencesService.markFirstRunAuthSetupCompleted();
                if (choice != configure) {
                    preferencesService.clearAuthBrowsersToNone();
                }
            }).thenRunAsync(() -> {
                if (choice == configure) {
                    openPreferencesAuth("youtube");
                }
            }, Platform::runLater);
        });
    }

    /**
     * Initializes the main view components.
     * 
     * @param primaryStage - The primary stage of the application.
     */
    private void initializeComponents(Stage primaryStage) {
        inputArea = new InputArea();
        viewComponent = new ViewComponent(null, primaryStage, downloadDirectory, this::centerDialog,
                this::openPreferences, this::openAbout);
        viewComponent.initializeComponents(this::handlePasteUrlFromClipboard);
    }

    /**
     * Apply the selected theme to the main scene.
     * 
     * @param themeCode - "system", "dark" ou "light"
     */
    public void applyTheme(String themeCode) {
        ThemeManager.getInstance().setMode(themeCode);
    }

    /**
     * Builds and returns the main scene.
     * 
     * @return scene - The constructed main scene.
     */
    private Scene buildScene() {
        LayoutBuilder layoutBuilder = new LayoutBuilder(inputArea, viewComponent, menuBarBuilder);
        BorderPane root = layoutBuilder.buildMainLayout(this::handlePasteUrlFromClipboard);
        Scene scene = new Scene(root, AppConfig.WINDOW_WIDTH, AppConfig.WINDOW_HEIGHT);
        for (String css : AppConfig.CSS_FILES) {
            var url = getClass().getResource(css);
            if (url != null) {
                scene.getStylesheets().add(url.toExternalForm());
            } else {
                System.err.println("CSS not found: " + css);
            }
        }
        return scene;
    }

    /*
     * Opens the preferences dialog to change settings like download directory.
     */
    private void openPreferences() {
        PreferencesDialog preferencesDialog = new PreferencesDialog(
                (Stage) inputArea.getConvertButton().getScene().getWindow(),
                downloadDirectory,
                newDirectory -> {
                    downloadDirectory = newDirectory;
                    viewComponent.getConversionHandler().setDownloadDirectory(downloadDirectory);
                },
                this::applyLanguageCode,
                this::applyTheme,
                toolPathService,
                preferencesService,
                false,
                null);
        preferencesDialog.show();
    }

    /**
     * Opens the about dialog displaying application information.
     */
    private void openAbout() {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(messages.containsKey("dialog.about.title")
                ? messages.getString("dialog.about.title")
                : "About");
        alert.setHeaderText(messages.containsKey("dialog.about.header")
                ? messages.getString("dialog.about.header")
                : "NatMP3");
        alert.setContentText(DialogUtils.aboutContent(messages));
        Stage owner = mainScene != null && mainScene.getWindow() instanceof Stage s
                ? s
                : (Stage) inputArea.getConvertButton().getScene().getWindow();
        centerDialog(owner, alert);
        alert.showAndWait();
    }

    /**
     * Opens the preferences dialog for a specific platform to configure
     * authentication settings.
     * 
     * @param platformKey - The platform key for which to open the preferences
     *                    dialog.
     */
    private void openPreferencesAuth(String platformKey) {
        Stage owner = (Stage) inputArea.getConvertButton().getScene().getWindow();
        PreferencesDialog preferencesDialog = new PreferencesDialog(
                owner,
                downloadDirectory,
                newDirectory -> {
                    downloadDirectory = newDirectory;
                    viewComponent.getConversionHandler().setDownloadDirectory(downloadDirectory);
                },
                this::applyLanguageCode,
                this::applyTheme,
                toolPathService,
                preferencesService,
                false,
                platformKey);
        preferencesDialog.show();
    }

    /**
     * Applies the selected language code to the application and updates the UI
     * accordingly.
     * 
     * @param languageCode - The language code to apply (e.g., "en", "pt", "de").
     */
    private void applyLanguageCode(String languageCode) {
        LanguageConfig.getInstance().setLanguage(languageCode);
        updateUILanguage();
    }

    /*
     * Updates the UI language based on the selected language in preferences.
     */
    private void updateUILanguage() {
        ResourceBundle messages = LanguageConfig.getInstance().getResources();

        // Input area
        inputArea.getYoutubeUrlField().setPromptText(messages.getString("url.prompt"));
        inputArea.getConvertButton().setText(messages.getString("button.convert"));
        inputArea.getPasteUrlButton().setText(messages.getString("button.paste"));

        // Filter buttons
        if (viewComponent != null && viewComponent.getFilterBar() != null) {
            viewComponent.getFilterBar().updateLabels(messages);
        }
        // Menu items and context menus
        if (menuBarBuilder != null) {
            menuBarBuilder.updateMenuLabels(messages);
        }
        // Footer buttons and context menus
        if (viewComponent != null && viewComponent.getFooterBar() != null) {
            viewComponent.getFooterBar().updateLabels(messages);
        }
        // Cell context menus
        if (viewComponent != null && viewComponent.getHistoryListView() != null) {
            viewComponent.getHistoryListView().refresh();

            // Update context menus for existing cells
            for (Node node : viewComponent.getHistoryListView().lookupAll(".list-cell")) {
                if (node instanceof ConversionCell) {
                    ((ConversionCell) node).updateContextMenuLabels(messages);
                }
            }
        }
        // Refresh the ListView to update any text in cells that depends on the language
        if (viewComponent != null && viewComponent.getHistoryListView() != null) {
            ListView<ConversionEntry> listView = viewComponent.getHistoryListView();
            listView.refresh();
        }
    }

    /**
     * Handles pasting a URL into the input area and triggers conversion.
     * 
     * @param url - The YouTube URL to paste.
     */
    private void handlePasteUrl(String url) {
        inputArea.getYoutubeUrlField().setText(url);
        inputArea.getConvertButton().fire();
    }

    /*
     * Handles pasting URL from clipboard into the input area.
     */
    private void handlePasteUrlFromClipboard() {
        Clipboard clipboard = Clipboard.getSystemClipboard();
        if (clipboard.hasString()) {
            handlePasteUrl(clipboard.getString());
        }
    }

    /**
     * Centers a dialog on the primary stage.
     * 
     * @param owner  - The owner stage.
     * @param dialog - The dialog to center.
     */
    private void centerDialog(Stage owner, Dialog<?> dialog) {
        dialog.initOwner(owner);
        dialog.setOnShown(ev -> {
            dialog.setX(owner.getX() + (owner.getWidth() - dialog.getWidth()) / 2);
            dialog.setY(owner.getY() + (owner.getHeight() - dialog.getHeight()) / 2);
        });
    }

    /**
     * Sets the status message in the footer bar.
     * 
     * @param status - The status message to display.
     */
    public void setStatus(String status) {
        if (viewComponent != null && viewComponent.getFooterBar() != null) {
            Platform.runLater(() -> viewComponent.getFooterBar());
        }
    }

    /**
     * Main method to launch the application.
     * 
     * @param args - Command line arguments.
     */
    public static void main(String[] args) {
        launch(args);
    }
}