package com.example.view;

import com.example.controller.ConversionEntry;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;

public class ConversionCell extends ListCell<ConversionEntry>{
    private HBox hbox = new HBox(4);
    private ImageView thumbnailView=new ImageView();
    private StackPane thumbnailWrapper = new StackPane(thumbnailView);
    private Label titleLabel=new Label();
    private Label artistLabel=new Label();
    private Label albumLabel=new Label();
    private Label yearLabel=new Label();
    private Label genreLabel=new Label();
    private ProgressBar progressBar=new ProgressBar(0);
    private Label loadingLabel=new Label("Loading...");
    private Button openFolderButton=new Button("Open Folder");

    public ConversionCell() {
        super();
        thumbnailView.setFitHeight(50);
        thumbnailView.setFitWidth(50);

        // Borda colada na imagem, sem padding interno
        thumbnailWrapper.setStyle(
            "-fx-background-color: transparent;" +
            "-fx-border-color: #cccccc;" +
            "-fx-border-width: 1.5;" +
            "-fx-border-radius: 0;" // Sem arredondamento
        );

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

        genreLabel.setMinWidth(150);
        genreLabel.setMaxWidth(150);

        VBox leftMeta = new VBox(3, titleLabel, artistLabel, albumLabel);
        VBox rightMeta = new VBox(3, yearLabel, genreLabel);
        HBox metadataBox = new HBox(8, leftMeta, rightMeta); 

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.SOMETIMES);

        // Adicione o espaçamento externo ao adicionar no hbox
        HBox.setMargin(thumbnailWrapper, new javafx.geometry.Insets(6, 6, 6, 6));

        hbox.getChildren().addAll(thumbnailWrapper, metadataBox, spacer, openFolderButton);
        HBox.setHgrow(openFolderButton, Priority.NEVER);

        openFolderButton.setOnAction(event ->{
            ConversionEntry item = getItem();
            if (item != null && item.isCompleted()){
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

        this.getStylesheets().add(getClass().getResource("/progressbar-flat.css").toExternalForm());
    }

    @Override
    protected void updateItem(ConversionEntry item, boolean empty){
        super.updateItem(item, empty);
        System.out.println("updateItem: " + (item != null ? item.getYoutubeUrl() : "null") + " completed=" + (item != null && item.isCompleted()));
        setPadding(javafx.geometry.Insets.EMPTY);

        if (empty || item == null){
            setGraphic(null);
        } else {
            if(item.isCompleted()){
                titleLabel.setText("Title: " + (item.getTitle() != null ? item.getTitle() : "Unknown"));
                artistLabel.setText("Artist: " + (item.getArtist() != null ? item.getArtist() : "Unknown"));
                albumLabel.setText("Album: " + (item.getAlbum() != null ? item.getAlbum() : "Unknown"));
                yearLabel.setText("Year: " + (item.getYear() != null && !item.getYear().isEmpty() ? item.getYear() : "Unknown"));
                genreLabel.setText("Genre: " + (item.getGenre() != null && !item.getGenre().isEmpty() ? item.getGenre() : "Unknown"));

                if(item.getThumbnail()!=null){
                    try {
                        Image croppedImage=cropCenterSquare(item.getThumbnail());
                        thumbnailView.setImage(croppedImage);
                    } catch (Exception e) {
                        thumbnailView.setImage(null);
                    }
                } else {
                    thumbnailView.setImage(null);
                }
                openFolderButton.setDisable(false);
                setGraphic(hbox);
            } else {
                progressBar.setProgress(item.getProgress()/100.0);
                progressBar.setPrefHeight(10);
                progressBar.setMaxWidth(Double.MAX_VALUE);

                HBox loadingBox = new HBox(loadingLabel);
                loadingBox.setAlignment(javafx.geometry.Pos.CENTER);
                loadingBox.setMinHeight(50);
                loadingBox.setPrefHeight(50);
                loadingBox.setMaxWidth(Double.MAX_VALUE);
                loadingBox.setPadding(javafx.geometry.Insets.EMPTY);

                VBox vbox = new VBox(loadingBox, progressBar);
                vbox.setSpacing(0);
                vbox.setFillWidth(true);
                vbox.setPadding(javafx.geometry.Insets.EMPTY);
                vbox.setMaxWidth(Double.MAX_VALUE);

                progressBar.prefWidthProperty().bind(vbox.widthProperty()); // set the progress bar to VBox [!]

                setGraphic(vbox);
            }
        }
    }

    private Image cropCenterSquare(String imageUrl) throws IOException{
        BufferedImage originalImage=ImageIO.read(new URL(imageUrl));
        int width=originalImage.getWidth();
        int height=originalImage.getHeight();
        int size=Math.min(width, height);
        int x=(width-size)/2;
        int y=(height-size)/2;
        BufferedImage croppedImage=originalImage.getSubimage(x, y, size, size);
        WritableImage fxImage = new WritableImage(size, size);
        for(int i=0;i<size;i++){
            for(int j=0;j<size;j++){
                fxImage.getPixelWriter().setArgb(i, j, croppedImage.getRGB(i, j));
            }
        }
        return fxImage;
    }
}
