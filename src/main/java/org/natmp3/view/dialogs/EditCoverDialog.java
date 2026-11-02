package org.natmp3.view.dialogs;

import java.io.File;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.CoverEditService;
import org.natmp3.view.components.CropperPane;
import org.natmp3.view.utils.DialogUtils;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * EditCoverDialog lets user load, crop and return a new cover image path.
 */
public final class EditCoverDialog {

    /**
     * Shows the cover editor dialog (no immediate embed).
     * @param owner - Parent stage
     * @param entry - Conversion entry
     * @param controller - Controller (deferred usage, may be null)
     * @return Path of saved cropped image or null
     */
    public static String show(Stage owner, ConversionEntry entry, ConverterController controller) {
        String format = entry != null && entry.getFormat() != null ? entry.getFormat().toLowerCase() : "";
        if ("wav".equals(format)) {
            return null; // WAV doesn't support embedded covers, so skip
        }
        
        var msg = LanguageConfig.getInstance().getResources();
        Stage dlg = new Stage();
        dlg.initOwner(owner);
        dlg.initModality(Modality.WINDOW_MODAL);
        dlg.setTitle(msg.getString("cover.edit.title"));
        dlg.setResizable(false);

        CropperPane cropper = new CropperPane(300);
        ImageView preview = new ImageView();
        preview.setFitWidth(120);
        preview.setFitHeight(120);
        preview.setPreserveRatio(true);
        Label status = new Label(msg.getString("cover.edit.load_hint"));

        Button loadBtn   = new Button(msg.getString("cover.edit.load"));
        Button resetBtn  = new Button("Reset");
        Button cropBtn   = new Button(msg.getString("cover.edit.crop_save"));
        Button cancelBtn = new Button(msg.getString("cover.edit.cancel"));
        Button okBtn     = new Button("OK");

        resetBtn.setDisable(true);
        cropBtn.setDisable(true);
        okBtn.setDisable(true);

        final String[] resultPath = new String[1];
        final String[] lastLoadedUri = new String[1];
        CoverEditService service = new CoverEditService();

        String initialThumb = entry != null ? entry.getThumbnail() : null;
        try {
            if (initialThumb != null && !initialThumb.isBlank()) {
                File f = new File(initialThumb);
                if (f.exists()) {
                    Image img = new Image(f.toURI().toString());
                    cropper.loadImage(img);
                    preview.setImage(img);
                    lastLoadedUri[0] = f.toURI().toString();
                    status.setText(msg.getString("cover.edit.loaded"));
                    resetBtn.setDisable(false);
                    cropBtn.setDisable(false);
                }
            }
        } catch (Exception ignored) {}

        loadBtn.setOnAction(e -> {
            FileChooser fc = new FileChooser();
            fc.setTitle(msg.getString("cover.edit.choose"));
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.jpg","*.jpeg","*.png","*.webp"));
            File sel = fc.showOpenDialog(dlg);
            if (sel != null) {
                try {
                    Image img = new Image(sel.toURI().toString());
                    cropper.loadImage(img);
                    preview.setImage(img);
                    lastLoadedUri[0] = sel.toURI().toString();
                    status.setText(msg.getString("cover.edit.loaded"));
                    resetBtn.setDisable(false);
                    cropBtn.setDisable(false);
                } catch (Exception ex) {
                    status.setText(msg.getString("cover.edit.error"));
                }
            }
        });

        cropper.setOnCropChanged(() -> {
            WritableImage cw = cropper.cropToImage();
            if (cw != null) preview.setImage(cw);
        });

        resetBtn.setOnAction(e -> {
            if (lastLoadedUri[0] != null) {
                try {
                    Image img = new Image(lastLoadedUri[0]);
                    cropper.loadImage(img);
                    preview.setImage(img);
                    status.setText(msg.getString("cover.edit.loaded"));
                } catch (Exception ex) {
                    status.setText(msg.getString("cover.edit.error"));
                }
            }
        });

        cropBtn.setOnAction(e2 -> {
            WritableImage croppedFx = cropper.cropToImage();
            if (croppedFx != null) {
                String saved = service.saveFxImage(croppedFx, entry);
                if (saved != null) {
                    resultPath[0] = saved;
                    okBtn.setDisable(false);
                    status.setText(msg.getString("cover.edit.saved"));
                    if (owner != null && owner.getScene() != null) {
                        var lv = owner.getScene().lookup(".history-list-view");
                        if (lv instanceof ListView<?> listView) {
                            Platform.runLater(listView::refresh);
                        }
                    }
                } else {
                    status.setText(msg.getString("cover.edit.error"));
                }
            } else {
                status.setText(msg.getString("cover.edit.error"));
            }
        });

        cancelBtn.setOnAction(e -> {
            resultPath[0] = null;
            dlg.close();
        });

        okBtn.setOnAction(e -> dlg.close());

        VBox left = new VBox(10, cropper);
        left.setPadding(new Insets(16,16,16,16));
        VBox right = new VBox(6, new Label("Preview"), preview, status);
        right.setPadding(new Insets(16,16,16,0));
        HBox content = new HBox(20, left, right);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        ToolBar footer = new ToolBar(loadBtn, resetBtn, cropBtn, spacer, okBtn, cancelBtn);
        footer.setPadding(new Insets(4,8,4,8));

        VBox root = new VBox(content, footer);
        VBox.setVgrow(content, Priority.ALWAYS);

        Scene scene = new Scene(root, 520, 380);
        DialogUtils.applyTheme(scene);
        dlg.setScene(scene);
        dlg.setOnShown(e -> DialogUtils.centerDialog(owner, dlg));
        dlg.showAndWait();
        return resultPath[0];
    }
}