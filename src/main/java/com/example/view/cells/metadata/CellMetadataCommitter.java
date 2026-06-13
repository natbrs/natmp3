package com.example.view.cells.metadata;

import com.example.controller.ConverterController;
import com.example.controller.models.ConversionEntry;
import com.example.view.cells.support.CellTextFormat;
import com.example.view.utils.MetadataText;

import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import java.util.Objects;

/**
 * Encapsulates the metadata commit performed inline in the cell:
 * - normalizes input
 * - applies to ConversionEntry (model)
 * - persists via ConverterController
 * - updates labels/tooltips and refreshes the ListView
 *
 * (View-layer helper: uses JavaFX, but does not modify cell layout.)
 */
public final class CellMetadataCommitter {
    
    /**
     * ViewParts holds references to the labels that display metadata values in the cell.
     */
    public static final class ViewParts {
        public final Label titleValue;
        public final Label artistValue;
        public final Label albumValue;
        public final Label yearValue;
        public final Label genreValue;

        /**
         * Constructs a ViewParts instance with the specified labels.
         *
         * @param titleValue - The label for the title
         * @param artistValue - The label for the artist
         * @param albumValue - The label for the album
         * @param yearValue - The label for the year
         * @param genreValue - The label for the genre
         */
        public ViewParts(Label titleValue,
                        Label artistValue,
                        Label albumValue,
                        Label yearValue,
                        Label genreValue) {
            this.titleValue = titleValue;
            this.artistValue = artistValue;
            this.albumValue = albumValue;
            this.yearValue = yearValue;
            this.genreValue = genreValue;
        }
    }

    /**
     * The controller used to persist metadata changes.
     */
    private final ConverterController controller;

    /**
     * Constructs a CellMetadataCommitter with the specified ConverterController.
     * 
     * @param controller - The ConverterController used to persist metadata changes
     */
    public CellMetadataCommitter(ConverterController controller) {
        this.controller = controller;
    }

    /**
     * Commits the edited metadata value for a specific field of a conversion entry.
     * 
     * @param entry - The conversion entry being edited
     * @param field - The metadata field being edited (e.g., "title", "artist")
     * @param newVal - The new value entered by the user
     * @param view - The ViewParts containing the labels to update
     * @param listView - The ListView to refresh after updating the entry
     */
    public void commit(ConversionEntry entry,
                    String field,
                    String newVal,
                    ViewParts view,
                    ListView<ConversionEntry> listView) {
        if (entry == null || controller == null || field == null || view == null) return;

        String normalized = CellTextFormat.normalizeBlankToNull(newVal);
        String oldVal = getFieldValue(entry, field);
        boolean changed = !Objects.equals(oldVal, normalized);

        if (!applyToEntry(entry, field, normalized)) return;
        Platform.runLater(() -> applyToView(view, field, normalized));

        if (changed) {
            controller.updateMetadataField(entry, field, normalized, true);
        }

        if (listView != null) {
            listView.refresh();
        }
    }

    /**
     * Helper method to get the current value of a metadata field from a ConversionEntry.
     * 
     * @param entry - The conversion entry to query
     * @param field - The metadata field to retrieve (e.g., "title", "artist")
     * @return The current value of the field, or null if invalid
     */
    private static String getFieldValue(ConversionEntry entry, String field) {
        return switch (field) {
            case "title" -> entry.getTitle();
            case "artist" -> entry.getArtist();
            case "album" -> entry.getAlbum();
            case "year" -> entry.getYear();
            case "genre" -> entry.getGenre();
            default -> null;
        };
    }

    /**
     * Applies the normalized value to the specified field of the ConversionEntry.
     * 
     * @param entry - The conversion entry to update
     * @param field - The metadata field to update (e.g., "title", "artist")
     * @param normalized - The normalized value to set
     * @return true if the field was successfully updated, false otherwise
     */
    private static boolean applyToEntry(ConversionEntry entry, String field, String normalized) {
        switch (field) {
            case "title" -> entry.setTitle(normalized);
            case "artist" -> entry.setArtist(normalized);
            case "album" -> entry.setAlbum(normalized);
            case "year" -> entry.setYear(normalized);
            case "genre" -> entry.setGenre(normalized);
            default -> { return false; }
        }
        return true;
    }

    /**
     * Applies the normalized value to the specified field of the ViewParts.
     * 
     * @param view - The ViewParts containing the labels to update
     * @param field - The metadata field to update (e.g., "title", "artist")
     * @param normalized - The normalized value to set
     */
    private static void applyToView(ViewParts view, String field, String normalized) {
        Label target = switch (field) {
            case "title" -> view.titleValue;
            case "artist" -> view.artistValue;
            case "album" -> view.albumValue;
            case "year" -> view.yearValue;
            case "genre" -> view.genreValue;
            default -> null;
        };
        if (target == null) return;

        target.setText(CellTextFormat.safeGet(normalized));
        target.setTooltip(!MetadataText.isMissing(normalized) ? new Tooltip(normalized) : null);
    }
}