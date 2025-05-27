package com.example.view;

import com.example.controller.ConverterController;
import com.example.controller.ConversionEntry;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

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
        primaryStage.setTitle("NatMP3");

        BorderPane root=new BorderPane();
        MenuBar menuBar=new MenuBar();
        Menu openEdit=new Menu("Edit");
        MenuItem pref=new MenuItem("Preferences");
        pref.setOnAction(event -> openEdit(primaryStage));
        openEdit.getItems().add(pref);
        menuBar.getMenus().add(openEdit);

        youtubeUrlField=new TextField();
        youtubeUrlField.setPromptText("Enter YouTube or SoundCloud URL");
        youtubeUrlField.setStyle("-fx-background-radius: 0; -fx-border-radius: 0;");

        formatComboBox=new ComboBox<>();
        formatComboBox.getItems().addAll("mp3", "wav", "flac", "aac");
        formatComboBox.setValue("mp3");
        formatComboBox.setStyle("-fx-background-radius: 0; -fx-border-radius: 0;");

        convertButton=new Button("Convert");
        convertButton.setStyle("-fx-background-radius: 0; -fx-border-radius: 0;");

        HBox inputBox=new HBox(0, youtubeUrlField, formatComboBox, convertButton);
        HBox.setHgrow(youtubeUrlField, Priority.ALWAYS);
        inputBox.setSpacing(0);
        statusLabel=new Label();
        historyListView=new ListView<>();
        historyListView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        converterController=new ConverterController(historyListView);
        convertButton.setOnAction(event -> {
            convertButton.setDisable(true);
            handleConvert();
            new Thread(() -> {
                try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                Platform.runLater(() -> convertButton.setDisable(false));
            }).start();
        });
        historyListView.setCellFactory(param -> {
            ConversionCell cell = new ConversionCell();
            ContextMenu contextMenu = new ContextMenu();

            MenuItem openFile = new MenuItem("Open file");
            openFile.setOnAction(event -> {
                ConversionEntry selected = cell.getItem();
                if (selected != null && selected.getFilePath() != null) {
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

            MenuItem removeHistory = new MenuItem("Remove from history");
            removeHistory.setOnAction(event -> {
                var selectedItems = historyListView.getSelectionModel().getSelectedItems();
                if (!selectedItems.isEmpty()) {
                    converterController.getConversionHistory().removeAll(selectedItems);
                    converterController.saveConversionHistory();
                }
            });

            MenuItem removeHistoryAndFile = new MenuItem("Delete file(s)");
            removeHistoryAndFile.setOnAction(event -> {
                var selectedItems = historyListView.getSelectionModel().getSelectedItems();
                if (!selectedItems.isEmpty()) {
                    int count = selectedItems.size();
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                    confirm.setTitle("Delete Confirmation");
                    confirm.setHeaderText(null);
                    confirm.setContentText("Do you really want to delete " + count + " audio file(s)?");

                    ButtonType yes = new ButtonType("Yes", ButtonBar.ButtonData.YES);
                    ButtonType no = new ButtonType("No", ButtonBar.ButtonData.NO);
                    confirm.getButtonTypes().setAll(yes, no);
                    confirm.showAndWait().ifPresent(response -> {
                        if (response == yes) {
                            for (ConversionEntry selected : selectedItems) {
                                // Delete audio file
                                String filePath = selected.getFilePath();
                                if (filePath != null) {
                                    java.io.File file = new java.io.File(filePath);
                                    if (file.exists()) file.delete();
                                }
                                String thumbPath = selected.getThumbnail();
                                if (thumbPath != null && !thumbPath.isEmpty() && !thumbPath.startsWith("http")) {
                                    File thumbFile = new File(thumbPath);
                                    if (thumbFile.exists() && thumbFile.getName().endsWith("_thumb.jpg")) {
                                        thumbFile.delete();
                                        System.out.println("Thumb deletada: " + thumbFile.getAbsolutePath());
                                    }
                                }
                            }
                            converterController.getConversionHistory().removeAll(selectedItems);
                            converterController.saveConversionHistory();
                        }
                    });
                }
            });

            // Seleciona a célula ao clicar com o botão direito e mostra o menu manualmente
            cell.setOnContextMenuRequested(event -> {
                if (!cell.isEmpty()) {
                    int index = cell.getIndex();
                    if (!historyListView.getSelectionModel().getSelectedIndices().contains(index)) {
                        historyListView.getSelectionModel().clearSelection();
                        historyListView.getSelectionModel().select(index);
                    }
                    int count = historyListView.getSelectionModel().getSelectedItems().size();
                    contextMenu.getItems().clear();
                    if (count == 1) {
                        contextMenu.getItems().add(openFile);
                        contextMenu.getItems().add(removeHistory);
                        contextMenu.getItems().add(removeHistoryAndFile);
                        removeHistoryAndFile.setText("Delete file");
                    } else if (count > 1) {
                        contextMenu.getItems().add(removeHistory);
                        contextMenu.getItems().add(removeHistoryAndFile);
                        removeHistoryAndFile.setText("Delete files");
                    }
                    // Só mostra o menu se houver pelo menos um item
                    if (!contextMenu.getItems().isEmpty()) {
                        contextMenu.show(cell, event.getScreenX(), event.getScreenY());
                    }
                    event.consume();
                }
            });

            // Remove o setContextMenu(contextMenu); para evitar conflito
            return cell;
        });

        VBox topBox = new VBox(10, inputBox, statusLabel);
        historyListView.setItems(converterController.getConversionHistory());
        VBox contentBox = new VBox(10, topBox, historyListView);

        root.setTop(menuBar);
        root.setCenter(contentBox);

        Button clearHistoryButton = new Button("Limpar Histórico");
        clearHistoryButton.setOnAction(event->{
            converterController.getConversionHistory().clear();
            converterController.saveConversionHistory();
        });
        HBox footer = new HBox();
        footer.setStyle("-fx-padding: 10; -fx-alignment: center-right;");
        footer.getChildren().add(clearHistoryButton);
        root.setBottom(footer);

        Scene scene = new Scene(root, 600, 400);
        primaryStage.setScene(scene);
        primaryStage.setOnCloseRequest(event -> converterController.saveConversionHistory());
        primaryStage.show();
    }

    private void handleConvert(){
        String youtubeUrl = youtubeUrlField.getText();
        String audioFormat = formatComboBox.getValue();
        if(youtubeUrl.isEmpty()){
            statusLabel.setText("Please enter a YouTube URL.");
            return;
        }
        statusLabel.setText("Starting conversion...");

        if (isSingleTrackInMix(youtubeUrl)) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
            alert.setTitle("Convert Option");
            alert.setHeaderText("This link is a track inside a playlist/mix.");
            alert.setContentText("Do you want to convert only this track or the entire mix/playlist?");
            ButtonType onlyTrack = new ButtonType("Only this track");
            ButtonType fullMix = new ButtonType("Full mix/playlist");
            ButtonType cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
            alert.getButtonTypes().setAll(onlyTrack, fullMix, cancel);

            alert.showAndWait().ifPresent(response -> {
                if (response == onlyTrack) {
                    // Remove o parâmetro 'list' para baixar só a música
                    String singleUrl = youtubeUrl.replaceAll("[&?]list=[^&]+", "");
                    converterController.convertToAudio(singleUrl, downloadDirectory, audioFormat);
                    statusLabel.setText("Conversion started (single track).");
                } else if (response == fullMix) {
                    converterController.convertToAudio(youtubeUrl, downloadDirectory, audioFormat);
                    statusLabel.setText("Conversion started (full mix/playlist).");
                } else {
                    statusLabel.setText("Conversion cancelled.");
                }
            });
        } else {
            converterController.convertToAudio(youtubeUrl, downloadDirectory, audioFormat);
            statusLabel.setText("Conversion started.");
        }
    }

    private void openEdit(Stage primaryStage){
        Stage settingsStage=new Stage();
        settingsStage.setTitle("Preferences");
        Label currentDirectoryLabel=new Label("Current Download Directory:");
        TextField directoryField=new TextField(downloadDirectory);
        directoryField.setEditable(false);
        Button browseButton=new Button("Browse...");
        browseButton.setOnAction(event ->{
            DirectoryChooser directoryChooser=new DirectoryChooser();
            directoryChooser.setTitle("Select Download Directory");
            File selectedDirectory=directoryChooser.showDialog(primaryStage);
            if(selectedDirectory!=null){
                downloadDirectory=selectedDirectory.getAbsolutePath();
                directoryField.setText(downloadDirectory);}
        });
        HBox directoryBox=new HBox(10, directoryField, browseButton);
        VBox settingsBox=new VBox(10, currentDirectoryLabel, directoryBox);
        settingsBox.setStyle("-fx-padding: 10;");
        Scene settingsScene=new Scene(settingsBox, 400, 150);
        settingsStage.setScene(settingsScene);
        settingsStage.show();
    }

    /**
     * Checks if the provided URL is a single track within a playlist or mix.
     *
     * @param url - The YouTube URL to check.
     * @return true if the URL is a single track in a mix, false otherwise.
     */
    private boolean isSingleTrackInMix(String url){
        return url.contains("list=") && url.contains("v=");
    }

    public static void main(String[] args){
        launch(args);
    }
}