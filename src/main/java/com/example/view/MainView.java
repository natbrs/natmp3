package com.example.view;

import com.example.controller.ConverterController;
import com.example.controller.ConversionEntry;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.transformation.FilteredList;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import javafx.geometry.Side;
import javafx.geometry.Insets;
import org.kordamp.ikonli.javafx.FontIcon;
import javafx.scene.text.Font;

import java.io.File;

public class MainView extends Application{
    private TextField youtubeUrlField;
    private Button convertButton;
    private Label statusLabel;
    private ConverterController converterController;
    private String downloadDirectory = "downloads";
    private ListView<ConversionEntry> historyListView;
    private ComboBox<String> formatComboBox;

    @Override
    public void start(Stage primaryStage) {
        // load font to support unicode characters
        Font.loadFont(getClass().getResourceAsStream("/fonts/NotoSansJP-VariableFont_wght.ttf"), 12);

        // create the error_logs folder if it doesn't exist
        File errorLogDir = new File("error_logs");
        if(!errorLogDir.exists()){
            errorLogDir.mkdirs();
        }
        primaryStage.setTitle("NatMP3");

        BorderPane root=new BorderPane();
        MenuBar menuBar=new MenuBar();
        Menu fileMenu=new Menu("File");

        MenuItem pasteUrlMenuItem=new MenuItem("Paste URL");
        pasteUrlMenuItem.setOnAction(e -> {
            Clipboard clipboard=Clipboard.getSystemClipboard();
            if(clipboard.hasString()){
                String url=clipboard.getString();
                youtubeUrlField.setText(url);
                convertButton.fire();
            }
        });

        MenuItem openDownloadFolder=new MenuItem("Open download folder");
        openDownloadFolder.setOnAction(e->{
            File folder=new File(downloadDirectory);
            if(folder.exists()){
                try{
                    String os=System.getProperty("os.name").toLowerCase();
                    if (os.contains("win")){
                        new ProcessBuilder("explorer.exe", folder.getAbsolutePath()).start();
                    } else if(os.contains("mac")){
                        new ProcessBuilder("open", folder.getAbsolutePath()).start();
                    } else if(os.contains("nix") || os.contains("nux")) {
                        new ProcessBuilder("xdg-open", folder.getAbsolutePath()).start();
                    } else {
                        throw new UnsupportedOperationException("Unsupported system: " + os);
                    }
                } catch(Exception ex){
                    System.out.println("Failed to open download folder: " + ex.getMessage());
                }
            }
        });

        MenuItem exitItem = new MenuItem("Exit");
        exitItem.setOnAction(e -> Platform.exit());

        fileMenu.getItems().addAll(pasteUrlMenuItem, openDownloadFolder, new SeparatorMenuItem(), exitItem);

        Menu openEdit=new Menu("Edit");
        MenuItem pref=new MenuItem("Preferences");
        pref.setOnAction(event -> openEdit(primaryStage));
        openEdit.getItems().add(pref);

        Menu viewMenu=new Menu("View");
        CheckMenuItem showFiltersItem = new CheckMenuItem("Show Filter Buttons");
        showFiltersItem.setSelected(true);
        viewMenu.getItems().add(showFiltersItem);

        CheckMenuItem showCountersItem=new CheckMenuItem("Show Counters");
        showCountersItem.setSelected(true);
        viewMenu.getItems().add(showCountersItem);

        // button filters
        ToggleButton allBtn = new ToggleButton("All");
        ToggleButton completeBtn = new ToggleButton("Complete");
        ToggleButton processingBtn = new ToggleButton("Processing");
        ToggleButton failedBtn = new ToggleButton("Failed");

        showCountersItem.selectedProperty().addListener((obs, oldVal, newVal) -> {
        updateFilterCounts(allBtn, completeBtn, processingBtn, failedBtn, converterController, showCountersItem);
        });

        Menu helpMenu=new Menu("Help");
        MenuItem aboutItem=new MenuItem("About");
        aboutItem.setOnAction(e ->{
            Alert about=new Alert(Alert.AlertType.INFORMATION);
            about.setTitle("About");
            about.setHeaderText("NatMP3 - YouTube MP3 Converter");
            about.setContentText("Version 1.0\n\nDeveloped by Nat.\n\nThis application allows you to convert YouTube videos to MP3 and other audio formats.\n\nPowered by yt-dlp and FFmpeg.");
            centerDialog(primaryStage, about);
            about.showAndWait();
        });
        helpMenu.getItems().add(aboutItem);

        // Add all menus in the desired order
        menuBar.getMenus().addAll(fileMenu, openEdit, viewMenu, helpMenu);      
        youtubeUrlField=new TextField();
        youtubeUrlField.getStyleClass().add("text-field");

        formatComboBox=new ComboBox<>();
        formatComboBox.getStyleClass().add("combo-box");
        formatComboBox.getItems().addAll("mp3", "wav", "flac", "aac");
        formatComboBox.setValue("mp3"); // valor padrão

        convertButton=new Button("Convert");
        convertButton.getStyleClass().add("convert");

        Button pasteUrlButton = new Button("Paste URL");
        FontIcon paperclipIcon = new FontIcon("fas-paperclip");
        paperclipIcon.setIconSize(20); // ajuste o tamanho se quiser
        pasteUrlButton.setGraphic(paperclipIcon);
        pasteUrlButton.setContentDisplay(ContentDisplay.LEFT); // Ícone à esquerda do texto
        pasteUrlButton.getStyleClass().add("paste-url");
        pasteUrlButton.setMaxWidth(Double.MAX_VALUE);
        pasteUrlButton.setOnAction(event -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (clipboard.hasString()) {
                String url = clipboard.getString();
                youtubeUrlField.setText(url);
                convertButton.fire(); // fires the Convert button event
            }
        });

