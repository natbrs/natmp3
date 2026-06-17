package com.example.view;

import com.example.config.AppConfig;
import com.example.config.LanguageConfig;
import com.example.controller.ConverterController;
import com.example.controller.models.ConversionEntry;
import com.example.controller.services.validation.ToolPathService;
import com.example.view.components.InputArea;
import com.example.view.orchestrators.ViewComponent;
import com.example.view.build.MenuBarBuilder;
import com.example.view.build.LayoutBuilder;
import com.example.view.handlers.MainViewHandler;
import com.example.view.utils.AppInitial;
import com.example.view.dialogs.PreferencesDialog;
import com.example.view.cells.ConversionCell;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.ListView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.scene.Node;

import java.util.Locale;
import java.util.ResourceBundle;

/*
 * MainView class to set up and launch the main application window.
 */
public class MainView extends Application {
    private String downloadDirectory = AppConfig.DEFAULT_DOWNLOAD_DIR;
    private InputArea inputArea;
    private ViewComponent viewComponent;
    private MenuBarBuilder menuBarBuilder;
    private MainViewHandler eventHandler;
    private ToolPathService toolPathService;

    /**
     * Start the application
     * 
     * @param primaryStage - The primary stage for this application
     */
    @Override
    public void start(Stage primaryStage) {
        AppInitial.initialize(primaryStage);
        initializeComponents(primaryStage);
        ConverterController converterController = createControllerWithListView(primaryStage);

        Scene scene = buildScene();
        primaryStage.setScene(scene);

        scene.getAccelerators().put(
            new KeyCodeCombination(KeyCode.V, KeyCombination.SHORTCUT_DOWN),
            this::handlePasteUrlFromClipboard
        );

        // Bind menu items to view component check items
        viewComponent.bindViewMenuCheckItems(
            menuBarBuilder.getShowFiltersItem(),
            menuBarBuilder.getShowCountersItem()
        );

        eventHandler.setupConvertButton(primaryStage);
        AppInitial.setupCloseHandler(primaryStage, converterController::saveConversionHistory);
        primaryStage.show();
    }
    
    /**
     * Initializes the main view components.
     * 
     * @param primaryStage - The primary stage of the application.
     */
    private void initializeComponents(Stage primaryStage) {
        inputArea = new InputArea();
        toolPathService = new ToolPathService();
        
        viewComponent = new ViewComponent(null, primaryStage, downloadDirectory, 
        this::centerDialog, this::openPreferences);
        viewComponent.initializeComponents(this::handlePasteUrlFromClipboard);
        
        menuBarBuilder = new MenuBarBuilder(primaryStage, downloadDirectory, 
        this::handlePasteUrl, this::openPreferences, this::centerDialog);
        
        eventHandler = new MainViewHandler(inputArea, viewComponent);
    }
    
    /**
     * Creates the ConverterController with the correct ListView from ViewComponent.
     * 
     * @param primaryStage - The primary stage of the application.
     * @return ConverterController - The created controller.
     */
    private ConverterController createControllerWithListView(Stage primaryStage) {
        ConverterController controller = new ConverterController(
            viewComponent.getHistoryListView(), this::setStatus
        );
        
        // Recreate ViewComponent with real controller
        viewComponent = new ViewComponent(controller, primaryStage, downloadDirectory, 
                                        this::centerDialog, this::openPreferences);
        viewComponent.initializeComponents(this::handlePasteUrlFromClipboard);
        
        // Recreate eventHandler with updated viewComponent
        eventHandler = new MainViewHandler(inputArea, viewComponent);
        
        return controller;
    }
    
    /**
     * Builds and returns the main scene.
     * 
     * @return Scene - The constructed main scene.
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
            languageCode -> {
                if ("pt".equalsIgnoreCase(languageCode)) {
                    LanguageConfig.getInstance().setLanguage(new Locale("pt", "BR"));
                } else if ("de".equalsIgnoreCase(languageCode)) {
                    LanguageConfig.getInstance().setLanguage(new Locale("de", "DE"));
                } else if ("es".equalsIgnoreCase(languageCode)) {
                    LanguageConfig.getInstance().setLanguage(new Locale("es", "ES"));
                } else if ("fr".equalsIgnoreCase(languageCode)) {
                    LanguageConfig.getInstance().setLanguage(new Locale("fr", "FR"));
                } else if ("ja".equalsIgnoreCase(languageCode)) {
                    LanguageConfig.getInstance().setLanguage(new Locale("ja", "JP"));
                } else if ("ru".equalsIgnoreCase(languageCode)) {
                    LanguageConfig.getInstance().setLanguage(new Locale("ru", "RU"));
                } else if ("zh".equalsIgnoreCase(languageCode)) {
                    LanguageConfig.getInstance().setLanguage(new Locale("zh", "CN"));
                } else {
                    LanguageConfig.getInstance().setLanguage(new Locale("en", "US"));
                }
                updateUILanguage();
            },
            toolPathService
        );
        preferencesDialog.show();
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
        javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
        if (clipboard.hasString()) {
            handlePasteUrl(clipboard.getString());
        }
    }
    
    /**
     * Centers a dialog on the primary stage.
     * 
     * @param owner - The owner stage.
     * @param dialog - The dialog to center.
     */
    private void centerDialog(Stage owner, javafx.scene.control.Dialog<?> dialog) {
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
            javafx.application.Platform.runLater(() -> viewComponent.getFooterBar().setStatus(status));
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