package com.example.view;

import com.example.controller.ConversionEntry;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.scene.Scene;
import org.kordamp.ikonli.javafx.FontIcon;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;

public class ConversionCell extends ListCell<ConversionEntry>{
    private HBox hbox = new HBox(4);
    private ImageView thumbnailView=new ImageView();
    private StackPane thumbnailWrapper=new StackPane(thumbnailView);
    private Label titleLabel=new Label();
    private Label artistLabel=new Label();
    private Label albumLabel=new Label();
    private Label yearLabel=new Label();
    private Label genreLabel=new Label();
    private ProgressBar progressBar=new ProgressBar(0);
    private Label loadingLabel=new Label("Loading...");
    private Button openFolderButton = new Button();
    {
        FontIcon folderIcon = new FontIcon("far-folder-open");
        folderIcon.getStyleClass().add("folder-icon");
        folderIcon.setIconSize(24); // aumente para 24 ou outro valor desejado
        openFolderButton.setGraphic(folderIcon);
        openFolderButton.getStyleClass().add("folder-btn");
        openFolderButton.setTooltip(new Tooltip("Open folder"));
    }

    private FontIcon titleIcon=new FontIcon("fas-microphone");
    private FontIcon artistIcon=new FontIcon("fas-user");
    private FontIcon albumIcon=new FontIcon("fas-compact-disc");
    private FontIcon yearIcon=new FontIcon("fas-calendar-alt");
    private FontIcon genreIcon=new FontIcon("fas-headphones");

    private Label titleValue = new Label();
    private Label artistValue = new Label();
    private Label albumValue = new Label();
    private Label yearValue = new Label();
    private Label genreValue = new Label();
    private Label durationLabel = new Label();
    private Label percentLabel = new Label();

    private HBox titleBox = new HBox(6, titleIcon, titleValue);
    private HBox artistBox = new HBox(6, artistIcon, artistValue);
    private HBox albumBox = new HBox(6, albumIcon, albumValue);
    private HBox yearBox = new HBox(6, yearIcon, yearValue);
    private HBox genreBox = new HBox(6, genreIcon, genreValue);

    private volatile Process ytDlpProcess;

    private volatile boolean cancelled=false;

    public void cancel(){
        cancelled=true;
        if(ytDlpProcess!=null){
            ytDlpProcess.destroyForcibly();
        }
    }

