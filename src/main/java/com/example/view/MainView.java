package com.example.view;

import com.example.controller.ConverterController;
import com.example.controller.ConversionEntry;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import java.io.File;

public class MainView extends Application {

    private TextField youtubeUrlField;
    private Button convertButton;
    private Label statusLabel;
    private ConverterController converterController;
    private String downloadDirectory = "downloads";
    private ListView<ConversionEntry> historyListView;

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("NatMP3");

        BorderPane root = new BorderPane();

        MenuBar menuBar = new MenuBar();
        Menu settingsMenu = new Menu("Settings");
        MenuItem configureDownloads = new MenuItem("Configure Downloads...");
        configureDownloads.setOnAction(event -> openSettings(primaryStage));
        settingsMenu.getItems().add(configureDownloads);
        menuBar.getMenus().add(settingsMenu);

        youtubeUrlField = new TextField();
        youtubeUrlField.setPromptText("Enter YouTube or SoundCloud URL");
        convertButton = new Button("Convert to MP3");
        statusLabel = new Label();
        historyListView = new ListView<>();
        converterController = new ConverterController(historyListView);
        convertButton.setOnAction(event -> handleConvert());

        VBox inputBox = new VBox(10, youtubeUrlField, convertButton, statusLabel);

        historyListView.setItems(converterController.getConversionHistory());
        historyListView.setCellFactory(param -> new ConversionCell());

        VBox contentBox = new VBox(10, inputBox, historyListView);

        root.setTop(menuBar);
        root.setCenter(contentBox);

        Scene scene = new Scene(root, 600, 400);
        primaryStage.setScene(scene);

        // Salva o histórico ao fechar o programa
        primaryStage.setOnCloseRequest(event -> converterController.saveConversionHistory());

        primaryStage.show();
    }

    private void handleConvert() {
        String youtubeUrl = youtubeUrlField.getText();
        if (youtubeUrl.isEmpty()) {
            statusLabel.setText("Please enter a YouTube URL.");
            return;
        }
        statusLabel.setText("Starting conversion...");
        converterController.convertToMp3(youtubeUrl, downloadDirectory);
        statusLabel.setText("Conversion started.");
    }

    private void openSettings(Stage primaryStage) {
        Stage settingsStage = new Stage();
        settingsStage.setTitle("Settings");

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

        HBox directoryBox = new HBox(10, directoryField, browseButton);
        VBox settingsBox = new VBox(10, currentDirectoryLabel, directoryBox);
        settingsBox.setStyle("-fx-padding: 10;");

        Scene settingsScene = new Scene(settingsBox, 400, 150);
        settingsStage.setScene(settingsScene);
        settingsStage.show();
    }

    private static class ConversionCell extends ListCell<ConversionEntry> {
        private HBox hbox = new HBox(10);
        private ImageView thumbnailView = new ImageView();
        private Label titleLabel = new Label();
        private Label artistLabel = new Label();
        private Label albumLabel = new Label();
        private ProgressBar progressBar = new ProgressBar(0);
        private Label loadingLabel = new Label("Loading...");
        private Button openFolderButton = new Button("Open Folder");

        public ConversionCell() {
            super();
            thumbnailView.setFitHeight(50);
            thumbnailView.setFitWidth(50);
            VBox metadataBox = new VBox(5, titleLabel, artistLabel, albumLabel);
            hbox.getChildren().addAll(thumbnailView, metadataBox, progressBar, openFolderButton);
            HBox.setHgrow(progressBar, Priority.ALWAYS);

            openFolderButton.setOnAction(event -> {
                ConversionEntry item = getItem();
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
                                    System.out.println("Nota: Seleção automática de arquivos não é suportada no Linux.");
                                } else {
                                    throw new UnsupportedOperationException("Sistema operacional não suportado: " + os);
                                }
                            } else {
                                System.out.println("Arquivo não encontrado: " + filePath);
                            }
                        } else {
                            System.out.println("Caminho do arquivo é nulo.");
                        }
                    } catch (Exception e) {
                        System.out.println("Erro ao selecionar o arquivo: " + e.getMessage());
                        e.printStackTrace();
                    }
                }
            });
        }

        @Override
        protected void updateItem(ConversionEntry item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setGraphic(null);
            } else {
                progressBar.setProgress(item.getProgress() / 100.0);
                if (item.isCompleted()) {
                    titleLabel.setText("Title: " + (item.getTitle() != null ? item.getTitle() : "Unknown"));
                    artistLabel.setText("Artist: " + (item.getArtist() != null ? item.getArtist() : "Unknown"));
                    albumLabel.setText("Album: " + (item.getAlbum() != null ? item.getAlbum() : "Unknown"));
                    openFolderButton.setDisable(false);
                    if (item.getThumbnail() != null) {
                        try {
                            thumbnailView.setImage(new Image(item.getThumbnail(), true));
                        } catch (Exception e) {
                            thumbnailView.setImage(null);
                        }
                    } else {
                        thumbnailView.setImage(null);
                    }
                    hbox.getChildren().set(0, thumbnailView);
                } else {
                    titleLabel.setText("");
                    artistLabel.setText("");
                    albumLabel.setText("");
                    thumbnailView.setImage(null);
                    openFolderButton.setDisable(true);
                    hbox.getChildren().set(0, loadingLabel);
                }
                setGraphic(hbox);
            }
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}