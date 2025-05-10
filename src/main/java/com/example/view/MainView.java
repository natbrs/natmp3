package com.example.view;

import com.example.controller.ConverterController;
import com.example.controller.ConversionEntry;
import javafx.application.Application;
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
        converterController=new ConverterController(historyListView);
        convertButton.setOnAction(event->handleConvert());
        historyListView.setCellFactory(param->{
            ConversionCell cell=new ConversionCell();
            ContextMenu contextMenu=new ContextMenu();
            MenuItem removeHistory=new MenuItem("Remove from history");
            removeHistory.setOnAction(event ->{
                ConversionEntry selected=cell.getItem();
                if(selected!=null){
                    converterController.getConversionHistory().remove(selected);
                    converterController.saveConversionHistory();}
            });

            MenuItem removeHistoryAndFile=new MenuItem("Remove from history and delete file");
            removeHistoryAndFile.setOnAction(event ->{
                ConversionEntry selected=cell.getItem();
                if (selected!=null){
                    String filePath=selected.getFilePath();
                    String audioTitle=selected.getTitle() != null ? selected.getTitle() : "(untitled)";
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                    confirm.setTitle("Delete Confirmation");
                    confirm.setHeaderText(null);

                    Label before=new Label("Do you really want to delete the audio \"");
                    Label boldTitle=new Label(audioTitle);
                    boldTitle.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");
                    Label after=new Label("\"?");
                    HBox questionBox=new HBox(before, boldTitle, after);
                    questionBox.setSpacing(0);
                    confirm.getDialogPane().setContent(questionBox);

                    ButtonType yes = new ButtonType("Yes", ButtonBar.ButtonData.YES);
                    ButtonType no = new ButtonType("No", ButtonBar.ButtonData.NO);
                    confirm.getButtonTypes().setAll(yes, no);
                    confirm.showAndWait().ifPresent(response->{
                        if(response==yes){
                            if(filePath!=null){
                                java.io.File file=new java.io.File(filePath);
                                if(file.exists()) file.delete();}
                            converterController.getConversionHistory().remove(selected);
                            converterController.saveConversionHistory();}
                    });
                }
            });
            contextMenu.getItems().addAll(removeHistory, removeHistoryAndFile);
            cell.setContextMenu(contextMenu);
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
        String youtubeUrl=youtubeUrlField.getText();
        String audioFormat=formatComboBox.getValue();
        if(youtubeUrl.isEmpty()){
            statusLabel.setText("Please enter a YouTube URL.");
            return;}
        statusLabel.setText("Starting conversion...");
        converterController.convertToAudio(youtubeUrl, downloadDirectory, audioFormat);
        statusLabel.setText("Conversion started.");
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

    public static void main(String[] args){
        launch(args);
    }
}