    public ConversionCell(){
        super();
        thumbnailView.setFitHeight(54);
        thumbnailView.setFitWidth(54);
        thumbnailWrapper.setPrefSize(58, 58);
        thumbnailWrapper.setMinSize(58, 58);
        thumbnailWrapper.setMaxSize(58, 58);
        thumbnailWrapper.getStyleClass().add("thumb-wrapper");

        titleLabel.setMinWidth(180);
        titleLabel.setMaxWidth(180);
        titleLabel.setEllipsisString("...");
        titleLabel.setTooltip(new Tooltip());
        titleLabel.setWrapText(false);

        artistLabel.setMinWidth(140);
        artistLabel.setMaxWidth(140);
        artistLabel.setEllipsisString("...");
        artistLabel.setTooltip(new Tooltip());
        artistLabel.setWrapText(false);

        albumLabel.setMinWidth(140);
        albumLabel.setMaxWidth(140);
        albumLabel.setEllipsisString("...");
        albumLabel.setTooltip(new Tooltip());
        albumLabel.setWrapText(false);
        
        yearLabel.setMinWidth(0);
        yearLabel.setMaxWidth(Double.MAX_VALUE);

        durationLabel.setStyle(
            "-fx-background-color: rgba(0,0,0,0.75); " +
            "-fx-text-fill: white; " +
            "-fx-font-size: 9px; " +
            "-fx-padding: 2 6 2 6; " +
            "-fx-background-radius: 4; " +
            "-fx-border-radius: 4;"
        );
        durationLabel.setVisible(false);
        StackPane.setAlignment(durationLabel, javafx.geometry.Pos.BOTTOM_RIGHT);
        StackPane.setMargin(durationLabel, new javafx.geometry.Insets(0, 1, 1, 0)); // top, right, bottom, left
        thumbnailWrapper.getChildren().add(durationLabel);

        VBox leftMeta=new VBox(6, titleBox, artistBox, albumBox);
        VBox rightMeta=new VBox(6, yearBox, genreBox);
        leftMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        rightMeta.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        leftMeta.setPrefWidth(180);
        rightMeta.setPrefWidth(100);

        HBox metadataBox = new HBox(40, leftMeta, rightMeta);
        metadataBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        metadataBox.getStyleClass().add("metadata-box");

        Region spacer=new Region();
        HBox.setHgrow(spacer, Priority.SOMETIMES);
        HBox.setMargin(thumbnailWrapper, new javafx.geometry.Insets(6, 0, 6, 10));
        HBox.setMargin(openFolderButton, new javafx.geometry.Insets(0, 12, 0, 0));
        hbox.getChildren().clear();
        hbox.getChildren().addAll(thumbnailWrapper, metadataBox, spacer, openFolderButton);
        hbox.setAlignment(javafx.geometry.Pos.CENTER_RIGHT); // Alinha tudo à direita
        openFolderButton.setOnAction(event ->{
            ConversionEntry item=getItem();
            if(item!=null && item.isCompleted()){
                try{
                    String filePath=item.getFilePath();
                    if (filePath!=null) {
                        File file=new File(filePath);
                        if(file.exists()){
                            String os = System.getProperty("os.name").toLowerCase();
                            if(os.contains("win")){
                                new ProcessBuilder("explorer.exe", "/select,", file.getAbsolutePath()).start();
                            }else if(os.contains("mac")){
                                new ProcessBuilder("open", "-R", file.getAbsolutePath()).start();
                            } else if(os.contains("nix") || os.contains("nux")){
                                new ProcessBuilder("xdg-open", file.getParentFile().getAbsolutePath()).start();
                                System.out.println("Linux - no auto file select");
                            } else {
                                throw new UnsupportedOperationException("Sistema operacional não suportado: "+os);
                            }
                        } else{
                            System.out.println("Arquivo não encontrado: "+filePath);}
                    } else {
                        System.out.println("Caminho do arquivo é nulo.");
                    }
                } catch (Exception e) {
                    System.out.println("Erro ao selecionar o arquivo: " + e.getMessage());
                    e.printStackTrace();
                }
            }
        });
        titleIcon.setIconSize(14);
        artistIcon.setIconSize(14);
        albumIcon.setIconSize(14);
        yearIcon.setIconSize(14);
        genreIcon.setIconSize(14);

        titleValue.getStyleClass().add("meta-label");
        artistValue.getStyleClass().add("meta-label");
        albumValue.getStyleClass().add("meta-label");
        yearValue.getStyleClass().add("meta-label-year");
        genreValue.getStyleClass().add("meta-label-genre");

        titleBox.getStyleClass().add("meta-box");
        artistBox.getStyleClass().add("meta-box");
        albumBox.getStyleClass().add("meta-box");
        yearBox.getStyleClass().add("meta-box-year");
        albumBox.getStyleClass().add("meta-box");
        genreBox.getStyleClass().add("meta-box-genre");
        rightMeta.getStyleClass().add("meta-col-right");

        percentLabel.setStyle(
            "-fx-text-fill: #222;" +
            "-fx-font-size: 9px;" +
            "-fx-font-weight: bold;"
        );
        percentLabel.setMouseTransparent(true);
    }