        HBox inputBox=new HBox(0, youtubeUrlField, formatComboBox, convertButton);
        HBox.setHgrow(youtubeUrlField, Priority.ALWAYS);
        inputBox.setSpacing(0);
        statusLabel=new Label();
        statusLabel.getStyleClass().add("status-label");

        historyListView=new ListView<>();
        historyListView.getStyleClass().add("history-list-view");
        historyListView.setStyle("-fx-cell-spacing: 10px;");
        historyListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        converterController = new ConverterController(historyListView, this::setStatus);
        historyListView.getProperties().put("controller", converterController);
        convertButton.setOnAction(event -> {
            convertButton.setDisable(true);
            handleConvert(primaryStage);
            new Thread(() -> {
                try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                Platform.runLater(() -> convertButton.setDisable(false));
            }).start();
        });
        FilteredList<ConversionEntry> filteredHistory =
    new FilteredList<>(converterController.getConversionHistory(), entry -> true);
        historyListView.setItems(filteredHistory);
        historyListView.setCellFactory(param -> {
            ConversionCell cell = new ConversionCell();
            cell.setPadding(new Insets(6, 12, 6, 12)); // top, right, bottom, left
            ContextMenu contextMenu = new ContextMenu();

            MenuItem openFile = new MenuItem("Open file");
            openFile.setOnAction(event->{
                ConversionEntry selected=cell.getItem();
                if(selected!=null && selected.getFilePath()!=null){
                    File file = new File(selected.getFilePath());
                    if (file.exists()) {
                        try {
                            String os = System.getProperty("os.name").toLowerCase();
                            if (os.contains("win")) {
                                new ProcessBuilder("explorer.exe", file.getAbsolutePath()).start();
                            } else if (os.contains("mac")) {
                                new ProcessBuilder("open", file.getAbsolutePath()).start();
                            } else if (os.contains("nix") || os.contains("nux")) {
                                new ProcessBuilder("xdg-open", file.getAbsolutePath()).start();
                            } else {
                                throw new UnsupportedOperationException("Unsupported system: " + os);
                            }
                        } catch (Exception e) {
                            System.out.println("Open failed: " + e.getMessage());
                        }
                    }
                }
            });

            MenuItem openFolder = new MenuItem("Open folder");
            openFolder.setOnAction(event -> {
                ConversionEntry item = cell.getItem();
                if (item != null && item.isCompleted()) {
                    try {
                        String filePath = item.getFilePath();
                        if (filePath != null) {
                            File file = new File(filePath);
                            if (file.exists()) {
                                String os = System.getProperty("os.name").toLowerCase();
                                if (os.contains("win")) {
                                    new ProcessBuilder("explorer.exe", "/select,", file.getAbsolutePath()).start();
                                } else if (os.contains("mac")) {
                                    new ProcessBuilder("open", "-R", file.getAbsolutePath()).start();
                                } else if (os.contains("nix") || os.contains("nux")) {
                                    new ProcessBuilder("xdg-open", file.getParentFile().getAbsolutePath()).start();
                                } else {
                                    throw new UnsupportedOperationException("Sistema operacional não suportado: " + os);
                                }
                            }
                        }
                    } catch (Exception e) {
                        System.out.println("Erro ao selecionar o arquivo: " + e.getMessage());
                    }
                }
            });
            MenuItem removeHistory=new MenuItem("Remove from history");
            removeHistory.setOnAction(event->{
                var selectedItems = historyListView.getSelectionModel().getSelectedItems();
                if (!selectedItems.isEmpty()) {
                    // remove error log files
                    for (ConversionEntry entry : selectedItems) {
                        String logPath = entry.getErrorLogPath();
                        if (logPath != null && !logPath.isEmpty()) {
                            File logFile = new File(logPath);
                            if (logFile.exists()) logFile.delete();
                        }
                    }
                    converterController.getConversionHistory().removeAll(selectedItems);
                    converterController.saveConversionHistory();
                }
            });

            MenuItem removeHistoryAndFile=new MenuItem("Delete file(s)");
            removeHistoryAndFile.setOnAction(event->{
                var selectedItems=historyListView.getSelectionModel().getSelectedItems();
                if(!selectedItems.isEmpty()){
                    int count=selectedItems.size();
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                    confirm.setTitle("Delete Confirmation");
                    confirm.setHeaderText(null);
                    confirm.setContentText("Do you really want to delete "+count+" audio file(s)?");
                    ButtonType yes=new ButtonType("Yes", ButtonBar.ButtonData.YES);
                    ButtonType no=new ButtonType("No", ButtonBar.ButtonData.NO);
                    confirm.getButtonTypes().setAll(yes, no);
                    centerDialog(primaryStage, confirm);
                    confirm.showAndWait().ifPresent(response->{
                        if(response==yes){
                            for (ConversionEntry selected : selectedItems){
                                // delete audio file
                                String filePath = selected.getFilePath();
                                if (filePath != null) {
                                    java.io.File file = new java.io.File(filePath);
                                    if (file.exists()) file.delete();
                                }
                                // delete thumb
                                String thumbPath = selected.getThumbnail();
                                if (thumbPath != null && !thumbPath.isEmpty() && !thumbPath.startsWith("http")) {
                                    File thumbFile = new File(thumbPath);
                                    if (thumbFile.exists() && thumbFile.getName().endsWith("_thumb.jpg")) {
                                        thumbFile.delete();
                                    }
                                }
                                // delete error log
                                String logPath=selected.getErrorLogPath();
                                if(logPath!=null && !logPath.isEmpty()) {
                                    File logFile=new File(logPath);
                                    if(logFile.exists()) logFile.delete();
                                }
                            }
                            converterController.getConversionHistory().removeAll(selectedItems);
                            converterController.saveConversionHistory();
                        }
                    });
                }
            });
            cell.setOnContextMenuRequested(event -> {
                if (!cell.isEmpty()) {
                    ConversionEntry entry = cell.getItem();
                    contextMenu.getItems().clear();

                    String title = entry.getTitle();
                    boolean isCancelled = "Error: Conversion cancelled by user.".equals(title);

                    // Se for erro (exceto cancelamento), mostra "View logs" e "Remove from history"
                    if (title != null && (title.startsWith("Erro:") || title.startsWith("Error:")) && !isCancelled) {
                        MenuItem viewLogsItem = new MenuItem("View logs");
                        viewLogsItem.setOnAction(e -> {
                            String log = null;
                            if (entry.getErrorLog() != null && !entry.getErrorLog().isEmpty()) {
                                log = entry.getErrorLog();
                            } else if (entry.getErrorLogPath() != null && !entry.getErrorLogPath().isEmpty()) {
                                log = new com.example.view.ConversionCell().readLogFile(entry.getErrorLogPath());
                            }
                            new com.example.view.ConversionCell().showLogWindow(log);
                        });

                        MenuItem removeHistorySingle = new MenuItem("Remove from history");
                        removeHistorySingle.setOnAction(e -> {
                            converterController.getConversionHistory().remove(entry);
                            converterController.saveConversionHistory();
                        });

                        contextMenu.getItems().addAll(viewLogsItem, removeHistorySingle);

                        if (!contextMenu.getItems().isEmpty()) {
                            contextMenu.show(cell, event.getScreenX(), event.getScreenY());
                        }
                        event.consume();
                        return;
                    }

                    if (!entry.isCompleted()) {
                        // Só mostra "Cancel conversion"
                        MenuItem cancelItem = new MenuItem("Cancel conversion");
                        cancelItem.setOnAction(e -> {
                            converterController.cancelConversion(entry);
                            entry.setTitle("Error: Conversion cancelled by user.");
                            entry.setCompleted(true);
                            if (historyListView != null) historyListView.refresh();
                            converterController.saveConversionHistory();
                        });
                        contextMenu.getItems().add(cancelItem);
                    } else if (isCancelled) {
                        // Mostra "Retry conversion" e "Remove from history"
                        MenuItem retryItem = new MenuItem("Retry conversion");
                        retryItem.setOnAction(e -> {
                            converterController.getConversionHistory().remove(entry);
                            converterController.convertToAudio(entry.getYoutubeUrl(), "downloads", "mp3");
                        });
                        MenuItem removeHistorySingle = new MenuItem("Remove from history");
                        removeHistorySingle.setOnAction(e -> {
                            converterController.getConversionHistory().remove(entry);
                            converterController.saveConversionHistory();
                        });
                        contextMenu.getItems().addAll(retryItem, removeHistorySingle);
                    } else {
                        // Opções normais para não-erro/cancelamento
                        int count = historyListView.getSelectionModel().getSelectedItems().size();
                        if (count == 1) {
                            contextMenu.getItems().addAll(openFile, openFolder, removeHistory, removeHistoryAndFile);
                            removeHistoryAndFile.setText("Delete file");
                        } else if (count > 1) {
                            contextMenu.getItems().addAll(removeHistory, removeHistoryAndFile);
                            removeHistoryAndFile.setText("Delete files");
                        }
                    }

                    if (!contextMenu.getItems().isEmpty()) {
                        contextMenu.show(cell, event.getScreenX(), event.getScreenY());
                    }
                    event.consume();
                }
            });

            // Remove o setContextMenu(contextMenu); para evitar conflito
            return cell;
        });
        VBox topBox=new VBox(0, inputBox, pasteUrlButton, statusLabel);
        // Crie os botões de filtro
        ToggleGroup statusGroup = new ToggleGroup();

