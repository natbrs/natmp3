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

    public ConversionCell(){
        super();
        thumbnailView.setFitHeight(50);
        thumbnailView.setFitWidth(50);
        thumbnailWrapper.setStyle(
            "-fx-background-color: transparent;" +
            "-fx-border-color: #cccccc;" +
            "-fx-border-width: 1.5;" +
            "-fx-border-radius: 0;"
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
        VBox leftMeta=new VBox(3, titleLabel, artistLabel, albumLabel);
        VBox rightMeta=new VBox(3, yearLabel, genreLabel);
        HBox metadataBox=new HBox(8, leftMeta, rightMeta); 

        Region spacer=new Region();
        HBox.setHgrow(spacer, Priority.SOMETIMES);
        HBox.setMargin(thumbnailWrapper, new javafx.geometry.Insets(6, 6, 6, 6));
        hbox.getChildren().addAll(thumbnailWrapper, metadataBox, spacer, openFolderButton);
        HBox.setHgrow(openFolderButton, Priority.NEVER);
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

        this.getStylesheets().add(getClass().getResource("/progressbar-flat.css").toExternalForm());
    }

    @Override
    protected void updateItem(ConversionEntry item, boolean empty){
        super.updateItem(item, empty);
        setPadding(javafx.geometry.Insets.EMPTY);

        if(empty || item == null){
            setGraphic(null);
        }else{
            if(item.isCompleted()){
                String title = item.getTitle();
                if(title != null && (title.startsWith("Erro:") || title.startsWith("Error:"))){
                    Label errorLabel = new Label(title);
                    errorLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");
                    VBox errorBox = new VBox(errorLabel);
                    errorBox.setMinHeight(62);
                    errorBox.setPrefHeight(62);
                    setGraphic(errorBox);
                } else {
                    titleLabel.setText("Title: "+(item.getTitle()!=null ? item.getTitle() : "Unknown"));
                    artistLabel.setText("Artist: "+(item.getArtist() != null ? item.getArtist() : "Unknown"));
                    albumLabel.setText("Album: "+(item.getAlbum() != null ? item.getAlbum() : "Unknown"));
                    yearLabel.setText("Year: "+(item.getYear() != null && !item.getYear().isEmpty() ? item.getYear() : "Unknown"));
                    genreLabel.setText("Genre: "+(item.getGenre() != null && !item.getGenre().isEmpty() ? item.getGenre() : "Unknown"));
                    if(item.getThumbnail()!=null){
                        try{
                            Image croppedImage=cropCenterSquare(item.getThumbnail());
                            thumbnailView.setImage(croppedImage);
                        } catch(Exception e){
                            thumbnailView.setImage(null);}
                    }else{
                        thumbnailView.setImage(null);}
                    openFolderButton.setDisable(false);
                    setGraphic(hbox);
                }
            }else{
                progressBar.setProgress(item.getProgress()/100.0);
                progressBar.setPrefHeight(10);
                progressBar.setMaxWidth(Double.MAX_VALUE);
                HBox loadingBox=new HBox(loadingLabel);
                loadingBox.setAlignment(javafx.geometry.Pos.CENTER);
                loadingBox.setMinHeight(50);
                loadingBox.setPrefHeight(50);
                loadingBox.setMaxWidth(Double.MAX_VALUE);
                loadingBox.setPadding(javafx.geometry.Insets.EMPTY);
                VBox vbox=new VBox(loadingBox, progressBar);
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
}