    @Override
    protected void updateItem(ConversionEntry item, boolean empty){
        super.updateItem(item, empty);
        setPadding(javafx.geometry.Insets.EMPTY);
        if(empty || item==null){
            setGraphic(null);
        }else{
            if(item.isCompleted()){
                String title=item.getTitle();
                if(title!=null && (title.startsWith("Erro:") || title.startsWith("Error:"))){
                    FontIcon errorIcon = new FontIcon("fas-exclamation-circle");
                    errorIcon.getStyleClass().add("error-icon");

                    Label errorLabel = new Label(title);

                    boolean isCancelled = "Error: Conversion cancelled by user.".equals(title);
                    boolean hasLog = !isCancelled && (
                        (item.getErrorLogPath() != null && !item.getErrorLogPath().isEmpty())
                        || (item.getErrorLog() != null && !item.getErrorLog().isEmpty())
                    );

                    Label viewLogsLabel = null;
                    if (hasLog) {
                        viewLogsLabel = new Label("View logs");
                        viewLogsLabel.setStyle("-fx-underline: true; -fx-cursor: hand; -fx-padding: 0 24 0 0;");
                        viewLogsLabel.getStyleClass().add("view-logs-link");
                        viewLogsLabel.setOnMouseClicked(e -> {
                            ConversionEntry entry = getItem();
                            if(entry != null) {
                                String log = null;
                                if (entry.getErrorLog() != null && !entry.getErrorLog().isEmpty()) {
                                    log = entry.getErrorLog();
                                } else if (entry.getErrorLogPath() != null && !entry.getErrorLogPath().isEmpty()) {
                                    log = readLogFile(entry.getErrorLogPath());
                                }
                                showLogWindow(log);
                            }
                        });
                    }

                    // Botão de retry (fas-undo-alt)
                    Button retryButton = new Button();
                    FontIcon retryIcon = new FontIcon("fas-undo-alt");
                    retryIcon.setIconSize(32); // ou outro valor maior, por exemplo 32 ou 36
                    retryButton.setGraphic(retryIcon);
                    retryButton.getStyleClass().addAll("folder-btn", "retry-btn");
                    retryButton.setTooltip(new Tooltip("Retry conversion"));
                    retryButton.setFocusTraversable(false);
                    retryButton.setOnAction(ev -> {
                        ConversionEntry entry = getItem();
                        if (entry != null) {
                            // Remove do histórico principal (ObservableList)
                            com.example.controller.ConverterController controller =
                                (com.example.controller.ConverterController) getListView().getProperties().get("controller");
                            if (controller != null) {
                                controller.getConversionHistory().remove(entry);
                                // Chama a reconversão diretamente
                                controller.convertToAudio(entry.getYoutubeUrl(), "downloads", "mp3");
                                // Após iniciar a reconversao, rola para o topo e seleciona o primeiro item
                                ListView<?> listView = getListView();
                                if (listView != null && !listView.getItems().isEmpty()) {
                                    listView.scrollTo(0);
                                    listView.getSelectionModel().clearAndSelect(0);
                                }
                            }
                            // Não exibe nenhum alerta!
                        }
                    });
                    retryIcon.getStyleClass().add("retry-icon");

                    Region spacer = new Region();
                    HBox.setHgrow(spacer, Priority.ALWAYS);

                    Region retrySpacer = new Region();
                    retrySpacer.setMinWidth(24); // ajuste o valor para mais/menos espaço

                    HBox errorBox;
                    if (viewLogsLabel != null) {
                        errorBox = new HBox(10, errorIcon, errorLabel, spacer, viewLogsLabel, retrySpacer, retryButton);
                    } else {
                        errorBox = new HBox(10, errorIcon, errorLabel, spacer, retrySpacer, retryButton);
                    }
                    errorBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
                    errorBox.setPadding(new javafx.geometry.Insets(0, 0, 0, 24));

                    VBox errorVBox = new VBox(errorBox);
                    errorVBox.setMinHeight(62);
                    errorVBox.setPrefHeight(62);
                    errorVBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

                    setGraphic(errorVBox);
                } else {
                    // Atualiza os tooltips dos ícones com os metadados
                    Tooltip.install(titleIcon, new Tooltip(item.getTitle()!=null ? item.getTitle() : ""));
                    Tooltip.install(artistIcon, new Tooltip(item.getArtist()!=null ? item.getArtist() : ""));
                    Tooltip.install(albumIcon, new Tooltip(item.getAlbum()!=null ? item.getAlbum() : ""));
                    Tooltip.install(yearIcon, new Tooltip(item.getYear()!=null ? item.getYear() : ""));
                    Tooltip.install(genreIcon, new Tooltip(item.getGenre() != null ? item.getGenre() : ""));
                    // Atualiza os textos dos metadados
                    titleValue.setText(item.getTitle()!=null?item.getTitle() : "");
                    titleValue.setStyle("-fx-font-family: 'Noto Sans JP', 'Noto Sans CJK JP', 'Yu Gothic', 'Meiryo', 'Arial Unicode MS', 'sans-serif';");

// Adiciona tooltip dinâmico para mostrar o texto completo ao passar o mouse
if (item.getTitle() != null && !item.getTitle().isEmpty()) {
    Tooltip tooltip = new Tooltip(item.getTitle());
    titleValue.setTooltip(tooltip);
} else {
    titleValue.setTooltip(null);
}

                    artistValue.setText(item.getArtist()!=null?item.getArtist() : "");
                    if (item.getArtist() != null && !item.getArtist().isEmpty()) {
                        artistValue.setTooltip(new Tooltip(item.getArtist()));
                    } else {
                        artistValue.setTooltip(null);
                    }

                    albumValue.setText(item.getAlbum()!=null?item.getAlbum() : "");
                    if (item.getAlbum() != null && !item.getAlbum().isEmpty()) {
                        albumValue.setTooltip(new Tooltip(item.getAlbum()));
                    } else {
                        albumValue.setTooltip(null);
                    }

                    yearValue.setText(item.getYear()!=null?item.getYear() : "");
                    if (item.getYear() != null && !item.getYear().isEmpty()) {
                        yearValue.setTooltip(new Tooltip(item.getYear()));
                    } else {
                        yearValue.setTooltip(null);
                    }

                    genreValue.setMaxWidth(80);
genreValue.setEllipsisString("...");
genreValue.setWrapText(false);

String genreText = (item.getGenre() != null && !item.getGenre().isBlank()) ? item.getGenre() : "Unknown";
genreValue.setText(genreText);

if (genreText != null && !genreText.isBlank()) {
    genreValue.setTooltip(new Tooltip(genreText));
} else {
    genreValue.setTooltip(null);
}

                    if(item.getThumbnail()!=null){
                        try{
                            Image croppedImage=cropCenterSquare(item.getThumbnail());
                            thumbnailView.setImage(croppedImage);
                        } catch(Exception e){
                            thumbnailView.setImage(null);}
                    }else{
                        thumbnailView.setImage(null);}
                    openFolderButton.setDisable(false);
                    if (item.getDuration() != null && !item.getDuration().isEmpty()) {
                        durationLabel.setText(item.getDuration());
                        durationLabel.setVisible(true);
                    } else {
                        durationLabel.setVisible(false);
                    }
                    setGraphic(hbox);
                }
            }else{
                double percent = item.getProgress();
                progressBar.setProgress(percent/100.0);
                percentLabel.setText(String.format("%.0f%%", percent));
                progressBar.setPrefHeight(13); // altura maior
                progressBar.setMinHeight(13);
                progressBar.setMaxHeight(13);
                HBox loadingBox=new HBox(loadingLabel);
                loadingBox.setAlignment(javafx.geometry.Pos.CENTER);
                loadingBox.setMinHeight(50);
                loadingBox.setPrefHeight(50);
                loadingBox.setMaxWidth(Double.MAX_VALUE);
                loadingBox.setPadding(javafx.geometry.Insets.EMPTY);
                StackPane progressStack = new StackPane(progressBar, percentLabel);
                VBox vbox = new VBox(loadingBox, progressStack);
                vbox.setSpacing(0);
                vbox.setFillWidth(true);
                vbox.setPadding(javafx.geometry.Insets.EMPTY);
                vbox.setMaxWidth(Double.MAX_VALUE);
                progressBar.prefWidthProperty().bind(vbox.widthProperty()); // set the progress bar to VBox [!]
                setGraphic(vbox);
            }
        }
    }
    /**
     * Crops the center square of an image from a local file or URL.
     *
     * @param imagePath - The path to the image file or URL.
     * @return - A cropped square image, or null if loading fails.
     * @throws IOException - If there is an error reading the image.
     */
    private Image cropCenterSquare(String imagePath) throws IOException{
        BufferedImage originalImg=null;
        // Tenta carregar localmente se não for URL
        if(imagePath.startsWith("http://") || imagePath.startsWith("https://")){
            try{
                originalImg=ImageIO.read(new URL(imagePath));
            } catch (Exception ex) {
                System.out.println("Falha ao baixar thumbnail da URL: " + imagePath);
            }
        }else{
            File localFile=new File(imagePath);
            if(localFile.exists()){
                originalImg=ImageIO.read(localFile);
            } else if(imagePath.contains("http")) {
                try{ // fallback: DL if broken path w/URL
                    originalImg=ImageIO.read(new URL(imagePath));
                }catch (Exception ex){
                    System.out.println("Falha ao baixar thumbnail da URL fallback: " + imagePath);
                }
            }
        }
        if(originalImg==null){
            return null; }
        int width=originalImg.getWidth();
        int height=originalImg.getHeight();
        int size=Math.min(width, height);
        int x=(width-size)/2;
        int y=(height-size)/2;
        BufferedImage croppedImage=originalImg.getSubimage(x, y, size, size);
        WritableImage fxImage=new WritableImage(size, size);
        for(int i=0;i<size;i++){
            for(int j=0;j<size;j++){
                fxImage.getPixelWriter().setArgb(i, j, croppedImage.getRGB(i, j)); }
        }
        return fxImage;
    }

