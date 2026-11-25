package org.natmp3.view.dialogs;

import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.io.File;
import java.util.List;
import java.util.function.UnaryOperator;

import org.natmp3.config.LanguageConfig;
import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.controller.services.media.ThumbnailManager;
import org.natmp3.view.utils.DialogUtils;

/**
 * Dialog to edit metadata of a conversion entry
 *
 * @param owner - Parent stage
 * @param entry - Conversion entry to edit
 * @return Result object with edited metadata, or null if cancelled
 */
public final class EditMetadataDialog {
    /*
     * Private constructor to prevent instantiation
     */
    private EditMetadataDialog() {
    }

    /*
     * Result object containing edited metadata
     */
    public static final class Result {
        public final String title, artist, album, year, genre, comment;
        public final String thumbnail;

        /**
         * Constructor for the Result object
         *
         * @param title     - The title of the media
         * @param artist    - The artist of the media
         * @param album     - The album of the media
         * @param year      - The year of the media
         * @param genre     - The genre of the media
         * @param comment   - The comment for the media
         * @param thumbnail - The path to the thumbnail image
         */
        public Result(String title, String artist, String album, String year, String genre, String comment,
                String thumbnail) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.year = year;
            this.genre = genre;
            this.comment = comment;
            this.thumbnail = thumbnail;
        }
    }

    /**
     * Shows the edit metadata dialog for a given conversion entry.
     *
     * @param owner    - The owner stage
     * @param entry    - ConversionEntry to edit metadata for
     * @param onRemove - Callback to execute if the file is missing and user chooses
     *                 "Remove from history"
     * @param onRetry  - Callback to execute if the file is missing and user chooses
     *                 "Retry conversion"
     * @return Result object with edited metadata, or null if cancelled
     */
    public static Result show(Stage owner, ConversionEntry entry, ConverterController controller,
            Runnable onRemove, Runnable onRetry) {
        var msg = LanguageConfig.getInstance().getResources();
        Stage dlg = new Stage();
        dlg.initOwner(owner);
        dlg.initModality(Modality.WINDOW_MODAL);
        dlg.setTitle(msg.getString("metadata.edit.title"));
        dlg.setResizable(false);

        // Center the dialog
        if (owner != null && owner.getScene() != null) {
            dlg.setOnShown(ev -> {
                dlg.setX(owner.getX() + (owner.getWidth() - dlg.getWidth()) / 2);
                dlg.setY(owner.getY() + (owner.getHeight() - dlg.getHeight()) / 2);
            });
        }

        String format = entry.getFormat();
        if (format == null || format.isBlank()) {
            String filePath = entry.getFilePath();
            if (filePath != null && filePath.toLowerCase().endsWith(".wav")) {
                format = "wav";
            }
        }
        format = format != null ? format.toLowerCase() : "";

        int fieldWidth = 220;
        TextField tfTitle = new TextField(DialogUtils.s(entry.getTitle()));
        TextField tfArtist = new TextField(DialogUtils.s(entry.getArtist()));
        TextField tfAlbum = new TextField(DialogUtils.s(entry.getAlbum()));
        TextField tfYear = new TextField(DialogUtils.s(entry.getYear()));
        TextField tfGenre = new TextField(DialogUtils.s(entry.getGenre()));
        UnaryOperator<TextFormatter.Change> onlyDigits = change -> change.getControlNewText().matches("\\d*") ? change
                : null;
        tfYear.setTextFormatter(new TextFormatter<>(onlyDigits));
        TextArea taComment = new TextArea(DialogUtils.s(entry.getComment()));
        taComment.setWrapText(true);
        taComment.setPrefRowCount(4);
        taComment.setPrefWidth(fieldWidth + 40);
        taComment.setPromptText(msg.containsKey("metadata.field.comment.placeholder")
                ? msg.getString("metadata.field.comment.placeholder")
                : "");

        GridPane grid = new GridPane();
        grid.setHgap(4);
        grid.setVgap(8);
        grid.setPadding(new Insets(16, 16, 16, 16));
        ColumnConstraints colLabel = new ColumnConstraints();
        colLabel.setMinWidth(90);
        ColumnConstraints colField = new ColumnConstraints();
        colField.setPrefWidth(fieldWidth);
        grid.getColumnConstraints().setAll(colLabel, colField);

        int r = 0;
        grid.add(new Label(msg.getString("metadata.field.title")), 0, r);
        grid.add(tfTitle, 1, r++);
        grid.add(new Label(msg.getString("metadata.field.artist")), 0, r);
        grid.add(tfArtist, 1, r++);
        grid.add(new Label(msg.getString("metadata.field.album")), 0, r);
        grid.add(tfAlbum, 1, r++);
        grid.add(new Label(msg.getString("metadata.field.year")), 0, r);
        grid.add(tfYear, 1, r++);
        grid.add(new Label(msg.getString("metadata.field.genre")), 0, r);
        grid.add(tfGenre, 1, r++);
        Label commentLabel = new Label(msg.getString("metadata.field.comment"));
        grid.add(commentLabel, 0, r);
        grid.add(taComment, 1, r);
        GridPane.setValignment(commentLabel, VPos.TOP);
        r++;

        VBox coverBox = null;
        final String[] pendingThumb = new String[1];
        // Only show thumbnail and button if NOT wav format
        if (!"wav".equals(format)) {
            ImageView thumbView = new ImageView();
            thumbView.setFitWidth(120);
            thumbView.setFitHeight(120);
            thumbView.setPreserveRatio(true);
            setThumb(thumbView, entry.getThumbnail());

            Button editCoverBtn = new Button(msg.getString("metadata.edit.cover_button"));
            editCoverBtn.setOnAction(ev -> {
                String newThumb = EditCoverDialog.show(dlg, entry, controller);
                if (newThumb != null) {
                    if (pendingThumb[0] != null && !pendingThumb[0].equals(newThumb)) {
                        ThumbnailManager.deleteManaged(pendingThumb[0]);
                    }
                    pendingThumb[0] = newThumb;
                    setThumb(thumbView, newThumb);
                }
            });
            coverBox = new VBox(8, thumbView, editCoverBtn);
            coverBox.setPadding(new Insets(8, 8, 8, 8));
            coverBox.setAlignment(Pos.TOP_CENTER);
        }

        HBox mainBox;
        if (coverBox != null) {
            mainBox = new HBox(16, grid, coverBox);
        } else {
            mainBox = new HBox(16, grid);
        }

        Button btnSave = new Button(msg.getString("metadata.edit.save"));
        Button btnCancel = new Button(msg.getString("metadata.edit.cancel"));
        HBox buttons = new HBox(10, btnSave, btnCancel);
        buttons.setAlignment(Pos.CENTER_LEFT);
        buttons.setPadding(new Insets(6, 0, 0, 0));
        buttons.setMinHeight(32);
        buttons.setPrefHeight(32);

        VBox root = new VBox();
        root.getChildren().addAll(mainBox, buttons);
        root.setSpacing(12);
        root.setPadding(new Insets(12, 12, 8, 12));
        root.setFillWidth(true);
        buttons.setMaxWidth(Double.MAX_VALUE);
        root.getStyleClass().add("edit-metadata-root");

        // Set width based on format for WAV format
        double width = "wav".equals(format) ? 340 : 520;
        double height = 320;

        Scene scene = new Scene(root, width, height);
        DialogUtils.applyTheme(scene);
        dlg.setScene(scene);

        final Result[] resultHolder = new Result[1];

        btnCancel.setOnAction(e -> {
            resultHolder[0] = null;
            dlg.close();
        });

        btnSave.setOnAction(e -> {
            String entryPath = entry.getFilePath();
            if (entryPath != null && !entryPath.isBlank() && !isFilePresent(entry, controller)) {
                FileNotFoundDialog.showForAction(dlg,
                        () -> {
                            if (onRemove != null)
                                onRemove.run();
                            dlg.close();
                        },
                        () -> {
                            if (onRetry != null)
                                onRetry.run();
                            dlg.close();
                        },
                        null);
                return;
            }
            if (controller != null && isWindowsMacLocked(entry, controller)) {
                File locked = resolveEntryFile(entry, controller);
                String name = (locked != null && locked.getName() != null) ? locked.getName() : "audio";
                FileLockedDialog.showLockedWarning(dlg, List.of(name), null);
                return;
            }

            Result res = new Result(
                    DialogUtils.n(tfTitle.getText()),
                    DialogUtils.n(tfArtist.getText()),
                    DialogUtils.n(tfAlbum.getText()),
                    DialogUtils.n(tfYear.getText()),
                    DialogUtils.n(tfGenre.getText()),
                    DialogUtils.n(taComment.getText()),
                    pendingThumb[0] != null ? pendingThumb[0] : entry.getThumbnail());

            if (controller != null) {
                boolean metadataChanged = false;
                metadataChanged |= applyIfChanged(controller, entry, "title", entry.getTitle(), res.title, false);
                metadataChanged |= applyIfChanged(controller, entry, "artist", entry.getArtist(), res.artist, false);
                metadataChanged |= applyIfChanged(controller, entry, "album", entry.getAlbum(), res.album, false);
                metadataChanged |= applyIfChanged(controller, entry, "year", entry.getYear(), res.year, false);
                metadataChanged |= applyIfChanged(controller, entry, "genre", entry.getGenre(), res.genre, false);
                metadataChanged |= applyIfChanged(controller, entry, "comment", entry.getComment(), res.comment, false);

                String newThumb = pendingThumb[0];
                boolean thumbChanged = newThumb != null && !newThumb.isBlank();
                if (thumbChanged || metadataChanged) {
                    controller.persistMetadataWithCover(entry, thumbChanged ? newThumb : null);
                }
            } else {
                entry.setTitle(res.title);
                entry.setArtist(res.artist);
                entry.setAlbum(res.album);
                entry.setYear(res.year);
                entry.setGenre(res.genre);
                entry.setComment(res.comment);
                entry.setThumbnail(res.thumbnail);
            }

            resultHolder[0] = res;
            dlg.close();
        });

        dlg.showAndWait();
        if (resultHolder[0] == null && pendingThumb[0] != null) {
            ThumbnailManager.deleteManaged(pendingThumb[0]);
        }
        return resultHolder[0];
    }

    /**
     * Applies a metadata field change if the new value is different from the old
     * value.
     * 
     * @param controller - ConverterController to call update on
     * @param entry      - ConversionEntry being edited
     * @param field      - Metadata field name (title, artist, album, year, genre,
     *                   comment)
     * @param oldVal     - Original value of the field
     * @param newVal     - New value entered by the user
     */
    private static boolean applyIfChanged(ConverterController controller,
            ConversionEntry entry,
            String field, String oldVal, String newVal, boolean writeToFile) {
        if ((oldVal == null && newVal != null) ||
                (oldVal != null && !oldVal.equals(newVal))) {
            controller.updateMetadataField(entry, field, newVal, writeToFile);
            return true;
        }
        return false;
    }

    /**
     * Sets the thumbnail image to the ImageView from a file path or URL.
     * 
     * @param view - The ImageView to set the image on.
     * @param path - The file path or URL of the image.
     */
    private static void setThumb(ImageView view, String path) {
        if (view == null)
            return;
        if (path == null || path.isBlank()) {
            view.setImage(null);
            return;
        }
        try {
            File f = new File(path);
            if (f.exists()) {
                view.setImage(new Image(f.toURI().toString(), false));
            } else if (path.startsWith("http://") || path.startsWith("https://")) {
                view.setImage(new Image(path, false));
            } else {
                view.setImage(null);
            }
        } catch (Exception ignored) {
            view.setImage(null);
        }
    }

    /**
     * Checks if the file associated with the ConversionEntry exists, using fallback
     * resolution if necessary.
     * 
     * @param entry      - The ConversionEntry to check
     * @param controller - The ConverterController to use for fallback resolution
     * @return true if the file exists, false otherwise
     */
    private static boolean isFilePresent(ConversionEntry entry, ConverterController controller) {
        if (entry == null)
            return false;
        String path = entry.getFilePath();
        if (path == null || path.isBlank())
            return false;
        File f = new File(path);
        if (!f.exists() && System.getProperty("os.name").toLowerCase().contains("win") && controller != null) {
            File fallback = controller.resolveRealFileFallback(f, entry.getTitle());
            if (fallback != null && fallback.exists() && fallback.isFile())
                return true;
        }
        return f.exists() && f.isFile();
    }

    /**
     * Checks if the file associated with the ConversionEntry is locked on Windows
     * or macOS.
     * 
     * @param entry      - The ConversionEntry to check
     * @param controller - The ConverterController to use for fallback resolution
     * @return true if the file is locked, false otherwise
     */
    private static boolean isWindowsMacLocked(ConversionEntry entry, ConverterController controller) {
        return MediaFileHelper.isEntryLockedOnWindowsMac(entry,
                controller != null ? controller::resolveRealFileFallback : null);
    }

    /**
     * Resolves the real file for a ConversionEntry, using fallback if necessary.
     * 
     * @param entry      - The ConversionEntry to resolve
     * @param controller - The ConverterController to use for fallback resolution
     * @return The resolved File object, or null if it cannot be resolved
     */
    private static File resolveEntryFile(ConversionEntry entry, ConverterController controller) {
        return MediaFileHelper.resolveEntryFile(entry,
                controller != null ? controller::resolveRealFileFallback : null);
    }
}