        allBtn.setToggleGroup(statusGroup);
        completeBtn.setToggleGroup(statusGroup);
        processingBtn.setToggleGroup(statusGroup);
        failedBtn.setToggleGroup(statusGroup);
        allBtn.setSelected(true);

        updateFilterCounts(allBtn, completeBtn, processingBtn, failedBtn, converterController, showCountersItem);

// Adicione um listener para atualizar sempre que a lista mudar
converterController.getConversionHistory().addListener(
    (javafx.collections.ListChangeListener<ConversionEntry>) c -> {
        updateFilterCounts(allBtn, completeBtn, processingBtn, failedBtn, converterController, showCountersItem);
    }
);

        HBox filterBar = new HBox(8, allBtn, completeBtn, processingBtn, failedBtn);
        filterBar.getStyleClass().add("filter-bar");

        // Listener para mostrar/ocultar os filtros
        showFiltersItem.selectedProperty().addListener((obs, oldVal, newVal) -> {
            filterBar.setManaged(newVal);
            filterBar.setVisible(newVal);
            if (!newVal) {
                allBtn.setSelected(true);
                filteredHistory.setPredicate(entry -> true);
            }
        });

        allBtn.setOnAction(e -> filteredHistory.setPredicate(entry -> true));
        completeBtn.setOnAction(e -> filteredHistory.setPredicate(entry -> entry.isCompleted() && !isFailed(entry)));
        processingBtn.setOnAction(e -> filteredHistory.setPredicate(entry -> !entry.isCompleted() && !isFailed(entry)));
        failedBtn.setOnAction(e -> filteredHistory.setPredicate(MainView::isFailed));