    public void showLogWindow(String log){
        Stage logStage = new Stage();
        logStage.setTitle("Conversion Log");

        TextArea logArea = new TextArea(log != null ? log : "Log vazio.");
        logArea.setEditable(false);
        logArea.setWrapText(true);
        logArea.setPrefWidth(600);
        logArea.setPrefHeight(400);

        Button copyBtn = new Button("Copy to clipboard");
        Button deleteBtn = new Button("Delete log");

        copyBtn.setOnAction(e -> {
            javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(logArea.getText());
            clipboard.setContent(content);
            String oldText = copyBtn.getText();
            copyBtn.setText("Copied!");
            new Thread(() -> {
                try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
                javafx.application.Platform.runLater(() -> copyBtn.setText(oldText));
            }).start();
        });

        deleteBtn.setOnAction(e -> {
            ConversionEntry entry = getItem();
            if (entry != null && entry.getErrorLogPath() != null && !entry.getErrorLogPath().isEmpty()) {
                File logFile = new File(entry.getErrorLogPath());
                if (logFile.exists()) logFile.delete();
                entry.setErrorLogPath(null);
                entry.setErrorLog(null);
                // Salva o histórico após remover o log
                com.example.controller.ConverterController controller =
                    (com.example.controller.ConverterController) getListView().getProperties().get("controller");
                if (controller != null) {
                    controller.saveConversionHistory();
                }
                // Atualiza a célula para sumir o "View logs"
                ListView<?> listView = getListView();
                if (listView != null) listView.refresh();
            }
            logStage.close();
        });

        HBox bottomBar = new HBox(10, copyBtn, deleteBtn);
        bottomBar.setPadding(new javafx.geometry.Insets(8, 8, 8, 8));
        bottomBar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);

        VBox root = new VBox(logArea, bottomBar);

        Scene scene = new Scene(root);
        logStage.setScene(scene);
        if (getScene() != null && getScene().getWindow() != null) {
            logStage.initOwner(getScene().getWindow());
            logStage.initModality(javafx.stage.Modality.WINDOW_MODAL);
        }
        logStage.show();
        logStage.toFront();
    }

    public String readLogFile(String path) {
        if (path == null) return "Log não disponível.";
        try {
            return new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(path)));
        } catch (Exception e) {
            return "Falha ao ler o log: " + e.getMessage();
        }
    }
}
