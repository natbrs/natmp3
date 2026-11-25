package org.natmp3.view.cells.metadata;

import javafx.application.Platform;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.stage.Stage;

import java.io.File;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;

import org.natmp3.controller.ConverterController;
import org.natmp3.controller.models.ConversionEntry;
import org.natmp3.controller.services.media.MediaFileHelper;
import org.natmp3.view.dialogs.FileLockedDialog;
import org.natmp3.view.cells.support.CellTextFormat;
import org.natmp3.view.utils.MetadataText;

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

    private final Set<String> activeWarningKeys = ConcurrentHashMap.newKeySet();

    /**
     * ViewParts holds references to the labels that display metadata values in the
     * cell.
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
         * @param titleValue  - The label for the title
         * @param artistValue - The label for the artist
         * @param albumValue  - The label for the album
         * @param yearValue   - The label for the year
         * @param genreValue  - The label for the genre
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
     * @param entry    - The conversion entry being edited
     * @param field    - The metadata field being edited (e.g., "title", "artist")
     * @param newVal   - The new value entered by the user
     * @param view     - The ViewParts containing the labels to update
     * @param listView - The ListView to refresh after updating the entry
     */
    public void commit(ConversionEntry entry,
            String field,
            String newVal,
            ViewParts view,
            ListView<ConversionEntry> listView) {
        if (entry == null || controller == null || field == null || view == null)
            return;

        String normalized = CellTextFormat.normalizeBlankToNull(newVal);
        if ("year".equals(field) && normalized != null) {
            normalized = normalized.replaceAll("\\D", "");
            if (normalized.isBlank()) {
                normalized = null;
            }
        }
        final String normalizedFinal = normalized;
        String oldVal = getFieldValue(entry, field);
        boolean changed = !Objects.equals(oldVal, normalizedFinal);

        if (changed && isWindowsMacLocked(entry)) {
            File f = resolveEntryFile(entry);
            String name = (f != null && f.getName() != null) ? f.getName() : "audio";
            String lockKey = System.identityHashCode(entry) + ":" + field;
            if (!activeWarningKeys.add(lockKey)) {
                return;
            }
            try {
                Stage owner = resolveOwner(listView);
                FileLockedDialog.showLockedWarning(owner, List.of(name), null);
            } finally {
                activeWarningKeys.remove(lockKey);
            }
            return;
        }

        if (!applyToEntry(entry, field, normalizedFinal))
            return;
        Platform.runLater(() -> applyToView(view, field, normalizedFinal));

        if (changed) {
            controller.updateMetadataField(entry, field, normalizedFinal, true);
        }

        if (listView != null) {
            listView.refresh();
        }
    }

    /**
     * Helper method to get the current value of a metadata field from a
     * ConversionEntry.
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
     * @param entry      - The conversion entry to update
     * @param field      - The metadata field to update (e.g., "title", "artist")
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
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * Applies the normalized value to the specified field of the ViewParts.
     * 
     * @param view       - The ViewParts containing the labels to update
     * @param field      - The metadata field to update (e.g., "title", "artist")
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
        if (target == null)
            return;

        target.setText(CellTextFormat.safeGet(normalized));
        target.setTooltip(!MetadataText.isMissing(normalized) ? new Tooltip(normalized) : null);
    }

    /**
     * Checks if the file associated with the ConversionEntry is locked on Windows
     * or macOS.
     * 
     * @param entry - The conversion entry to check
     * @return true if the file is locked on Windows or macOS, false otherwise
     */
    private boolean isWindowsMacLocked(ConversionEntry entry) {
        return MediaFileHelper.isEntryLockedOnWindowsMac(entry,
                controller != null ? controller::resolveRealFileFallback : null);
    }

    /**
     * Resolves the real file for a ConversionEntry, using fallback if necessary.
     * 
     * @param entry - The conversion entry whose file is to be resolved
     * @return The resolved File object, or null if it cannot be resolved
     */
    private File resolveEntryFile(ConversionEntry entry) {
        return MediaFileHelper.resolveEntryFile(entry,
                controller != null ? controller::resolveRealFileFallback : null);
    }

    /**
     * Resolves the owner Stage for the ListView, used for dialog ownership.
     * 
     * @param listView - The ListView whose scene's window is to be resolved
     * @return The Stage that owns the ListView, or null if it cannot be resolved
     */
    private Stage resolveOwner(ListView<ConversionEntry> listView) {
        if (listView == null || listView.getScene() == null)
            return null;
        if (listView.getScene().getWindow() instanceof Stage stage) {
            return stage;
        }
        return null;
    }
}