        ToggleButton[] filterButtons = {allBtn, completeBtn, processingBtn, failedBtn};
        for (ToggleButton btn : filterButtons) {
            btn.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, event -> {
                if (btn.isSelected()) {
                    event.consume(); // Impede desmarcar o botão já selecionado
                }
            });
        }

        // Adicione o filterBar ao contentBox
        VBox contentBox=new VBox(0, topBox, filterBar, historyListView);        root.setTop(menuBar);
        root.setCenter(contentBox);
        Button broomButton = new Button();
        broomButton.setGraphic(new FontIcon("fas-broom")); // ou "fa-history"
        broomButton.getStyleClass().add("broom");
        ContextMenu broomMenu=new ContextMenu();
        broomMenu.getStyleClass().add("broom-menu");
        MenuItem clearHistoryItem=new MenuItem("Clear History");
        MenuItem deleteFilesItem=new MenuItem("Delete Files");
        clearHistoryItem.setOnAction(event->{
            converterController.getConversionHistory().clear();
            converterController.saveConversionHistory(); });
        deleteFilesItem.setOnAction(event->{
            var items=converterController.getConversionHistory();
            if(!items.isEmpty()){
                Alert confirm=new Alert(Alert.AlertType.CONFIRMATION);
                confirm.setTitle("Delete All Files");
                confirm.setHeaderText("Delete all audio files and thumbs?");
                confirm.setContentText("This will delete all audio files and their thumbnails from disk. Are you sure?");
                ButtonType yes=new ButtonType("Yes", ButtonBar.ButtonData.YES);
                ButtonType no=new ButtonType("No", ButtonBar.ButtonData.NO);
                confirm.getButtonTypes().setAll(yes, no);
                centerDialog((Stage) broomButton.getScene().getWindow(), confirm);
                confirm.showAndWait().ifPresent(response -> {
                    if(response==yes){
                        for(ConversionEntry entry : items) {
                            // Delete audio file
                            String filePath=entry.getFilePath();
                            if (filePath!=null) {
                                File file=new File(filePath);
                                if(file.exists()) file.delete();
                            }
                            // Delete thumb
                            String thumbPath = entry.getThumbnail();
                            if (thumbPath != null && !thumbPath.isEmpty() && !thumbPath.startsWith("http")) {
                                File thumbFile = new File(thumbPath);
                                if (thumbFile.exists() && thumbFile.getName().endsWith("_thumb.jpg")) {
                                    thumbFile.delete();
                                }
                            }
                        }
                        // Limpa todos os logs de erro da pasta error_logs/
                        File logDir=new File("error_logs");
                        if (logDir.exists() && logDir.isDirectory()) {
                            File[] logs = logDir.listFiles((dir, name) -> name.endsWith(".log"));
                            if (logs != null) {
                                for (File log : logs) {
                                    log.delete();
                                }
                            }
                        }
                        // Limpa todos os arquivos da pasta downloads/
                        File downloadsDir = new File("downloads");
                        if (downloadsDir.exists() && downloadsDir.isDirectory()) {
                            File[] files = downloadsDir.listFiles();
                            if (files != null) {
                                for (File f : files) {
                                    if (f.isFile()) f.delete();
                                }
                            }
                        }
                        items.clear();
                        converterController.saveConversionHistory();
                    }
                });
            }
        });

        broomMenu.getItems().addAll(clearHistoryItem, deleteFilesItem);

        broomButton.setOnAction(event -> {
            broomMenu.show(broomButton, javafx.geometry.Side.TOP, 0, 0);
        });
        Button settingsButton = new Button();
        settingsButton.setGraphic(new FontIcon("fas-cog")); // Ícone de engrenagem FontAwesome
        settingsButton.getStyleClass().add("settings");
        settingsButton.setTooltip(new Tooltip("Settings"));

        ContextMenu settingsMenu = new ContextMenu();
        settingsMenu.getStyleClass().add("settings-menu");
        MenuItem preferencesItem = new MenuItem("Preferences");
        preferencesItem.setOnAction(event -> openEdit(primaryStage));
        settingsMenu.getItems().add(preferencesItem);

        settingsButton.setOnAction(event -> {
            settingsMenu.show(settingsButton, javafx.geometry.Side.TOP, 0, 0);
        });

        HBox footer = new HBox();
        footer.getStyleClass().add("footer");

        // Espaçador para empurrar o statusLabel para a direita
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        footer.getChildren().addAll(broomButton, settingsButton, spacer, statusLabel);
        root.setBottom(footer);

        Scene scene = new Scene(root, 480, 400);
        scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
        primaryStage.setScene(scene);
        primaryStage.setOnCloseRequest(event -> converterController.saveConversionHistory());
        primaryStage.show();
    }

    /**
     * Handles the conversion process when the Convert button is clicked.
     *
     * @param primaryStage - The main application stage.
     */
    private void handleConvert(Stage primaryStage) {
        String youtubeUrl = youtubeUrlField.getText();
        String audioFormat = formatComboBox.getValue();
        if (youtubeUrl.isEmpty()) {
            setStatus("Please enter a YouTube URL.");
            return;
        }
        // Verificação de URL válida
        if (!youtubeUrl.matches("^(https?://)?([\\w.-]+)\\.[a-z]{2,}.*$")){
            Alert alert = new Alert(Alert.AlertType.ERROR);
            alert.setTitle("URL inválida");
            alert.setHeaderText("O texto inserido não é uma URL de mídia válida.");
            alert.setContentText("Por favor, insira uma URL de vídeo ou playlist do YouTube/SoundCloud.");
            centerDialog(primaryStage, alert);
            alert.showAndWait();
            return;
        }
        boolean isPlaylist = converterController.isPlaylistUrl(youtubeUrl);

        if (isSingleTrackInMix(youtubeUrl)) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("Convert Option");
            alert.setHeaderText("This link is a track inside a playlist/mix.");
            alert.setContentText("Do you want to convert only this track or the entire mix/playlist?");
            ButtonType onlyTrack = new ButtonType("Only this track");
            ButtonType fullMix = new ButtonType("Full mix/playlist");
            ButtonType cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
            alert.getButtonTypes().setAll(onlyTrack, fullMix, cancel);
            centerDialog(primaryStage, alert);
            alert.showAndWait().ifPresent(response -> {
                if (response == onlyTrack) {
                    String singleUrl = youtubeUrl.replaceAll("[&?]list=[^&]+", "");
                    setStatus("Conversion in progress...");
                    converterController.convertToAudio(singleUrl, downloadDirectory, audioFormat);
                } else if (response == fullMix) {
                    setStatus("Conversions in progress...");
                    converterController.convertToAudio(youtubeUrl, downloadDirectory, audioFormat);
                } else {
                    setStatus("Conversion cancelled.");
                }
            });
        } else {
            setStatus(isPlaylist ? "Conversions in progress..." : "Conversion in progress...");
            converterController.convertToAudio(youtubeUrl, downloadDirectory, audioFormat);
        }
    }

    /**
     * Opens the preferences dialog to select the download directory.
     *
     * @param primaryStage - The main application stage.
     */
    private void openEdit(Stage primaryStage){
        Stage settingsStage = new Stage();
        settingsStage.setTitle("Preferences");

        // Aba General
        VBox generalBox = new VBox(10, new Label("General settings coming soon..."));
        generalBox.getStyleClass().add("settings-box");
        generalBox.setPadding(new Insets(24, 24, 24, 24)); // padding extra

        // Aba Downloads
        Label currentDirectoryLabel = new Label("Current Download Directory:");
        TextField directoryField = new TextField(downloadDirectory);
        directoryField.setEditable(false);
        Button browseButton = new Button("Browse...");
        browseButton.setOnAction(event -> {
            DirectoryChooser directoryChooser = new DirectoryChooser();
            directoryChooser.setTitle("Select Download Directory");
            File selectedDirectory = directoryChooser.showDialog(primaryStage);
            if (selectedDirectory != null) {
                downloadDirectory = selectedDirectory.getAbsolutePath();
                directoryField.setText(downloadDirectory);
            }
        });
        HBox directoryBox = new HBox(2, directoryField, browseButton); // diminui o espaçamento para 2px
        VBox downloadsBox = new VBox(10, currentDirectoryLabel, directoryBox);
        downloadsBox.getStyleClass().add("settings-box");
        downloadsBox.setPadding(new Insets(24, 24, 24, 24)); // padding extra

        TabPane tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);

        Tab generalTab = new Tab("General", generalBox);
        Tab downloadsTab = new Tab("Downloads", downloadsBox);

        tabPane.getTabs().addAll(generalTab, downloadsTab);

        Scene settingsScene = new Scene(tabPane, 400, 200);
        settingsStage.setScene(settingsScene);
        settingsStage.initOwner(primaryStage);
        centerWindow(primaryStage, settingsStage);
        settingsStage.show();
    }

    private boolean isSingleTrackInMix(String url) {
        return url.contains("list=") && url.contains("v=");
    }

    /**
     * Centers the child window relative to the owner window.
     *
     * @param owner - The owner stage.
     * @param child - The child stage to center.
     */
    private void centerWindow(Stage owner, Stage child){
        child.initOwner(owner);
        child.setOnShown(ev->{
            child.setX(owner.getX()+(owner.getWidth()-child.getWidth())/2);
            child.setY(owner.getY()+(owner.getHeight()-child.getHeight())/2);});
    }
    
    /**
     * Centers the dialog relative to the owner window.
     *
     * @param owner - The owner stage.
     * @param dialog - The dialog to center.
     */
    private void centerDialog(Stage owner, Dialog<?> dialog){
        dialog.initOwner(owner);
        dialog.setOnShown(ev->{
            dialog.setX(owner.getX()+(owner.getWidth()-dialog.getWidth())/2);
            dialog.setY(owner.getY()+(owner.getHeight()-dialog.getHeight())/2);});
    }
    
    public static void main(String[] args){
        launch(args);
    }

    public void setStatus(String status) {
        statusLabel.setText("Status: " + status);
    }
    
    private static boolean isFailed(ConversionEntry entry) {
        String title = entry.getTitle();
        return title != null && (title.startsWith("Erro:") || title.startsWith("Error:"));
    }

    private void updateFilterCounts(
        ToggleButton allBtn,
        ToggleButton completeBtn,
        ToggleButton processingBtn,
        ToggleButton failedBtn,
        ConverterController converterController,
        CheckMenuItem showCountersItem
    ) {
        int all = converterController.getConversionHistory().size();
        int complete = (int) converterController.getConversionHistory().stream()
            .filter(e -> e.isCompleted() && !isFailed(e)).count();
        int processing = (int) converterController.getConversionHistory().stream()
            .filter(e -> !e.isCompleted() && !isFailed(e)).count();
        int failed = (int) converterController.getConversionHistory().stream()
            .filter(MainView::isFailed).count();

        if (showCountersItem.isSelected()) {
            allBtn.setText("All (" + all + ")");
            completeBtn.setText("Complete (" + complete + ")");
            processingBtn.setText("Processing (" + processing + ")");
            failedBtn.setText("Failed (" + failed + ")");
        } else {
            allBtn.setText("All");
            completeBtn.setText("Complete");
            processingBtn.setText("Processing");
            failedBtn.setText("Failed");
        }
    }
}